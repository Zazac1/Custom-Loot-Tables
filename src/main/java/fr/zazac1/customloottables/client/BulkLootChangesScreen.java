package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.BulkLootTableEditor;
import fr.zazac1.customloottables.BulkLootStateEditor;
import fr.zazac1.customloottables.BulkLootTableState;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewService;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Finds one item/enchantment across the catalogue and stages selected removals. */
final class BulkLootChangesScreen extends StyledScreen {
    private static final int TOP = 42;
    private static final int ROW = 21;
    private final ConfigScreen configScreen;
    private final List<Result> results = new ArrayList<>();
    private Mode mode = Mode.ITEM;
    private EditBox search;
    private String query = "";
    private String targetId;
    private List<String> scanIds = List.of();
    private int scanIndex;
    private boolean scanning;
    private boolean waitingServer;
    private boolean matchesPrepared;
    private String candidateCacheKey = "";
    private List<Candidate> candidateCache = List.of();
    private int suggestionScroll;
    private int resultScroll;
    private boolean draggingSuggestionScrollbar;
    private boolean draggingResultScrollbar;

    BulkLootChangesScreen(ConfigScreen configScreen) {
        super(Component.translatable("customloottables.bulk.title"));
        this.configScreen = configScreen;
        if (!configScreen.serverManaged()) {
            BulkLootPreviewIndex.prepare(Minecraft.getInstance(), configScreen.catalogTableIds(),
                    configScreen.previewContextKey(), true);
        }
    }

    private int leftX() { return 12; }
    private int gap() { return 10; }
    private int leftW() { return Math.max(180, Math.min(360, width * 2 / 5)); }
    private int rightX() { return leftX() + leftW() + gap(); }
    private int rightW() { return width - rightX() - 12; }
    private int listY() { return TOP + 58; }
    private int bottom() { return height - 32; }
    private int visibleRows() { return Math.max(1, (bottom() - listY() - 4) / ROW); }
    private int suggestionScrollbarX() { return leftX() + leftW() - 12; }
    private int resultScrollbarX() { return rightX() + rightW() - 12; }
    private int scrollbarHeight() { return bottom() - listY() - 3; }

    @Override
    protected void init() {
        // A resize or return from another screen cancels the previous mouse capture.
        draggingSuggestionScrollbar = false;
        draggingResultScrollbar = false;
        Button modeButton = Button.builder(modeText(), button -> {
            mode = mode == Mode.ITEM ? Mode.ENCHANTMENT : Mode.ITEM;
            targetId = null;
            results.clear();
            scanning = false;
            waitingServer = false;
            query = "";
            rebuildWidgets();
        }) .bounds(leftX() + 6, TOP + 6, leftW() - 12, 20).build();
        modeButton.active = !scanning;
        addRenderableWidget(modeButton);

        search = new EditBox(font, leftX() + 6, TOP + 32, leftW() - 12, 20,
                Component.translatable(mode == Mode.ITEM
                        ? "customloottables.bulk.search_item" : "customloottables.bulk.search_enchantment"));
        search .setHint(Component.translatable(mode == Mode.ITEM
                ? "customloottables.bulk.search_item" : "customloottables.bulk.search_enchantment"));
        search .setValue(query);
        search .setResponder(value -> { query = value; suggestionScroll = 0; });
        addRenderableWidget(search);

        int buttonsWidth = Math.min(402, width - 24);
        int restoreWidth = buttonsWidth * 150 / 402;
        int actionWidth = (buttonsWidth - restoreWidth - 12) / 2;
        int buttonsX = width / 2 - buttonsWidth / 2;
        Button restore = Button.builder(Component.translatable(mode == Mode.ITEM
                                ? "customloottables.bulk.restore_item"
                                : "customloottables.bulk.restore_enchantment"),
                        button -> restorePreBulkSave())
                 .bounds(buttonsX, height - 24, restoreWidth, 20).build();
        restore.active = !scanning && canRestoreCurrentBulk();
        addRenderableWidget(restore);
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.save"),
                        button -> configScreen.saveFromSubmenu())
                 .bounds(buttonsX + restoreWidth + 4, height - 24, actionWidth, 20).build());
        Button apply = Button.builder(Component.translatable(mode == Mode.ITEM
                        ? "customloottables.bulk.apply" : "customloottables.bulk.apply_disable"), button -> apply())
                 .bounds(buttonsX + restoreWidth + actionWidth + 12, height - 24, actionWidth, 20).build();
        apply.active = !scanning
                && results.stream().anyMatch(result -> !result.indirect
                        && result.selected != result.initialIncluded);
        addRenderableWidget(apply);
    }

    private Component modeText() {
        return Component.translatable(mode == Mode.ITEM
                ? "customloottables.bulk.mode_item" : "customloottables.bulk.mode_enchantment");
    }

    @Override
    public void tick() {
        super.tick();
        if (!configScreen.serverManaged()) {
            tickIndexedSearch();
            return;
        }
        if (!scanning || waitingServer || scanIndex >= scanIds.size()) {
            if (scanning && !waitingServer && scanIndex >= scanIds.size()) {
                scanning = false;
                rebuildWidgets();
            }
            return;
        }
        int budget = configScreen.serverManaged() ? 1 : 5;
        while (budget-- > 0 && scanIndex < scanIds.size() && !waitingServer) {
            String id = scanIds.get(scanIndex++);
            if (configScreen.serverManaged()) {
                waitingServer = ClientNetworking.requestPreview(id, preview -> {
                    if (minecraft.gui.screen() != this) return;
                    inspect(id, preview);
                    waitingServer = false;
                });
                if (!waitingServer) inspect(id, ClientLootTablePreviewLoader.load(id));
            } else {
                LootTablePreview preview = minecraft.getSingleplayerServer() == null ? null : LootTablePreviewService.preview(id);
                if (preview == null || !preview.available()) preview = ClientLootTablePreviewLoader.load(id);
                inspect(id, preview);
            }
        }
    }

    private void tickIndexedSearch() {
        if (!scanning || targetId == null || !BulkLootPreviewIndex.ready()) return;
        if (!matchesPrepared) prepareIndexedMatches();
        int budget = 64;
        while (budget-- > 0 && scanIndex < scanIds.size()) {
            String id = scanIds.get(scanIndex++);
            inspect(id, BulkLootPreviewIndex.preview(id));
        }
        if (scanIndex >= scanIds.size()) {
            scanning = false;
            rebuildWidgets();
        }
    }

    private void prepareIndexedMatches() {
        List<String> indexed = mode == Mode.ITEM
                ? BulkLootPreviewIndex.matchingItems(targetId)
                : BulkLootPreviewIndex.matchingEnchantments(targetId);
        java.util.LinkedHashSet<String> matches = new java.util.LinkedHashSet<>(indexed);
        matches.addAll(configScreen.bulkExcludedTableIds(kind(), targetId));
        for (LootTableDefinition table : configScreen.tables()) if (configuredMayContain(table, targetId)) {
            matches.add(table.id);
        }
        scanIds = matches.stream().sorted().toList();
        scanIndex = 0;
        matchesPrepared = true;
    }

    private boolean configuredMayContain(LootTableDefinition table, String id) {
        if (table == null || !table.enabled) return false;
        return table.allEntries().stream().anyMatch(entry -> mode == Mode.ITEM
                ? id.equals(entry.item_id) || entry.raw_json != null && entry.raw_json.contains(id)
                : entry.enchantments.stream().anyMatch(rule -> id.equals(rule.enchantment_id))
                        || entry.raw_json != null && entry.raw_json.contains(id));
    }

    private void startScan(String id) {
        targetId = id;
        results.clear();
        resultScroll = 0;
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>(configScreen.catalogTableIds());
        ids.addAll(configScreen.bulkExcludedTableIds(kind(), id));
        scanIds = List.copyOf(ids);
        scanIndex = 0;
        scanning = true;
        waitingServer = false;
        matchesPrepared = configScreen.serverManaged();
        rebuildWidgets();
    }

    private void inspect(String tableId, LootTablePreview preview) {
        inspect(tableId, preview, new java.util.HashSet<>());
    }

    private void inspect(String tableId, LootTablePreview preview, java.util.Set<String> visited) {
        if (!visited.add(tableId)) return;
        BulkLootTableState bulkState = configScreen.findBulkState(tableId);
        if (bulkState != null && bulkState.excludes(kind(), targetId)) {
            if (results.stream().noneMatch(result -> tableId.equals(result.tableId))) {
                LootTableDefinition effectiveBase = bulkState.effective_base.copy();
                LootTableDefinition counted = effectiveBase.copy();
                int direct = mode == Mode.ITEM
                        ? BulkLootTableEditor.removeItem(counted, targetId)
                        : BulkLootTableEditor.removeEnchantment(counted, targetId,
                                EnchantmentEditorScreen.enchantmentIds());
                results.add(new Result(tableId, effectiveBase, Math.max(1, direct),
                        false, false, false, ""));
            }
            return;
        }
        LootTableDefinition effective = effectiveDefinition(tableId, preview);
        if (effective == null) return;
        LootTableDefinition replacement = effective.copy();
        int direct = mode == Mode.ITEM
                ? BulkLootTableEditor.removeItem(replacement, targetId, preview)
                : BulkLootTableEditor.removeEnchantment(replacement, targetId,
                        EnchantmentEditorScreen.enchantmentIds());
        LootTableDefinition configured = configScreen.findEffectiveTable(tableId);
        boolean represented = direct > 0 || includesOriginalPreview(configured) && (mode == Mode.ITEM
                ? previewHasItem(preview, targetId) : previewHasEnchantment(preview, targetId));
        List<String> indirectSources = represented && direct <= 0
                ? indirectSources(preview, targetId) : List.of();
        boolean resolvedSource = false;
        for (String source : indirectSources) {
            if (source.equals(tableId) || results.stream().anyMatch(result -> source.equals(result.tableId))) continue;
            LootTablePreview sourcePreview = BulkLootPreviewIndex.preview(source);
            if (sourcePreview == null || !sourcePreview.available()) continue;
            inspect(source, sourcePreview, visited);
            resolvedSource = true;
        }
        if (resolvedSource) return;
        if (direct <= 0 && !represented) return;
        if (results.stream().anyMatch(result -> tableId.equals(result.tableId))) return;
        replacement.id = tableId;
        replacement.mode = replacement.entryCount() == 0 ? "empty" : "replace";
        results.add(new Result(tableId, effective, direct,
                represented && direct <= 0, direct > 0, direct > 0,
                String.join(", ", indirectSources)));
    }

    private LootTableDefinition effectiveDefinition(String tableId, LootTablePreview preview) {
        LootTableDefinition existing = configScreen.findEffectiveTable(tableId);
        LootTableDefinition original = preview != null && preview.available()
                ? LoadedLootTablesScreen.draftFromPreview(tableId, preview.type(), preview) : null;
        if (existing == null || !existing.enabled) return original;
        if ("empty".equals(existing.mode) || "replace".equals(existing.mode)) return existing.copy();
        if (original == null) return existing.copy();
        for (LootPoolDefinition pool : existing.effectivePools()) original.pools.add(pool.copy());
        original.mode = "replace";
        return original;
    }

    private static boolean previewHasItem(LootTablePreview preview, String itemId) {
        return preview != null && preview.available()
                && preview.entries().stream().anyMatch(entry -> itemId.equals(entry.itemId()));
    }

    static boolean includesOriginalPreview(LootTableDefinition configured) {
        return configured == null || !configured.enabled
                || !("replace".equals(configured.mode) || "empty".equals(configured.mode));
    }

    private static boolean previewHasEnchantment(LootTablePreview preview, String enchantmentId) {
        return preview != null && preview.available() && preview.entries().stream()
                .flatMap(entry -> entry.enchantmentFunctions().stream())
                .anyMatch(rule -> rule.contains(enchantmentId));
    }

    private List<String> indirectSources(LootTablePreview preview, String id) {
        if (preview == null || !preview.available()) return List.of();
        return preview.entries().stream().filter(entry -> mode == Mode.ITEM
                        ? id.equals(entry.itemId())
                        : entry.enchantmentFunctions().stream().anyMatch(rule -> rule.contains(id)))
                .map(entry -> BulkLootPreviewIndex.editableTableId(preview.tableId(), entry.sourceReference()))
                .filter(source -> !source.equals(preview.tableId())).distinct().sorted().toList();
    }

    private List<Candidate> candidates() {
        String cacheKey = mode.name() + '\u0000' + query;
        if (cacheKey.equals(candidateCacheKey)) return candidateCache;
        String lowered = query.strip().toLowerCase(Locale.ROOT);
        Map<String, Candidate> unique = new LinkedHashMap<>();
        if (mode == Mode.ITEM) for (ClientLootStacks.PaletteItem item : ClientLootStacks.palette(query)) {
            if (!item.isEmptyEntry()) unique.putIfAbsent(item.itemId(),
                    new Candidate(item.itemId(), item.name(), item.stack()));
        } else for (String id : EnchantmentEditorScreen.enchantmentIds()) {
            Identifier parsed = Identifier.tryParse(id);
            String name = parsed == null ? id
                    : Component.translatable("enchantment." + parsed.getNamespace() + "." + parsed.getPath()).getString();
            if (lowered.isEmpty() || id.toLowerCase(Locale.ROOT).contains(lowered)
                    || name.toLowerCase(Locale.ROOT).contains(lowered)) {
                unique.put(id, new Candidate(id, name, ClientLootStacks.stack(Items.ENCHANTED_BOOK)));
            }
        }
        candidateCacheKey = cacheKey;
        candidateCache = unique.values().stream().limit(500).toList();
        return candidateCache;
    }

    private void apply() {
        List<Result> affected = results.stream().filter(result -> !result.indirect
                && result.selected != result.initialIncluded).toList();
        if (affected.isEmpty()) return;
        configScreen.capturePreBulkSave(affected.stream().map(result -> result.tableId).toList());
        for (Result result : affected) {
            configScreen.setBulkIncluded(result.tableId, kind(), targetId,
                    result.selected, result.effectiveBase);
            result.initialIncluded = result.selected;
        }
        rebuildWidgets();
    }

    private void restorePreBulkSave() {
        if (!canRestoreCurrentBulk() || !configScreen.restoreBulkTarget(kind(), targetId)) return;
        startScan(targetId);
    }

    private boolean canRestoreCurrentBulk() {
        return targetId != null && configScreen.hasBulkExclusions(kind(), targetId);
    }

    private String kind() {
        return mode == Mode.ITEM ? BulkLootStateEditor.ITEM : BulkLootStateEditor.ENCHANTMENT;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        super.extractBackground(context);
        ScreenStyle.panel(context, leftX(), TOP, leftX() + leftW(), bottom());
        ScreenStyle.panel(context, rightX(), TOP, rightX() + rightW(), bottom());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        super.extractRenderState(context);
        LootTargetBadge.draw(context, minecraft, configScreen, configScreen.targetCompactBadgeLabel());
        context .centeredText(font, title, width / 2, 10, ScreenStyle.TEXT);
        renderCandidates(context, mouseX, mouseY);
        renderResults(context, mouseX, mouseY);
    }

    private void renderCandidates(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        List<Candidate> candidates = candidates();
        suggestionScroll = Math.min(suggestionScroll, Math.max(0, candidates.size() - visibleRows()));
        int end = Math.min(candidates.size(), suggestionScroll + visibleRows());
        for (int index = suggestionScroll; index < end; index++) {
            Candidate candidate = candidates.get(index);
            int y = listY() + (index - suggestionScroll) * ROW;
            boolean selected = candidate.id.equals(targetId);
            boolean hovered = inside(mouseX, mouseY, leftX() + 4, y,
                    suggestionScrollbarX() - leftX() - 6, ROW - 1);
            context.fill(leftX() + 4, y, suggestionScrollbarX() - 2, y + ROW - 1,
                    selected ? 0x775577AA : hovered ? 0x55335588 : 0x44000000);
            context .item(candidate.icon, leftX() + 7, y + 2);
            int textWidth = Math.max(20, suggestionScrollbarX() - (leftX() + 27) - 4);
            context .text(font, ellipsize(candidate.name, textWidth),
                    leftX() + 27, y + 3, ScreenStyle.TEXT);
            context .text(font, ellipsize(candidate.id, textWidth),
                    leftX() + 27, y + 12, 0xFF999999);
        }
        RecipeStyleScrollBar.draw(context, suggestionScrollbarX(), listY(), scrollbarHeight(),
                suggestionScroll, Math.max(0, candidates.size() - visibleRows()),
                draggingSuggestionScrollbar);
    }

    private void renderResults(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        String heading = targetId == null ? Component.translatable("customloottables.bulk.choose").getString()
                : Component.translatable("customloottables.bulk.matches", results.size()).getString();
        context .text(font, ellipsize(heading, rightW() - 12),
                rightX() + 6, TOP + 9, 0xFF8FC7E8);
        if (scanning) context .text(font,
                !configScreen.serverManaged() && !BulkLootPreviewIndex.ready()
                        ? Component.translatable("customloottables.bulk.preindexing",
                                BulkLootPreviewIndex.progress(), BulkLootPreviewIndex.total())
                        : Component.translatable("customloottables.bulk.scanning", scanIndex, scanIds.size()),
                rightX() + 6, TOP + 25, 0xFFFFCC55);
        else if (targetId == null && !configScreen.serverManaged() && !BulkLootPreviewIndex.ready()) {
            context .text(font,
                    Component.translatable("customloottables.bulk.preindexing",
                            BulkLootPreviewIndex.progress(), BulkLootPreviewIndex.total()),
                    rightX() + 6, TOP + 25, 0xFFFFCC55);
        }
        else if (targetId != null && results.isEmpty()) context .centeredText(font,
                Component.translatable("customloottables.bulk.none"), rightX() + rightW() / 2,
                listY() + 20, ScreenStyle.MUTED);
        if (mode == Mode.ENCHANTMENT) context .text(font,
                ellipsize(Component.translatable("customloottables.bulk.enchantment_disable_help").getString(),
                        rightW() - 12), rightX() + 6, TOP + 41, 0xFFFFAA55);

        resultScroll = Math.min(resultScroll, Math.max(0, results.size() - visibleRows()));
        int end = Math.min(results.size(), resultScroll + visibleRows());
        Result hoveredResult = null;
        for (int index = resultScroll; index < end; index++) {
            Result result = results.get(index);
            int y = listY() + (index - resultScroll) * ROW;
            boolean hovered = inside(mouseX, mouseY, rightX() + 4, y,
                    resultScrollbarX() - rightX() - 6, ROW - 1);
            if (hovered) hoveredResult = result;
            int color = result.indirect ? 0x44332200 : result.selected ? 0x66447744 : hovered ? 0x55335588 : 0x44000000;
            context.fill(rightX() + 4, y, resultScrollbarX() - 2, y + ROW - 1, color);
            int markerColor = result.indirect ? 0xFFFFAA44
                    : result.selected ? 0xFF55FF55 : 0xFFFF5555;
            if (result.indirect) {
                CustomLootTableSprites.draw(context, CustomLootTableSprites.EYE,
                        rightX() + 6, y + 2, 16, 16);
            } else {
                CustomLootTableSprites.draw(context, result.selected
                                ? CustomLootTableSprites.ACCEPT : CustomLootTableSprites.REJECT,
                        rightX() + 6, y + 2, 16, 16);
            }
            context .text(font, ellipsize(result.tableId, rightW() - 148),
                    rightX() + 24, y + 6, ScreenStyle.TEXT);
            Component status = result.indirect
                    ? result.indirectSource.isBlank()
                            ? Component.translatable("customloottables.bulk.indirect")
                            : Component.translatable("customloottables.bulk.indirect_via", result.indirectSource)
                    : Component.translatable(result.selected
                            ? "customloottables.bulk.result_included"
                            : "customloottables.bulk.result_excluded", result.directCount);
            context .text(font, ellipsize(status.getString(), 120),
                    rightX() + rightW() - 122, y + 6, markerColor);
        }
        RecipeStyleScrollBar.draw(context, resultScrollbarX(), listY(), scrollbarHeight(),
                resultScroll, Math.max(0, results.size() - visibleRows()), draggingResultScrollbar);
        if (hoveredResult != null) drawWrappedTooltip(context, List.of(Component.translatable(
                hoveredResult.indirect ? "customloottables.bulk.indirect_help"
                        : hoveredResult.selected ? "customloottables.bulk.included_help"
                        : "customloottables.bulk.excluded_help")), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button == 0) {
            setDragging(false);
            draggingSuggestionScrollbar = false;
            draggingResultScrollbar = false;
        }
        if (button == 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, suggestionScrollbarX(),
                listY(), scrollbarHeight(), Math.max(0, candidates().size() - visibleRows()))) {
            draggingSuggestionScrollbar = true;
            setFocused(null);
            setDragging(true);
            updateSuggestionScrollbar(mouseY);
            return true;
        }
        if (button == 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, resultScrollbarX(),
                listY(), scrollbarHeight(), Math.max(0, results.size() - visibleRows()))) {
            draggingResultScrollbar = true;
            setFocused(null);
            setDragging(true);
            updateResultScrollbar(mouseY);
            return true;
        }
        if (button == 0 && mouseY >= listY() && mouseY < bottom()) {
            if (mouseX >= leftX() && mouseX < suggestionScrollbarX()) {
                if (scanning) return true;
                List<Candidate> candidates = candidates();
                int index = suggestionScroll + ((int) mouseY - listY()) / ROW;
                if (index >= 0 && index < candidates.size()) {
                    startScan(candidates.get(index).id);
                    return true;
                }
            }
            if (mouseX >= rightX() && mouseX < resultScrollbarX()) {
                int index = resultScroll + ((int) mouseY - listY()) / ROW;
                if (index >= 0 && index < results.size() && !results.get(index).indirect) {
                    results.get(index).selected = !results.get(index).selected;
                    rebuildWidgets();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double deltaX, double deltaY) {
        int button = event.button();
        if (button != 0 && (draggingSuggestionScrollbar || draggingResultScrollbar)) return false;
        double mouseY = event.y();
        if (button == 0 && draggingSuggestionScrollbar) {
            updateSuggestionScrollbar(mouseY);
            return true;
        }
        if (button == 0 && draggingResultScrollbar) {
            updateResultScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (event.button() != 0 && (draggingSuggestionScrollbar || draggingResultScrollbar)) return false;
        if (event.button() != 0) return super.mouseReleased(event);
        boolean captured = draggingSuggestionScrollbar || draggingResultScrollbar;
        draggingSuggestionScrollbar = false;
        draggingResultScrollbar = false;
        boolean released = super.mouseReleased(event);
        return captured || released;
    }

    private void updateSuggestionScrollbar(double mouseY) {
        suggestionScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listY(), scrollbarHeight(),
                Math.max(0, candidates().size() - visibleRows()));
    }

    private void updateResultScrollbar(double mouseY) {
        resultScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listY(), scrollbarHeight(),
                Math.max(0, results.size() - visibleRows()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int delta = -(int) Math.signum(verticalAmount);
        if (mouseX < rightX()) suggestionScroll = Math.max(0,
                Math.min(Math.max(0, candidates().size() - visibleRows()), suggestionScroll + delta));
        else resultScroll = Math.max(0,
                Math.min(Math.max(0, results.size() - visibleRows()), resultScroll + delta));
        return true;
    }

    private String ellipsize(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    @Override public void onClose() { minecraft.gui.setScreen(configScreen); }

    private enum Mode { ITEM, ENCHANTMENT }
    private record Candidate(String id, String name, ItemStack icon) { }
    private static final class Result {
        private final String tableId;
        private final LootTableDefinition effectiveBase;
        private final int directCount;
        private final boolean indirect;
        private final String indirectSource;
        private boolean selected;
        private boolean initialIncluded;

        private Result(String tableId, LootTableDefinition effectiveBase, int directCount,
                       boolean indirect, boolean selected, boolean initialIncluded,
                       String indirectSource) {
            this.tableId = tableId;
            this.effectiveBase = effectiveBase;
            this.directCount = directCount;
            this.indirect = indirect;
            this.selected = selected;
            this.initialIncluded = initialIncluded;
            this.indirectSource = indirectSource == null ? "" : indirectSource;
        }
    }
}


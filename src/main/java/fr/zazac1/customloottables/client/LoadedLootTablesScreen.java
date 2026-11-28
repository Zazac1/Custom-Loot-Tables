package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import fr.zazac1.customloottables.DefaultLootTableCatalog;
import fr.zazac1.customloottables.BulkLootTableState;
import fr.zazac1.customloottables.EnchantmentDefinition;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewService;
import fr.zazac1.customloottables.MapGenerationDefinition;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Two-pane browser adapted from Custom Recipe's vanilla recipe browser. */
final class LoadedLootTablesScreen extends StyledScreen {
    private static final int ROW_HEIGHT = 22;
    private static final int TOP = 56;
    private static final int SCROLLBAR_WIDTH = RecipeStyleScrollBar.THUMB_WIDTH;
    private final ConfigScreen configScreen;
    private EditBox search;
    private String query = "";
    private String source = "all";
    private String category = "all";
    private String status = "all";
    private int scroll;
    private int previewScroll;
    private int maxPreviewScroll;
    private String selectedId;
    private LootTablePreview selectedPreview;
    private LootTablePreview selectedOriginalPreview;
    private boolean previewLoading;
    private boolean showResult;
    private boolean draggingScrollbar;
    private boolean draggingPreviewScrollbar;
    private String filteredCacheKey = "";
    private List<String> filteredCache = Java8.list();

    LoadedLootTablesScreen(ConfigScreen configScreen) {
        super(new net.minecraft.util.text.TranslationTextComponent("customloottables.defaults.title"));
        this.configScreen = configScreen;
    }

    private int listX() { return 6; }
    private int listW() { return Math.max(190, Math.min(390, width / 2 + 10)); }
    private int listRight() { return listX() + listW(); }
    private int previewX() { return listRight() + 8; }
    private int previewW() { return Math.max(100, width - previewX() - 6); }
    private int panelBottom() { return height - 34; }
    private int panelH() { return panelBottom() - TOP; }
    /** Starts below the "View original loot" button instead of underneath it. */
    private int previewContentTop() { return TOP + 66; }
    private int rowsY() { return TOP + 20; }
    private int visibleRows() { return Math.max(1, (panelBottom() - rowsY() - 3) / ROW_HEIGHT); }
    private int scrollbarX() { return listRight() - SCROLLBAR_WIDTH; }
    private int maxScroll() { return Math.max(0, filtered().size() - visibleRows()); }
    private int searchClearX() { return listX() + listW() - 22; }
    private int scrollbarH() { return panelBottom() - rowsY() - 3; }
    private int previewScrollbarX() { return previewX() + previewW() - RecipeStyleScrollBar.THUMB_WIDTH - 3; }
    private int previewScrollbarY() { return previewContentTop(); }
    private int previewScrollbarH() { return Math.max(16, panelBottom() - 52 - previewContentTop()); }

    @Override
    protected void init() {
        search = new EditBox(font, listX() + 4, 36, listW() - 22, 18,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.defaults.search"));
        search.setBordered(false);
        search.setValue(query);
        search.setHint(new net.minecraft.util.text.TranslationTextComponent("customloottables.defaults.search"));
        search.setResponder(value -> {
            query = value;
            scroll = 0;
            filteredCacheKey = "";
        });
        addRenderableWidget(search);

        int filterGap = 3;
        int filterW = Math.max(1, (previewW() - filterGap * 2) / 3);
        addRenderableWidget(Button.builder(sourceLabel(), button -> {
            source = switch (source) { case "all" -> "vanilla"; case "vanilla" -> "modded"; default -> "all"; };
            resetList();
        }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.defaults.source")))
                .bounds(previewX(), 30, filterW, 20).build());
        addRenderableWidget(Button.builder(categoryLabel(), button -> {
            category = switch (category) {
                case "all" -> "chest"; case "chest" -> "block"; case "block" -> "entity";
                case "entity" -> "gameplay"; case "gameplay" -> "other"; default -> "all";
            };
            resetList();
        }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.defaults.type")))
                .bounds(previewX() + filterW + filterGap, 30, filterW, 20).build());
        addRenderableWidget(Button.builder(statusLabel(), button -> {
            status = switch (status) { case "all" -> "configured"; case "configured" -> "available"; default -> "all"; };
            resetList();
        }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.defaults.status")))
                .bounds(previewX() + (filterW + filterGap) * 2, 30, filterW, 20).build());

        List<String> ids = filtered();
        scroll = Math.min(scroll, Math.max(0, ids.size() - visibleRows()));
        if (selectedId != null) addPreviewControls();
        int saveY = height - 26;
        String saveLabel = new net.minecraft.util.text.TranslationTextComponent("customloottables.button.save").getString();
        addRenderableWidget(Button.builder(new net.minecraft.util.text.StringTextComponent(""), button -> configScreen.saveFromSubmenu())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.library.save")))
                 .bounds(width / 2 - 100, saveY, 200, 22).build());
        addLegacyRenderable((ctx, mouseX, mouseY, delta) -> {
            int iconX = width / 2 - font.width(saveLabel) / 2 - 20;
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.SAVE, iconX, saveY + 3, 16, 16);
            ctx .drawCenteredString(font, saveLabel, width / 2, saveY + 7, 0xFFFFFFFF);
        });
    }

    private void addPreviewControls() {
        int x = previewX() + 6;
        int w = previewW() - 12;
        int actionY = panelBottom() - 48;
        Button view = Button.builder(new net.minecraft.util.text.TranslationTextComponent(showResult
                        ? "customloottables.preview.view_result" : "customloottables.preview.view_original"), button -> {
                    showResult = !showResult;
                    rebuildWidgets();
                }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.defaults.view")))
                 .bounds(x, TOP + 44, w, 18).build();
        view.active = basePreview() != null;
        addRenderableWidget(view);

        int gap = 4;
        int buttonW = Math.max(42, (w - gap) / 2);
        boolean editingExisting = configScreen.hasEffectiveTable(selectedId);
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.edit"),
                        button -> editSelected())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent(editingExisting
                        ? "customloottables.tooltip.defaults.customize"
                        : "customloottables.preview.edit_warning")))
                 .bounds(x, actionY, w, 20).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.empty"),
                button -> emptySelected()).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.defaults.empty")))
                 .bounds(x, actionY + 22, buttonW, 20).build());
        Button restore = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.restore"),
                button -> restoreOriginal()).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.defaults.restore")))
                 .bounds(x + buttonW + gap, actionY + 22, buttonW, 20).build();
        restore.active = configScreen.hasTargetTable(selectedId);
        addRenderableWidget(restore);
        addLegacyRenderable((ctx, mouseX, mouseY, delta) -> {
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.EYE, x + 2, TOP + 45, 16, 16);
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.ADD, x + 2, actionY + 2, 16, 16);
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.REJECT, x + 2, actionY + 24, 16, 16);
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.RESET,
                    x + buttonW + gap + 2, actionY + 24, 16, 16);
        });
    }

    private ITextComponent sourceLabel() { return new net.minecraft.util.text.TranslationTextComponent("customloottables.defaults.source." + source); }
    private ITextComponent categoryLabel() { return new net.minecraft.util.text.TranslationTextComponent("customloottables.defaults.category." + category); }
    private ITextComponent statusLabel() { return new net.minecraft.util.text.TranslationTextComponent("customloottables.defaults.status." + status); }

    private void resetList() { scroll = 0; filteredCacheKey = ""; rebuildWidgets(); }

    private List<String> filtered() {
        String key = query + '\u0000' + source + '\u0000' + category + '\u0000' + status
                + '\u0000' + configScreen.modelRevision();
        if (key.equals(filteredCacheKey)) return filteredCache;
        String lowered = query.trim().toLowerCase(Locale.ROOT);
        List<String> catalogue = configScreen.catalogTableIds();
        Set<String> configuredIds = new HashSet<>();
        configScreen.tables().stream().filter(table -> table.enabled)
                .map(table -> table.id).forEach(configuredIds::add);
        filteredCache = catalogue.stream().filter(id -> {
            String tableSource = DefaultLootTableCatalog.source(id);
            String tableCategory = DefaultLootTableCatalog.category(id);
            boolean configured = configuredIds.contains(id);
            boolean sourceMatch = "all".equals(source) || source.equals(tableSource);
            boolean categoryMatch = "all".equals(category) || category.equals(tableCategory)
                    || ("other".equals(category) && !Java8.list("chest", "block", "entity", "gameplay").contains(tableCategory));
            boolean statusMatch = "all".equals(status) || ("configured".equals(status) && configured)
                    || ("available".equals(status) && !configured);
            return sourceMatch && categoryMatch && statusMatch
                    && (lowered.isEmpty() || id.toLowerCase(Locale.ROOT).contains(lowered));
        }).collect(java.util.stream.Collectors.toList());
        filteredCacheKey = key;
        return filteredCache;
    }

    private void select(String id) {
        selectedId = id;
        selectedPreview = null;
        selectedOriginalPreview = loadOriginalPreview(id);
        previewLoading = true;
        // A configured table should open on the version that will actually be used in game.
        // The original resource remains available through the view toggle.
        showResult = configScreen.hasEffectiveTable(id) && !configScreen.isOriginalRestored(id);
        if (configScreen.serverManaged()) {
            if (!ClientNetworking.requestPreview(id)) {
                previewLoading = false;
                selectedPreview = ClientLootTablePreviewLoader.load(id);
            }
        } else {
            LootTablePreview preview = minecraft.getSingleplayerServer() == null ? null : LootTablePreviewService.preview(id);
            if (preview == null || !preview.available()) preview = ClientLootTablePreviewLoader.load(id);
            selectedPreview = preview;
            previewLoading = false;
        }
        rebuildWidgets();
    }

    void showConfiguredResult() {
        showResult = selectedId != null
                && configScreen.hasEffectiveTable(selectedId)
                && !configScreen.isOriginalRestored(selectedId);
        previewScroll = 0;
    }

    void applyPreview(LootTablePreview preview) {
        if (preview == null || selectedId == null || !selectedId.equals(preview.tableId())) return;
        selectedPreview = preview;
        previewLoading = false;
        rebuildWidgets();
    }

    private void editSelected() {
        LootTableDefinition existing = configScreen.findTargetTable(selectedId);
        if (existing != null && existing.enabled) {
            minecraft.setScreen(LootTableEditorScreen.editLoadedTable(configScreen, this, existing, false));
            return;
        }
        LootTableDefinition definition = draftFromPreview(selectedId, previewType(), basePreview());
        if (existing != null) {
            minecraft.setScreen(LootTableEditorScreen.editRestoredTable(
                    configScreen, this, existing, definition));
        } else {
            minecraft.setScreen(LootTableEditorScreen.editLoadedTable(configScreen, this, definition, true));
        }
    }

    static LootTableDefinition draftFromPreview(String id, String type, LootTablePreview preview) {
        LootTableDefinition definition = new LootTableDefinition();
        definition.id = id;
        definition.type = type;
        definition.mode = "replace";
        definition.rolls = 1;
        definition.entries.clear();
        if (preview != null && preview.available()) {
            for (LootTablePreview.Pool previewPool : preview.pools()) {
                LootPoolDefinition pool = new LootPoolDefinition();
                pool.name = "Pool " + (previewPool.index() + 1);
                pool.raw_json = previewPool.rawJson();
                pool.conditions_json = previewPool.conditionsJson();
                pool.functions_json = previewPool.functionsJson();
                pool.rolls_json = readPoolProperty(previewPool.rawJson(), "rolls", "1");
                pool.bonus_rolls_json = readPoolProperty(previewPool.rawJson(), "bonus_rolls", "0");
                pool.rolls = simpleInt(previewPool.rolls(), 1);
                pool.bonus_rolls = simpleDouble(previewPool.bonusRolls(), 0.0D);
                for (LootTablePreview.Entry entry : previewPool.entries()) pool.entries.add(copyEntry(entry));
                definition.pools.add(pool);
            }
            // Legacy packet/data fallback: old previews contain a flat list only.
            if (definition.pools.isEmpty() && !preview.entries().isEmpty()) {
                LootPoolDefinition pool = new LootPoolDefinition();
                pool.name = "Pool 1";
                for (LootTablePreview.Entry entry : preview.entries()) pool.entries.add(copyEntry(entry));
                definition.pools.add(pool);
            }
        }
        return definition;
    }

    /**
     * Compatibility view used by integrations which still expect the editor's
     * pre-pool flat entry list.  The normal editor keeps the full pool model.
     */
    static LootTableDefinition createEditDraft(String id, String type, LootTablePreview preview) {
        LootTableDefinition definition = draftFromPreview(id, type, preview);
        List<LootEntryDefinition> flattened = definition.allEntries().stream()
                .map(LootEntryDefinition::copy)
                .collect(java.util.stream.Collectors.toList());
        definition.entries.clear();
        definition.entries.addAll(flattened);
        definition.pools.clear();
        return definition;
    }

    private static LootEntryDefinition copyEntry(LootTablePreview.Entry entry) {
                LootEntryDefinition copy = new LootEntryDefinition();
                copy.item_id = entry.itemId();
                copy.stack_data = entry.stackData();
                copy.custom_item_name = entry.customItemName();
                copy.source_reference = entry.sourceReference();
                copy.raw_json = entry.rawJson();
                copy.entry_type = entry.entryType();
                copy.conditions_json = entry.conditionsJson();
                copy.functions_json = entry.functionsJson();
                copy.origin = entry.origin();
                copy.detected_enchantment_functions.addAll(entry.enchantmentFunctions());
                readWeightedEnchantments(copy);
                var detectedMap = fr.zazac1.customloottables.MapGenerationDefinition
                        .fromFunctions(copy.functions_json);
                copy.map_generation = detectedMap.enabled ? detectedMap : null;
                copy.weight = Math.max(1, entry.weight());
                if ("empty".equals(copy.entry_type)) {
                    copy.min_count = 0;
                    copy.max_count = 0;
                } else {
                    copy.min_count = Math.max(1, entry.minCount());
                    copy.max_count = Math.max(copy.min_count, entry.maxCount());
                }
        return copy;
    }

    /** Keeps CLT weighted rules editable when a loaded/effective table is copied back into the editor. */
    private static void readWeightedEnchantments(LootEntryDefinition entry) {
        if (entry.functions_json == null || entry.functions_json.trim().isEmpty()) return;
        try {
            for (JsonElement functionElement : new JsonParser().parse(entry.functions_json).getAsJsonArray()) {
                if (!functionElement.isJsonObject()) continue;
                var function = functionElement.getAsJsonObject();
                if (!function.has("function") || !"customloottables:weighted_enchantments".equals(
                        function.get("function").getAsString()) || !function.has("options")
                        || !function.get("options").isJsonArray()) continue;
                for (JsonElement optionElement : function.getAsJsonArray("options")) {
                    if (!optionElement.isJsonObject()) continue;
                    var option = optionElement.getAsJsonObject();
                    if (!option.has("enchantment")) continue;
                    EnchantmentDefinition definition = new EnchantmentDefinition();
                    definition.enchantment_id = option.get("enchantment").getAsString();
                    definition.chance = option.has("chance") ? option.get("chance").getAsDouble() : 100.0D;
                    if (option.has("level_weights") && option.get("level_weights").isJsonArray()) {
                        for (JsonElement weight : option.getAsJsonArray("level_weights")) {
                            definition.level_weights.add(Math.max(0, weight.getAsInt()));
                        }
                    }
                    if (definition.level_weights.isEmpty()) definition.level_weights.add(1);
                    entry.enchantments.add(definition);
                }
            }
        } catch (RuntimeException ignored) { }
    }

    private static String readPoolProperty(String rawJson, String property, String fallback) {
        try {
            var object = new com.google.gson.JsonParser().parse(rawJson).getAsJsonObject();
            return object.has(property) ? object.get(property).toString() : fallback;
        } catch (RuntimeException ignored) { return fallback; }
    }

    private static int simpleInt(String description, int fallback) {
        try { return Math.max(0, (int) Math.floor(Double.parseDouble(description))); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static double simpleDouble(String description, double fallback) {
        try { return Math.max(0.0D, Double.parseDouble(description)); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private void emptySelected() {
        LootTableDefinition definition = new LootTableDefinition();
        definition.id = selectedId;
        definition.type = previewType();
        definition.mode = "empty";
        definition.entries.clear();
        installDefinition(definition);
        showResult = true;
        filteredCacheKey = "";
        rebuildWidgets();
    }

    private void restoreOriginal() {
        configScreen.restoreOriginal(selectedId);
        selectedOriginalPreview = loadOriginalPreview(selectedId);
        showResult = false;
        filteredCacheKey = "";
        rebuildWidgets();
    }

    private void installDefinition(LootTableDefinition definition) {
        LootTableDefinition local = configScreen.findTargetTable(selectedId);
        if (local != null) configScreen.replaceTable(local, definition);
        else configScreen.addTable(definition);
    }

    private String previewType() {
        LootTablePreview preview = basePreview();
        String type = preview == null ? DefaultLootTableCatalog.category(selectedId) : preview.type();
        return Java8.list("chest", "block", "entity", "fishing", "gift").contains(type) ? type : "generic";
    }

    private List<LootTablePreview.Pool> shownPools() {
        LootTablePreview base = basePreview();
        if (base == null) return Java8.list();
        if (!showResult) return base.pools();
        LootTableDefinition custom = configScreen.findEffectiveTable(selectedId);
        if (custom == null || !custom.enabled) return base.pools();
        List<LootTablePreview.Pool> result = new ArrayList<>();
        if ("append".equals(custom.mode)) result.addAll(base.pools());
        if (!"empty".equals(custom.mode)) {
            BulkLootTableState bulkState = configScreen.findBulkState(selectedId);
            if (bulkState != null) {
                // Keep the original entries in this explanatory preview. Excluded items are
                // rendered as red, disabled ghosts below; the runtime replacement still
                // omits them and the active-item counter does not include them.
                LootTableDefinition visual = bulkState.effective_base.copy();
                result.addAll(previewPools(visual, result.size()));
            } else result.addAll(previewPools(custom, result.size()));
        }
        return Java8.listCopy(result);
    }

    private LootTablePreview loadOriginalPreview(String id) {
        LootTablePreview original = minecraft.getSingleplayerServer() == null ? null : LootTablePreviewService.originalPreview(id);
        if (original == null || !original.available()) original = ClientLootTablePreviewLoader.load(id);
        return original;
    }

    private LootTablePreview basePreview() {
        return originalOrEffective(selectedOriginalPreview, selectedPreview);
    }

    static LootTablePreview originalOrEffective(LootTablePreview original, LootTablePreview effective) {
        return original != null && original.available() ? original : effective;
    }

    private static List<LootTablePreview.Pool> previewPools(LootTableDefinition definition, int startIndex) {
        List<LootTablePreview.Pool> result = new ArrayList<>();
        for (var pool : definition.effectivePools()) {
            List<LootTablePreview.Entry> entries = pool.entries.stream().map(entry ->
                    new LootTablePreview.Entry(entry.item_id, entry.weight, entry.min_count, entry.max_count,
                            startIndex + result.size(), !"[]".equals(entry.conditions_json), entry.stack_data,
                            entry.custom_item_name, entry.source_reference, entry.entry_type, entry.raw_json,
                            entry.conditions_json, entry.functions_json, entry.origin,
                            entry.enchantments.stream().map(enchantment -> {
                                StringBuilder text = new StringBuilder(enchantment.enchantment_id)
                                        .append(" · ").append(enchantment.chance).append('%');
                                for (int level = 0; level < enchantment.level_weights.size(); level++) {
                                    int weight = enchantment.level_weights.get(level);
                                    if (weight > 0) text.append(" · L").append(level + 1).append('×').append(weight);
                                }
                                return text.toString();
                            }).collect(java.util.stream.Collectors.toList()))).collect(java.util.stream.Collectors.toList());
            result.add(new LootTablePreview.Pool(startIndex + result.size(), Integer.toString(pool.rolls),
                    Double.toString(pool.bonus_rolls), entries, !"[]".equals(pool.conditions_json),
                    !"[]".equals(pool.functions_json), pool.conditions_json, pool.functions_json, pool.raw_json));
        }
        return Java8.listCopy(result);
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        drawPanel(context, listX(), TOP, listW(), panelH());
        drawPanel(context, previewX(), TOP, previewW(), panelH());
        context.fill(listX(), 30, listRight(), 50, 0xFF000000);
        context.renderOutline(listX(), 30, listW(), 20, 0xFFAAAAAA);
        if (mouseX >= searchClearX() && mouseX < listRight() && mouseY >= 30 && mouseY < 50) {
            context.fill(searchClearX(), 30, listRight(), 50, 0x443355BB);
        }
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        LootTargetBadge.draw(context, minecraft, configScreen, configScreen.targetCompactBadgeLabel());
        context.drawCenteredString(font, title, width / 2, 8, ScreenStyle.TEXT);
        CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                searchClearX() + 1, 31, 18, 18);

        List<String> ids = filtered();
        context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.defaults.results", ids.size()),
                listX() + 4, TOP + 6, 0xFFFFEE88);
        for (int row = 0; row < visibleRows() && scroll + row < ids.size(); row++) {
            String id = ids.get(scroll + row);
            int y = rowsY() + row * ROW_HEIGHT;
            boolean restored = configScreen.isOriginalRestored(id);
            boolean configured = configScreen.hasEffectiveTable(id);
            boolean selected = id.equals(selectedId);
            context.fill(listX() + 2, y, scrollbarX() - 2, y + 20,
                    selected ? 0x665577AA : configured ? 0x44337733 : 0x33000000);
            Item icon = representativeItem(id);
            if (icon != Items.AIR) context.renderItem(ClientLootStacks.stack(icon), listX() + 4, y + 2);
            int textX = listX() + 23;
            int badgeW = configured || restored ? 50 : 0;
            String label = ellipsize(id, Math.max(20, scrollbarX() - textX - badgeW - 6));
            context.drawString(font, label, textX, y + 6,
                    configured ? ScreenStyle.GREEN : ScreenStyle.TEXT);
            if (configured || restored) context .drawString(font,
                    restored ? "ORIGINAL" : "EDIT", scrollbarX() - 50, y + 6,
                    restored ? ScreenStyle.MUTED : ScreenStyle.GREEN);
        }
        renderScrollbar(context, ids.size());
        renderPreview(context, mouseX, mouseY);
    }

    private void renderPreview(GuiGraphics context, int mouseX, int mouseY) {
        int center = previewX() + previewW() / 2;
        if (selectedId == null) {
            context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.select"),
                    center, TOP + 16, ScreenStyle.MUTED);
            return;
        }
        context.drawCenteredString(font, ellipsize(selectedId, previewW() - 12),
                center, TOP + 8, ScreenStyle.TEXT);
        LootTableDefinition configured = configScreen.findEffectiveTable(selectedId);
        String statusText = configured == null ? new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.unmodified").getString()
                : configScreen.isOriginalRestored(selectedId) ? new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.restored").getString()
                : configured.mode.toUpperCase(Locale.ROOT);
        boolean restored = configScreen.isOriginalRestored(selectedId);
        context .drawCenteredString(font, statusText, center, TOP + 21,
                configured == null || restored ? ScreenStyle.MUTED : ScreenStyle.GREEN);
        if (previewLoading) {
            context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.loading"),
                    center, TOP + 78, ScreenStyle.MUTED);
            return;
        }
        LootTablePreview displayedPreview = basePreview();
        if (displayedPreview == null || !displayedPreview.available()) {
            context .drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.unavailable"),
                    center, TOP + 78, ScreenStyle.RED);
            return;
        }
        List<LootTablePreview.Pool> pools = shownPools();
        BulkLootTableState bulkState = showResult ? configScreen.findBulkState(selectedId) : null;
        int shownEntryCount = (int) pools.stream().flatMap(pool -> pool.entries().stream())
                .filter(entry -> !isBulkExcludedItem(entry, bulkState)).count();
        String details = new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.details", pools.size(), shownEntryCount).getString();
        if (pools.stream().anyMatch(LootTablePreview.Pool::conditional)) {
            details += " · " + new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.conditional").getString();
        }
        context .drawCenteredString(font, ellipsize(details, previewW() - 12), center, TOP + 33, ScreenStyle.MUTED);

        int columns = Math.max(1, (previewW() - 18) / 24);
        int contentY = previewContentTop() + 4 - previewScroll;
        int clipBottom = panelBottom() - 52;
        HoveredEntry hovered = null;
        context.enableScissor(previewX() + 2, previewContentTop(), previewX() + previewW() - 2, clipBottom);
        if (bulkState != null) {
            List<String> exclusions = new ArrayList<>();
            exclusions.addAll(bulkState.excluded_items);
            exclusions.addAll(bulkState.excluded_enchantments);
            String exclusionText = new net.minecraft.util.text.TranslationTextComponent("customloottables.library.bulk_exclusions",
                    String.join(", ", exclusions)).getString();
            context .drawString(font, ellipsize(exclusionText, previewW() - 20),
                    previewX() + 9, contentY + 2, ScreenStyle.RED);
            contentY += 16;
        }
        for (int poolIndex = 0; poolIndex < pools.size(); poolIndex++) {
            LootTablePreview.Pool pool = pools.get(poolIndex);
            int rows = Math.max(1, (pool.entries().size() + columns - 1) / columns);
            List<LootTablePreview.Entry> disabledEntries = pool.entries().stream()
                    .filter(entry -> isBulkExcludedItem(entry, bulkState)).collect(java.util.stream.Collectors.toList());
            int disabledLabelHeight = disabledEntries.isEmpty() ? 0 : 14;
            int poolHeight = 28 + rows * 24 + disabledLabelHeight;
            context.fill(previewX() + 5, contentY, previewX() + previewW() - 5,
                    contentY + poolHeight - 4, 0x55202A35);
            context .renderOutline(previewX() + 5, contentY, previewW() - 10, poolHeight - 4,
                    pool.conditional() ? 0xFFCCAA44 : 0xFF40506A);
            String header = new net.minecraft.util.text.TranslationTextComponent("customloottables.pool.header", poolIndex + 1,
                    pool.rolls(), pool.bonusRolls()).getString();
            context .drawString(font, ellipsize(header, previewW() - 20),
                    previewX() + 9, contentY + 5, 0xFF8FC7E8);
            if (pool.functional() || pool.conditional()) context .drawString(font,
                    new net.minecraft.util.text.TranslationTextComponent("customloottables.pool.advanced"), previewX() + 9, contentY + 16,
                    ScreenStyle.MUTED);
            if (pool.entries().isEmpty()) context .drawCenteredString(font,
                    new net.minecraft.util.text.TranslationTextComponent("customloottables.pool.empty"), center, contentY + 33, ScreenStyle.MUTED);
            for (int index = 0; index < pool.entries().size(); index++) {
                LootTablePreview.Entry entry = pool.entries().get(index);
                boolean bulkExcluded = isBulkExcludedItem(entry, bulkState);
                int x = previewX() + 9 + (index % columns) * 24;
                int y = contentY + 26 + (index / columns) * 24;
                context.fill(x, y, x + 20, y + 20, bulkExcluded ? 0xAA551111
                        : entry.conditional() ? 0xAA554400 : 0xAA303030);
                context .renderOutline(x, y, 20, 20, bulkExcluded ? 0xFFFF4444
                        : entry.conditional() ? 0xFFFFCC44 : 0xFF666666);
                ItemStack stack = previewStack(entry);
                if (!stack.isEmpty()) {
                    context .renderItem(stack, x + 2, y + 2);
                    context .renderItemDecorations(font, stack, x + 2, y + 2,
                            entry.maxCount() > 1 ? Integer.toString(entry.maxCount()) : null);
                } else context .drawCenteredString(font,
                        new net.minecraft.util.text.StringTextComponent(LootEntryDisplay.symbol(entry.entryType())), x + 10, y + 6,
                        0xFFCC88FF);
                if (bulkExcluded) {
                    context.fill(x + 1, y + 1, x + 19, y + 19, 0x55330000);
                }
                if (mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20) {
                    hovered = new HoveredEntry(entry, pool);
                }
            }
            if (!disabledEntries.isEmpty()) {
                String disabledNames = disabledEntries.stream().map(this::previewEntryName)
                        .distinct().sorted().collect(java.util.stream.Collectors.joining(", "));
                String disabledText = new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.bulk_disabled",
                        disabledNames).getString();
                context .drawString(font, ellipsize(disabledText, previewW() - 20),
                        previewX() + 9, contentY + 28 + rows * 24, ScreenStyle.RED);
            }
            contentY += poolHeight;
        }
        if (!selectedPreview.runtimeEntries().isEmpty()) {
            contentY += 4;
            context.fill(previewX() + 5, contentY, previewX() + previewW() - 5,
                    contentY + 22 + selectedPreview.runtimeEntries().size() * 18, 0x55352818);
            context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.runtime.title"),
                    previewX() + 9, contentY + 6, 0xFFFFAA55);
            contentY += 22;
            for (LootTablePreview.RuntimeEntry runtime : selectedPreview.runtimeEntries()) {
                ResourceLocation runtimeId = ResourceLocation.tryParse(runtime.itemId());
                if (runtimeId != null && Registry.ITEM.keySet().contains(runtimeId)) {
                    context.renderItem(ClientLootStacks.stack(runtimeId), previewX() + 9, contentY);
                }
                String runtimeText = runtime.itemId() + " · " + runtime.observations() + "×"
                        + (runtime.representedStatically() ? "" : " · "
                        + new net.minecraft.util.text.TranslationTextComponent("customloottables.runtime.not_static").getString());
                context .drawString(font, ellipsize(runtimeText, previewW() - 40),
                        previewX() + 29, contentY + 5,
                        runtime.representedStatically() ? ScreenStyle.MUTED : 0xFFFFAA55);
                contentY += 18;
            }
        }
        context.disableScissor();
        int contentHeight = contentY + previewScroll - (previewContentTop() + 4);
        maxPreviewScroll = Math.max(0, contentHeight - Math.max(1, clipBottom - previewContentTop()));
        previewScroll = Math.min(previewScroll, maxPreviewScroll);
        RecipeStyleScrollBar.draw(context, previewScrollbarX(), previewScrollbarY(), previewScrollbarH(),
                previewScroll, maxPreviewScroll, draggingPreviewScrollbar);
        if (pools.isEmpty()) context .drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent(showResult ? "customloottables.preview.no_result" : "customloottables.preview.no_items"),
                center, TOP + 78, ScreenStyle.MUTED);
        if (hovered != null) drawProgressiveItemTooltip(context,
                tooltip(hovered.entry(), hovered.pool()), mouseX, mouseY);
    }

    private ItemStack previewStack(LootTablePreview.Entry entry) {
        LootEntryDefinition definition = new LootEntryDefinition();
        definition.item_id = entry.itemId();
        definition.stack_data = entry.stackData();
        definition.custom_item_name = entry.customItemName();
        definition.source_reference = entry.sourceReference();
        return ClientLootStacks.fromEntry(definition);
    }

    private boolean isBulkExcludedItem(LootTablePreview.Entry entry, BulkLootTableState state) {
        if (state == null || entry == null || state.excluded_items.isEmpty()) return false;
        if (state.excluded_items.contains(entry.itemId())) return true;
        String raw = entry.rawJson() == null ? "" : entry.rawJson();
        return state.excluded_items.stream().anyMatch(raw::contains);
    }

    private String previewEntryName(LootTablePreview.Entry entry) {
        ItemStack stack = previewStack(entry);
        return stack.isEmpty() ? entry.itemId() : stack.getHoverName().getString();
    }

    private List<ITextComponent> tooltip(LootTablePreview.Entry entry, LootTablePreview.Pool pool) {
        if ("empty".equals(entry.entryType())) {
            List<ITextComponent> lines = new ArrayList<>();
            lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.empty_slot"));
            lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.empty_weight", entry.weight()));
            lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.empty_help"));
            lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.entry_type", entry.entryType()));
            lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.origin", entry.origin()));
            addConditions(lines, entry, pool);
            return lines;
        }
        ResourceLocation id = ResourceLocation.tryParse(entry.itemId());
        ItemStack displayStack = ClientLootStacks.stack(id);
        String name = displayStack.isEmpty()
                ? LootEntryDisplay.label(entry.entryType(), entry.itemId(), entry.sourceReference()).getString()
                : displayStack.getHoverName().getString();
        List<ITextComponent> lines = new ArrayList<>();
        lines.add(new net.minecraft.util.text.StringTextComponent(name));
        if (!entry.itemId().trim().isEmpty()) {
            lines.add(new net.minecraft.util.text.StringTextComponent(entry.itemId()).withStyle(style -> style.withColor(net.minecraft.util.text.Color.fromRgb(0xAAAAAA))));
        } else if (!entry.sourceReference().trim().isEmpty()) {
            lines.add(new net.minecraft.util.text.StringTextComponent(entry.sourceReference()).withStyle(style -> style.withColor(net.minecraft.util.text.Color.fromRgb(0xAAAAAA))));
        }
        if ("item".equals(entry.entryType())) lines.add(new net.minecraft.util.text.TranslationTextComponent(
                "customloottables.preview.item_details", entry.minCount(), entry.maxCount(), entry.weight()));
        else lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.empty_weight", entry.weight()));
        lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.entry_type", entry.entryType()));
        lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.origin", entry.origin()));
        if (!entry.enchantmentFunctions().isEmpty()) {
            if (hasShiftDown()) {
                for (String function : entry.enchantmentFunctions()) {
                    lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.enchantment_function", function));
                }
            } else {
                lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.hold_shift_details")
                        .withStyle(style -> style.withColor(net.minecraft.util.text.Color.fromRgb(0xFFCC55))));
            }
        }
        MapGenerationDefinition map = MapGenerationDefinition.fromFunctions(entry.functionsJson());
        if (map.enabled) lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.maps.tooltip_summary",
                map.destination, map.decoration, map.zoom, map.search_radius));
        addConditions(lines, entry, pool);
        return lines;
    }

    private void addConditions(List<ITextComponent> lines, LootTablePreview.Entry entry, LootTablePreview.Pool pool) {
        List<String> conditions = LootConditionDescriptions.describe(
                pool == null ? "[]" : pool.conditionsJson(), entry.conditionsJson());
        if (conditions.isEmpty()) {
            if (entry.conditional()) lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.item_conditional"));
            return;
        }
        lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.title"));
        conditions.forEach(condition -> lines.add(new net.minecraft.util.text.StringTextComponent(condition)
                .withStyle(style -> style.withColor(net.minecraft.util.text.Color.fromRgb(condition.startsWith("JSON:") ? 0x888888 : 0xFFCC55)))));
    }

    private Item representativeItem(String id) {
        LootTableDefinition configured = configScreen.findEffectiveTable(id);
        if (configured != null && !configured.allEntries().isEmpty()) {
            ResourceLocation itemId = ResourceLocation.tryParse(configured.allEntries().get(0).item_id);
            if (itemId != null && Registry.ITEM.keySet().contains(itemId)) {
                return Registry.ITEM.get(itemId);
            }
        }
        return switch (DefaultLootTableCatalog.category(id)) {
            case "chest" -> Items.CHEST; case "block" -> Items.GRASS_BLOCK; case "entity" -> Items.ZOMBIE_HEAD;
            case "fishing" -> Items.FISHING_ROD; default -> Items.BOOK;
        };
    }

    private String ellipsize(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        String suffix = "…";
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width(suffix))) + suffix;
    }

    @com.github.bsideup.jabel.Desugar
    private record HoveredEntry(LootTablePreview.Entry entry, LootTablePreview.Pool pool) { }

    private void drawPanel(GuiGraphics context, int x, int y, int w, int h) {
        context.fill(x, y, x + w, y + h, 0x99141A20);
        context.renderOutline(x, y, w, h, 0xFF40506A);
    }

    private void renderScrollbar(GuiGraphics context, int count) {
        RecipeStyleScrollBar.draw(context, scrollbarX(), rowsY(), scrollbarH(), scroll,
                Math.max(0, count - visibleRows()), draggingScrollbar);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (mouseX >= previewX() && mouseX < previewX() + previewW()) {
            previewScroll = Math.max(0, Math.min(maxPreviewScroll,
                    previewScroll - (int) Math.signum(amount) * 18));
            return true;
        }
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(amount)));
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 1 && mouseX >= searchClearX() && mouseX < listRight()
                && mouseY >= 30 && mouseY < 50) {
            query = "";
            search.setValue("");
            resetList();
            return true;
        }
        if (button == 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, scrollbarX(), rowsY(), scrollbarH(), maxScroll())) {
            draggingScrollbar = true;
            updateScrollbar(mouseY);
            return true;
        }
        if (button == 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, previewScrollbarX(),
                previewScrollbarY(), previewScrollbarH(), maxPreviewScroll)) {
            draggingPreviewScrollbar = true;
            previewScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, previewScrollbarY(),
                    previewScrollbarH(), maxPreviewScroll);
            return true;
        }
        if (button == 0 && mouseX >= listX() + 2 && mouseX < scrollbarX()
                && mouseY >= rowsY() && mouseY < panelBottom()) {
            List<String> ids = filtered();
            int row = ((int) mouseY - rowsY()) / ROW_HEIGHT;
            int index = scroll + row;
            if (row >= 0 && row < visibleRows() && index < ids.size()) {
                select(ids.get(index));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingScrollbar) { updateScrollbar(mouseY); return true; }
        if (draggingPreviewScrollbar) {
            previewScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, previewScrollbarY(),
                    previewScrollbarH(), maxPreviewScroll);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        draggingPreviewScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateScrollbar(double mouseY) {
        int next = RecipeStyleScrollBar.valueFromMouse(mouseY, rowsY(), scrollbarH(), maxScroll());
        if (next != scroll) scroll = next;
    }

    @Override public void onClose() { minecraft.setScreen(configScreen); }
}

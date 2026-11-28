package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.DefaultLootTableCatalog;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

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
    private boolean restoreSearchFocus;
    private int pendingSearchTicks = -1;
    private String selectedId;
    private LootTablePreview selectedPreview;
    private boolean previewLoading;
    private boolean showResult;
    private boolean draggingScrollbar;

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
    private int rowsY() { return TOP + 20; }
    private int visibleRows() { return Math.max(1, (panelBottom() - rowsY() - 3) / ROW_HEIGHT); }
    private int scrollbarX() { return listRight() - SCROLLBAR_WIDTH; }
    private int maxScroll() { return Math.max(0, filtered().size() - visibleRows()); }
    private int searchClearX() { return listX() + listW() - 22; }
    private int scrollbarH() { return panelBottom() - rowsY() - 3; }

    @Override
    protected void init() {
        search = new EditBox(font, listX() + 4, 36, listW() - 22, 18,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.defaults.search"));
        search.setBordered(false);
        search.setValue(query);
        search.setHint(new net.minecraft.util.text.TranslationTextComponent("customloottables.defaults.search"));
        search.setResponder(value -> {
            query = value;
            restoreSearchFocus = true;
            pendingSearchTicks = 3;
        });
        addRenderableWidget(search);
        if (restoreSearchFocus) {
            setFocused(search);
            search.setFocused(true);
            restoreSearchFocus = false;
        }

        int filterGap = 3;
        int filterW = Math.max(38, (previewW() - filterGap * 2) / 3);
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
        int rowButtonW = listW() - SCROLLBAR_WIDTH - 4;
        for (int row = 0; row < visibleRows() && scroll + row < ids.size(); row++) {
            String id = ids.get(scroll + row);
            int y = rowsY() + row * ROW_HEIGHT;
            addRenderableWidget(Button.builder(new net.minecraft.util.text.StringTextComponent(""), button -> select(id))
                    .bounds(listX() + 2, y, rowButtonW, 20).build());
        }

        if (selectedId != null) addPreviewControls();
        int saveY = height - 26;
        String saveLabel = new net.minecraft.util.text.TranslationTextComponent("customloottables.button.save").getString();
        addRenderableWidget(Button.builder(new net.minecraft.util.text.StringTextComponent(""), button -> configScreen.saveFromSubmenu())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.library.save")))
                .bounds(width / 2 - 100, saveY, 200, 22).build());
        addLegacyRenderable((ctx, mouseX, mouseY, delta) -> {
            int iconX = width / 2 - font.width(saveLabel) / 2 - 20;
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.SAVE, iconX, saveY + 3, 16, 16);
            ctx.drawCenteredString(font, saveLabel, width / 2, saveY + 7, 0xFFFFFFFF);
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
        view.active = selectedPreview != null;
        addRenderableWidget(view);

        boolean existingTarget = configScreen.findTargetTable(selectedId) != null;
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.edit"), button -> editSelected())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent(existingTarget
                        ? "customloottables.tooltip.defaults.customize" : "customloottables.preview.copy_warning")))
                .bounds(x, actionY, w, 20).build());
        int gap = 4;
        int buttonW = Math.max(42, (w - gap) / 2);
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

    private void resetList() { scroll = 0; rebuildWidgets(); }

    private List<String> filtered() {
        String lowered = query.trim().toLowerCase(Locale.ROOT);
        return configScreen.catalogTableIds().stream().filter(id -> {
            String tableSource = DefaultLootTableCatalog.source(id);
            String tableCategory = DefaultLootTableCatalog.category(id);
            boolean configured = configScreen.hasEffectiveTable(id);
            boolean sourceMatch = "all".equals(source) || source.equals(tableSource);
            boolean categoryMatch = "all".equals(category) || category.equals(tableCategory)
                    || ("other".equals(category) && !fr.zazac1.customloottables.Java8.list("chest", "block", "entity", "gameplay").contains(tableCategory));
            boolean statusMatch = "all".equals(status) || ("configured".equals(status) && configured)
                    || ("available".equals(status) && !configured);
            return sourceMatch && categoryMatch && statusMatch
                    && (lowered.isEmpty() || id.toLowerCase(Locale.ROOT).contains(lowered));
        }).collect(java.util.stream.Collectors.toList());
    }

    private void select(String id) {
        selectedId = id;
        selectedPreview = null;
        previewLoading = true;
        showResult = false;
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

    void applyPreview(LootTablePreview preview) {
        if (preview == null || selectedId == null || !selectedId.equals(preview.tableId())) return;
        selectedPreview = preview;
        previewLoading = false;
        rebuildWidgets();
    }

    private void editSelected() {
        LootTableDefinition existing = configScreen.findTargetTable(selectedId);
        if (existing != null) {
            minecraft.setScreen(LootTableEditorScreen.editLoadedTable(configScreen, this, existing, false));
            return;
        }
        LootTableDefinition definition = createEditDraft(selectedId, previewType(), selectedPreview);
        minecraft.setScreen(LootTableEditorScreen.editLoadedTable(configScreen, this, definition, true));
    }

    static LootTableDefinition createEditDraft(String tableId, String type, LootTablePreview preview) {
        LootTableDefinition definition = new LootTableDefinition();
        definition.id = tableId;
        definition.type = type;
        definition.mode = "replace";
        definition.rolls = 1;
        definition.entries.clear();
        if (preview != null && preview.available()) {
            for (LootTablePreview.Entry entry : preview.entries()) {
                LootEntryDefinition copy = new LootEntryDefinition();
                copy.item_id = entry.itemId();
                copy.stack_data = entry.stackData();
                copy.custom_item_name = entry.customItemName();
                copy.source_reference = entry.sourceReference();
                copy.weight = Math.max(1, entry.weight());
                copy.min_count = Math.max(1, entry.minCount());
                copy.max_count = Math.max(copy.min_count, entry.maxCount());
                definition.entries.add(copy);
            }
        }
        return definition;
    }

    private void emptySelected() {
        LootTableDefinition definition = new LootTableDefinition();
        definition.id = selectedId;
        definition.type = previewType();
        definition.mode = "empty";
        definition.entries.clear();
        installDefinition(definition);
        showResult = true;
        rebuildWidgets();
    }

    private void restoreOriginal() {
        configScreen.restoreOriginal(selectedId);
        showResult = false;
        rebuildWidgets();
    }

    private void installDefinition(LootTableDefinition definition) {
        LootTableDefinition local = configScreen.findTargetTable(selectedId);
        if (local != null) configScreen.replaceTable(local, definition);
        else configScreen.addTable(definition);
    }

    private String previewType() {
        String type = selectedPreview == null ? DefaultLootTableCatalog.category(selectedId) : selectedPreview.type();
        return fr.zazac1.customloottables.Java8.list("chest", "block", "entity", "fishing", "gift").contains(type) ? type : "generic";
    }

    private List<LootTablePreview.Entry> shownEntries() {
        if (selectedPreview == null) return fr.zazac1.customloottables.Java8.list();
        if (!showResult) return selectedPreview.entries();
        LootTableDefinition custom = configScreen.findEffectiveTable(selectedId);
        if (custom == null || !custom.enabled) return selectedPreview.entries();
        List<LootTablePreview.Entry> result = new ArrayList<>();
        if ("append".equals(custom.mode)) result.addAll(selectedPreview.entries());
        if (!"empty".equals(custom.mode)) {
            for (LootEntryDefinition entry : custom.entries) result.add(new LootTablePreview.Entry(
                    entry.item_id, entry.weight, entry.min_count, entry.max_count, -1, false,
                    entry.stack_data, entry.custom_item_name, entry.source_reference));
        }
        return result;
    }

    @Override
    public void tick() {
        super.tick();
        if (pendingSearchTicks > 0 && --pendingSearchTicks == 0) resetList();
    }

    @Override
    public void renderBackground(GuiGraphics context) {
        super.renderBackground(context);
        drawPanel(context, listX(), TOP, listW(), panelH());
        drawPanel(context, previewX(), TOP, previewW(), panelH());
        context.fill(listX(), 30, listRight(), 50, 0xFF000000);
        context.renderOutline(listX(), 30, listW(), 20, 0xFFAAAAAA);
        if (backgroundMouseX >= searchClearX() && backgroundMouseX < listRight()
                && backgroundMouseY >= 30 && backgroundMouseY < 50) {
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
            boolean configured = configScreen.hasEffectiveTable(id);
            boolean selected = id.equals(selectedId);
            context.fill(listX() + 2, y, scrollbarX() - 2, y + 20,
                    selected ? 0x665577AA : configured ? 0x44337733 : 0x33000000);
            Item icon = representativeItem(id);
            if (icon != Items.AIR) context.renderItem(new ItemStack(icon), listX() + 4, y + 2);
            int textX = listX() + 23;
            int badgeW = configured ? 50 : 0;
            String label = ellipsize(id, Math.max(20, scrollbarX() - textX - badgeW - 6));
            context.drawString(font, label, textX, y + 6,
                    configured ? ScreenStyle.GREEN : ScreenStyle.TEXT);
            if (configured) context.drawString(font,
                    configScreen.isOriginalRestored(id) ? "ORIGINAL" : "EDIT",
                    scrollbarX() - 50, y + 6,
                    configScreen.isOriginalRestored(id) ? ScreenStyle.MUTED : ScreenStyle.GREEN);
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
        context.drawCenteredString(font, statusText, center, TOP + 21,
                configured == null ? ScreenStyle.MUTED : ScreenStyle.GREEN);
        if (previewLoading) {
            context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.loading"),
                    center, TOP + 78, ScreenStyle.MUTED);
            return;
        }
        if (selectedPreview == null || !selectedPreview.available()) {
            context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.unavailable"),
                    center, TOP + 78, ScreenStyle.RED);
            return;
        }
        String details = new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.details", selectedPreview.poolRolls().size(),
                selectedPreview.entries().size()).getString();
        if (selectedPreview.conditional()) details += " · " + new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.conditional").getString();
        context.drawCenteredString(font, ellipsize(details, previewW() - 12), center, TOP + 33, ScreenStyle.MUTED);

        List<LootTablePreview.Entry> entries = shownEntries();
        int columns = Math.max(1, (previewW() - 18) / 24);
        int gridX = center - Math.min(columns, Math.max(1, entries.size())) * 12 + 2;
        int gridY = TOP + 70;
        int maxRows = Math.max(1, (panelBottom() - 54 - gridY) / 24);
        int limit = Math.min(entries.size(), columns * maxRows);
        LootTablePreview.Entry hovered = null;
        for (int index = 0; index < limit; index++) {
            LootTablePreview.Entry entry = entries.get(index);
            int x = gridX + (index % columns) * 24;
            int y = gridY + (index / columns) * 24;
            context.fill(x, y, x + 20, y + 20, entry.conditional() ? 0xAA554400 : 0xAA303030);
            context.renderOutline(x, y, 20, 20, entry.conditional() ? 0xFFFFCC44 : 0xFF666666);
            ResourceLocation itemId = ResourceLocation.tryParse(entry.itemId());
            if (itemId != null && Registry.ITEM.containsKey(itemId)) {
                ItemStack stack = new ItemStack(Registry.ITEM.get(itemId));
                context.renderItem(stack, x + 2, y + 2);
                if (entry.maxCount() > 1) context.renderItemDecorations(font, stack, x + 2, y + 2, Integer.toString(entry.maxCount()));
            }
            if (mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20) hovered = entry;
        }
        if (entries.isEmpty()) context.drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent(showResult ? "customloottables.preview.no_result" : "customloottables.preview.no_items"),
                center, gridY + 8, ScreenStyle.MUTED);
        else if (entries.size() > limit) context.drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.more", entries.size() - limit), center,
                gridY + maxRows * 24 + 2, ScreenStyle.MUTED);
        if (hovered != null) context.renderComponentTooltip(font, tooltip(hovered), mouseX, mouseY);
    }

    private List<ITextComponent> tooltip(LootTablePreview.Entry entry) {
        ResourceLocation id = ResourceLocation.tryParse(entry.itemId());
        String name = id != null && Registry.ITEM.containsKey(id)
                ? new ItemStack(Registry.ITEM.get(id)).getHoverName().getString() : entry.itemId();
        List<ITextComponent> lines = new ArrayList<>();
        lines.add(new net.minecraft.util.text.StringTextComponent(name));
        lines.add(new net.minecraft.util.text.StringTextComponent(entry.itemId()).withStyle(
                style -> style.withColor(net.minecraft.util.text.Color.fromRgb(0xAAAAAA))));
        lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.item_details", entry.minCount(), entry.maxCount(), entry.weight()));
        if (entry.conditional()) lines.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.item_conditional"));
        return lines;
    }

    private Item representativeItem(String id) {
        LootTableDefinition configured = configScreen.findEffectiveTable(id);
        if (configured != null && !configured.entries.isEmpty()) {
            ResourceLocation itemId = ResourceLocation.tryParse(configured.entries.get(0).item_id);
            if (itemId != null && Registry.ITEM.containsKey(itemId)) return Registry.ITEM.get(itemId);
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

    private void drawPanel(GuiGraphics context, int x, int y, int w, int h) {
        context.fill(x, y, x + w, y + h, 0x99141A20);
        context.renderOutline(x, y, w, h, 0xFF40506A);
    }

    private void renderScrollbar(GuiGraphics context, int count) {
        RecipeStyleScrollBar.draw(context, scrollbarX(), rowsY(), scrollbarH(), scroll,
                Math.max(0, count - visibleRows()), draggingScrollbar);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        int old = scroll;
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(verticalAmount)));
        if (scroll != old) rebuildWidgets();
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= searchClearX() && mouseX < listRight()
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
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingScrollbar) { updateScrollbar(mouseY); return true; }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateScrollbar(double mouseY) {
        int next = RecipeStyleScrollBar.valueFromMouse(mouseY, rowsY(), scrollbarH(), maxScroll());
        if (next != scroll) { scroll = next; rebuildWidgets(); }
    }

    @Override public void onClose() { minecraft.setScreen(configScreen); }
}

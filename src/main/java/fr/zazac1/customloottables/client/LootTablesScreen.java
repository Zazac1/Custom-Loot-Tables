package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.BulkLootTableState;
import fr.zazac1.customloottables.ConfigLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Full-width target library, following Custom Recipes' library layout. */
final class LootTablesScreen extends StyledScreen {
    private static final int PAD = 8;
    private static final int SEARCH_Y = 30;
    private static final int SEARCH_H = 18;
    private static final int HEADER_Y = 52;
    private static final int HEADER_H = 16;
    private static final int ROW_H = 22;
    private static final int DETAIL_H = 118;
    private static final int OUTER_BUTTON_W = 200;
    private static final int OUTER_BUTTON_H = 18;
    private static final int OUTER_BUTTON_GAP = 4;
    private static final int SAVE_BUTTON_H = 22;

    private final ConfigScreen configScreen;
    /** Reuses the table view as the read-only Global Library picker for a world. */
    private final boolean libraryPicker;
    private TextFieldWidget search;
    private String query = "";
    private String selectedId;
    private int scroll;
    private boolean draggingScrollbar;
    private String rowsCacheQuery;
    private long rowsCacheRevision = -1L;
    private List<RowData> rowsCache = List.of();

    LootTablesScreen(ConfigScreen configScreen) {
        this(configScreen, false);
    }

    LootTablesScreen(ConfigScreen configScreen, boolean libraryPicker) {
        super(Text.translatable(libraryPicker
                ? "customloottables.home.global_library" : "customloottables.tables.title"));
        this.configScreen = configScreen;
        this.libraryPicker = libraryPicker;
    }

    private int tableLeft() { return PAD; }
    private int tableRight() { return width - PAD; }
    private int iconRight() { return tableLeft() + 42; }
    private int statusRight() { return iconRight() + 52; }
    private int modeRight() { return statusRight() + 66; }
    private int deleteX() { return tableRight() - 22; }
    private int stateX() { return Math.max(modeRight() + 90, deleteX() - 112); }
    private int scrollbarX() { return stateX() - RecipeStyleScrollBar.THUMB_WIDTH; }
    private int searchClearX() { return tableRight() - 20; }
    private int rowsTop() { return HEADER_Y + HEADER_H; }
    private boolean showsGlobalLibraryButton() { return !libraryPicker && !configScreen.isGlobalTarget(); }
    private int outerButtonX() { return width / 2 - OUTER_BUTTON_W / 2; }
    private int footerSaveY() { return height - 4 - SAVE_BUTTON_H; }
    private int footerAddY() { return footerSaveY() - OUTER_BUTTON_GAP - OUTER_BUTTON_H; }
    private int footerLibraryY() { return footerAddY() - OUTER_BUTTON_GAP - OUTER_BUTTON_H; }
    private int footerTopY() {
        if (libraryPicker) return height - 26;
        return showsGlobalLibraryButton() ? footerLibraryY() : footerAddY();
    }
    private int detailY() { return footerTopY() - DETAIL_H - 4; }
    private int rowsBottom() { return selectedRow() == null ? footerTopY() - 4 : detailY() - 4; }
    private int visibleRows() { return Math.max(1, (rowsBottom() - rowsTop()) / ROW_H); }
    private int maxScroll() { return Math.max(0, rows().size() - visibleRows()); }

    @Override
    protected void init() {
        // A resize or return from another screen cancels the previous mouse capture.
        draggingScrollbar = false;
        search = new TextFieldWidget(textRenderer, tableLeft() + 3, SEARCH_Y + 6,
                tableRight() - tableLeft() - 22, SEARCH_H,
                Text.translatable("customloottables.search"));
        search.setDrawsBackground(false);
        search.setPlaceholder(Text.translatable("customloottables.search"));
        search.setText(query);
        search.setChangedListener(value -> {
            query = value;
            rowsCacheQuery = null;
            scroll = 0;
            if (selectedRow() == null) selectedId = null;
        });
        addDrawableChild(search);

        if (libraryPicker) {
            int importable = configScreen.importableGlobalCount();
            String libraryLabel = Text.translatable("customloottables.home.global_library").getString();
            Text found = Text.translatable("customloottables.library.found", rows().size());
            int importButtonX = 52 + textRenderer.getWidth(libraryLabel);
            int importButtonRight = width - PAD - textRenderer.getWidth(found) - 8;
            int importButtonW = Math.max(1, Math.min(200, importButtonRight - 8 - importButtonX));
            ButtonWidget addAll = ButtonWidget.builder(
                            Text.translatable("customloottables.library.add_all"), button ->
                                    client.setScreen(new ImportGlobalLootLibraryScreen(
                                            configScreen, this, importable)))
                    .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.library.import_global")))
                    .dimensions(importButtonX, 4, importButtonW, 20).build();
            addAll.active = importable > 0;
            addDrawableChild(addAll);
            addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.library.back_to_world"),
                            button -> close())
                    .dimensions(width / 2 - 75, height - 22, 150, OUTER_BUTTON_H).build());
        } else {
            ConfigLoader.RecoveryPreview recovery = configScreen.recoveryPreview();
            if (configScreen.isGlobalTarget() && displayedTables().isEmpty() && recovery.available()) {
                int recoverY = rowsTop() + 34;
                addDrawableChild(ButtonWidget.builder(
                                Text.translatable("customloottables.recovery.button",
                                        recovery.missingTables() + recovery.missingBulkStates()),
                                button -> recoverBackup())
                        .tooltip(Tooltip.of(Text.translatable("customloottables.recovery.tooltip",
                                recovery.sourceFile())))
                        .dimensions(width / 2 - 100, recoverY, 200, 20).build());
            }
            addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.add_table"), button ->
                            client.setScreen(new LootTableEditorScreen(configScreen, this, null)))
                    .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.library.add")))
                    .dimensions(outerButtonX(), footerAddY(), OUTER_BUTTON_W, OUTER_BUTTON_H).build());
            String saveLabel = Text.translatable("customloottables.button.save").getString();
            int saveY = footerSaveY();
            addDrawableChild(ButtonWidget.builder(Text.empty(), button -> configScreen.saveFromSubmenu())
                    .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.library.save")))
                    .dimensions(outerButtonX(), saveY, OUTER_BUTTON_W, SAVE_BUTTON_H).build());
            addDrawable((ctx, mouseX, mouseY, delta) -> {
                int iconX = width / 2 - textRenderer.getWidth(saveLabel) / 2 - 20;
                CustomLootTableSprites.draw(ctx, CustomLootTableSprites.SAVE, iconX, saveY + 3, 16, 16);
                ctx.drawCenteredTextWithShadow(textRenderer, saveLabel, width / 2, saveY + 7, 0xFFFFFFFF);
            });
            addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.back"), button -> close())
                    .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.back")))
                    .dimensions(PAD, footerSaveY() + 1, Math.min(86, Math.max(54, width / 6)), 20).build());

            if (showsGlobalLibraryButton()) {
                addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.library.add_from_global"),
                                button -> client.setScreen(new LootTablesScreen(configScreen, true)))
                        .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.library.open_global")))
                        .dimensions(outerButtonX(), footerLibraryY(), OUTER_BUTTON_W, OUTER_BUTTON_H).build());
            }
        }

        if (selectedRow() != null) {
            int actionY = detailY() + 4;
            if (libraryPicker) {
                addDrawableChild(ButtonWidget.builder(
                                Text.translatable("customloottables.library.add_selected"), button -> editSelected())
                        .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.library.add_selected")))
                        .dimensions(tableRight() - 202, actionY, 198, 18).build());
            } else {
                addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.duplicate"),
                                button -> duplicateSelected())
                        .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.library.duplicate")))
                        .dimensions(tableRight() - 204, actionY, 96, 18).build());
                addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.preview.edit"),
                                button -> editSelected())
                        .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.library.edit")))
                        .dimensions(tableRight() - 102, actionY, 96, 18).build());
            }
        }
    }

    private void recoverBackup() {
        ConfigLoader.RecoveryResult result = configScreen.recoverBackup();
        if (!result.recovered()) return;
        rowsCacheQuery = null;
        rowsCacheRevision = -1L;
        selectedId = null;
        scroll = 0;
        clearAndInit();
    }

    private Text stateLabel(RowData row) {
        return Text.translatable(libraryPicker
                ? "customloottables.library.add"
                : configScreen.isGlobalTarget()
                        ? (Boolean.TRUE.equals(row.table().global_auto_add)
                                ? "customloottables.library.state.all_worlds"
                                : "customloottables.library.state.library")
                        : row.table().enabled
                                ? "customloottables.state.on" : "customloottables.state.off").withColor(
                !libraryPicker && configScreen.isGlobalTarget()
                        && !Boolean.TRUE.equals(row.table().global_auto_add) ? 0x77BBFF
                        : row.table().enabled ? 0x55FF55 : 0xFF5555);
    }

    private void activateState(RowData row) {
        if (libraryPicker) {
            configScreen.importFromGlobal(row.table());
            client.setScreen(new LootTablesScreen(configScreen));
            return;
        }
        selectedId = row.table().id;
        if (configScreen.isGlobalTarget()) toggleSelected();
        else {
            configScreen.toggleTableEnabled(row.table());
            rowsCacheRevision = -1L;
        }
    }

    private List<LootTableDefinition> displayedTables() {
        return libraryPicker ? configScreen.config().global_config.loot_tables : configScreen.tables();
    }

    private List<RowData> rows() {
        long revision = configScreen.modelRevision();
        if (query.equals(rowsCacheQuery) && revision == rowsCacheRevision) return rowsCache;
        String lowered = query.strip().toLowerCase(Locale.ROOT);
        List<RowData> result = new ArrayList<>();
        // Like Custom Recipes, a world's library contains only definitions stored
        // in that world. Global templates stay in the Global Library until they are
        // copied manually or synchronized through the explicit All Worlds state.
        for (LootTableDefinition table : displayedTables()) result.add(new RowData(table));
        rowsCache = result.stream().filter(row -> lowered.isEmpty()
                || row.table().id.toLowerCase(Locale.ROOT).contains(lowered)
                || row.table().mode.toLowerCase(Locale.ROOT).contains(lowered)
                || row.table().type.toLowerCase(Locale.ROOT).contains(lowered)).toList();
        rowsCacheQuery = query;
        rowsCacheRevision = revision;
        return rowsCache;
    }

    private RowData selectedRow() {
        if (selectedId == null) return null;
        return rows().stream().filter(row -> row.table().id.equals(selectedId)).findFirst().orElse(null);
    }

    private LootTableDefinition editable(RowData row) {
        return row == null ? null : row.table();
    }

    private void editSelected() {
        LootTableDefinition table = editable(selectedRow());
        if (table == null) return;
        if (libraryPicker) {
            configScreen.importFromGlobal(table);
            client.setScreen(new LootTablesScreen(configScreen));
        } else {
            client.setScreen(new LootTableEditorScreen(configScreen, this, table));
        }
    }

    private void duplicateSelected() {
        if (libraryPicker) return;
        RowData row = selectedRow();
        if (row == null) return;
        configScreen.duplicateTable(row.table());
        rowsCacheQuery = null;
        rowsCacheRevision = -1L;
        selectedId = null;
        clearAndInit();
    }

    private void toggleSelected() {
        LootTableDefinition table = editable(selectedRow());
        if (table == null || libraryPicker) return;
        if (configScreen.isGlobalTarget()) configScreen.toggleGlobalAutoAdd(table);
        else configScreen.toggleTableEnabled(table);
        rowsCacheQuery = null;
        rowsCacheRevision = -1L;
        clearAndInit();
    }

    private void delete(RowData row) {
        if (row == null || libraryPicker) return;
        configScreen.deleteTable(row.table());
        rowsCacheQuery = null;
        rowsCacheRevision = -1L;
        if (row.table().id.equals(selectedId)) selectedId = null;
        scroll = Math.min(scroll, maxScroll());
        clearAndInit();
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        context.fill(tableLeft(), SEARCH_Y, tableRight(), SEARCH_Y + SEARCH_H, 0xFF000000);
        context.drawBorder(tableLeft(), SEARCH_Y, tableRight() - tableLeft(), SEARCH_H, 0xFFAAAAAA);
        if (mouseX >= searchClearX() && mouseX < tableRight() && mouseY >= SEARCH_Y && mouseY < SEARCH_Y + SEARCH_H) {
            context.fill(searchClearX(), SEARCH_Y, tableRight(), SEARCH_Y + SEARCH_H, 0x443355BB);
        }
        context.fill(tableLeft(), HEADER_Y, tableRight(), rowsBottom(), 0x88101010);
        context.drawBorder(tableLeft(), HEADER_Y, tableRight() - tableLeft(), rowsBottom() - HEADER_Y, 0xFF505050);
        context.fill(tableLeft() + 1, HEADER_Y + 1, tableRight() - 1, rowsTop() - 1, 0xDD252B2A);
        context.drawHorizontalLine(tableLeft() + 1, tableRight() - 2, rowsTop() - 1, 0xFF596462);
        if (selectedRow() != null) {
            context.fill(tableLeft(), detailY(), tableRight(), detailY() + DETAIL_H, 0x88101010);
            context.drawBorder(tableLeft(), detailY(), tableRight() - tableLeft(), DETAIL_H, 0xFF505050);
        }
        // Row backgrounds belong to the menu layer. Drawing them before Screen's
        // background pass made Minecraft's blur wash them out while the row widgets
        // stayed sharp on top.
        drawRowFills(context, mouseX, mouseY);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        drawHeaders(context);
        drawRowContents(context);
        drawDetails(context, selectedRow());
        RecipeStyleScrollBar.draw(context, scrollbarX(), rowsTop(), rowsBottom() - rowsTop(),
                scroll, maxScroll(), draggingScrollbar);
        LootTargetBadge.draw(context, client, configScreen,
                libraryPicker ? Text.translatable("customloottables.home.global_library").getString()
                        : configScreen.targetBadgeLabel(),
                libraryPicker || configScreen.isGlobalTarget());
        Text found = Text.translatable("customloottables.library.found", rows().size());
        context.drawTextWithShadow(textRenderer, found,
                Math.max(tableLeft(), tableRight() - textRenderer.getWidth(found)), 18, 0xFFFFFF55);
        CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                searchClearX() + 1, SEARCH_Y, 18, 18);
    }

    private void drawHeaders(DrawContext context) {
        int y = HEADER_Y + 4;
        int headerColor = 0xFFB8C7C1;
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("customloottables.library.column.output"),
                (tableLeft() + iconRight()) / 2, y, headerColor);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("customloottables.library.column.status"),
                (iconRight() + statusRight()) / 2, y, headerColor);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("customloottables.library.column.mode"),
                (statusRight() + modeRight()) / 2, y, headerColor);
        context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.library.column.table"),
                modeRight() + 6, y, headerColor);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable(libraryPicker
                        ? "customloottables.library.column.add" : "customloottables.library.column.state"),
                (stateX() + deleteX()) / 2, y, headerColor);
        context.drawVerticalLine(iconRight(), HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
        context.drawVerticalLine(statusRight(), HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
        context.drawVerticalLine(modeRight(), HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
        context.drawVerticalLine(stateX(), HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
        context.drawVerticalLine(deleteX() - 4, HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
    }

    private void drawRowFills(DrawContext context, int mouseX, int mouseY) {
        List<RowData> data = rows();
        scroll = Math.min(scroll, Math.max(0, data.size() - visibleRows()));
        int end = Math.min(data.size(), scroll + visibleRows());
        for (int index = scroll; index < end; index++) {
            RowData row = data.get(index);
            int y = rowsTop() + (index - scroll) * ROW_H;
            boolean selected = row.table().id.equals(selectedId);
            boolean hovered = mouseX >= tableLeft() && mouseX < scrollbarX()
                    && mouseY >= y && mouseY < y + ROW_H;
            boolean active = libraryPicker || configScreen.isGlobalTarget() || row.table().enabled;
            int color = !active ? (selected ? 0x44662200 : 0x44550000)
                    : (selected ? 0x44005533 : 0x22005500);
            if (hovered) color |= 0x22000000;
            context.fillGradient(tableLeft() + 1, y, tableRight() - 1, y + ROW_H,
                    color, (color & 0x00FFFFFF) | 0x18000000);
            if (selected) context.drawBorder(tableLeft() + 1, y,
                    tableRight() - tableLeft() - 2, ROW_H, 0xFFFFFFFF);
        }
    }

    /** Foreground content is rendered after widgets so icons keep their original brightness. */
    private void drawRowContents(DrawContext context) {
        List<RowData> data = rows();
        if (data.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, Text.translatable("customloottables.tables.empty"),
                    width / 2, rowsTop() + 16, ScreenStyle.MUTED);
            return;
        }
        int end = Math.min(data.size(), scroll + visibleRows());
        for (int index = scroll; index < end; index++) {
            RowData row = data.get(index);
            int y = rowsTop() + (index - scroll) * ROW_H;
            boolean selected = row.table().id.equals(selectedId);
            boolean active = libraryPicker || configScreen.isGlobalTarget() || row.table().enabled;

            drawFirstItem(context, row.table(), tableLeft() + 12, y + 3);
            CustomLootTableSprites.draw(context, active ? CustomLootTableSprites.ACCEPT
                    : CustomLootTableSprites.REJECT, iconRight() + 16, y + 2, 18, 18);
            context.drawCenteredTextWithShadow(textRenderer, row.table().mode.toUpperCase(Locale.ROOT),
                    (statusRight() + modeRight()) / 2, y + 7, ScreenStyle.TEXT);
            context.drawTextWithShadow(textRenderer, trim(row.table().id, scrollbarX() - modeRight() - 12),
                    modeRight() + 6, y + 7, selected ? 0xFFFFEE88 : ScreenStyle.TEXT);
            Text state = stateLabel(row);
            context.drawCenteredTextWithShadow(textRenderer, state,
                    (stateX() + deleteX() - 4) / 2, y + 7, state.getStyle().getColor() == null
                            ? ScreenStyle.TEXT : state.getStyle().getColor().getRgb());
            if (!libraryPicker) CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                    deleteX(), y + 2, 18, 18);
        }
    }

    private void drawDetails(DrawContext context, RowData row) {
        if (row == null) return;
        LootTableDefinition table = row.table();
        context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.library.detail"),
                tableLeft() + 8, detailY() + 7, 0xFFFFCC55);
        String info = Text.translatable("customloottables.library.detail_line", table.type,
                table.mode, table.effectivePools().size(), table.entryCount()).getString();
        int textWidth = Math.max(40, tableRight() - tableLeft() - 224);
        context.drawTextWithShadow(textRenderer, trim(table.id, textWidth),
                tableLeft() + 8, detailY() + 23, ScreenStyle.TEXT);
        context.drawTextWithShadow(textRenderer, trim(info, textWidth),
                tableLeft() + 8, detailY() + 36, ScreenStyle.MUTED);
        BulkLootTableState bulkState = configScreen.findBulkState(table.id);
        if (bulkState == null) {
            context.drawTextWithShadow(textRenderer,
                    Text.translatable("customloottables.builder.drops", table.entryCount()),
                    tableLeft() + 8, detailY() + 52, 0xFF8FC7E8);
        } else {
            List<String> exclusions = new ArrayList<>();
            exclusions.addAll(bulkState.excluded_items);
            exclusions.addAll(bulkState.excluded_enchantments);
            String summary = Text.translatable("customloottables.library.bulk_exclusions",
                    String.join(", ", exclusions)).getString();
            context.drawTextWithShadow(textRenderer, trim(summary, textWidth),
                    tableLeft() + 8, detailY() + 52, ScreenStyle.RED);
        }

        List<LootEntryDefinition> entries = table.allEntries();
        if (entries.isEmpty()) {
            context.drawTextWithShadow(textRenderer,
                    Text.translatable("customloottables.preview.no_result"),
                    tableLeft() + 8, detailY() + 70, ScreenStyle.MUTED);
            return;
        }

        int cardWidth = 150;
        int columns = Math.max(1, (tableRight() - tableLeft() - 16) / cardWidth);
        int capacity = columns * 2;
        int shown = Math.min(entries.size() > capacity ? capacity - 1 : capacity, entries.size());
        for (int i = 0; i < shown; i++) {
            LootEntryDefinition entry = entries.get(i);
            int x = tableLeft() + 8 + (i % columns) * cardWidth;
            int y = detailY() + 66 + (i / columns) * 22;
            drawItem(context, entry, x, y + 1);
            context.drawTextWithShadow(textRenderer, trim(entryName(entry), 96),
                    x + 20, y + 5, ScreenStyle.TEXT);
            String amount = entry.min_count == entry.max_count
                    ? "×" + entry.min_count : entry.min_count + "–" + entry.max_count;
            context.drawTextWithShadow(textRenderer, amount,
                    x + 120, y + 5, 0xFFFFCC77);
        }
        if (shown < entries.size()) {
            int moreX = tableLeft() + 8 + (shown % columns) * cardWidth;
            int moreY = detailY() + 66 + (shown / columns) * 22;
            context.drawTextWithShadow(textRenderer,
                    Text.translatable("customloottables.preview.more", entries.size() - shown),
                    moreX, moreY + 5, 0xFF8FC7E8);
        }
    }

    private void drawFirstItem(DrawContext context, LootTableDefinition table, int x, int y) {
        if (table.allEntries().isEmpty()) context.drawItem(new ItemStack(Items.CHEST), x, y);
        else drawItem(context, table.allEntries().getFirst(), x, y);
    }

    private void drawItem(DrawContext context, LootEntryDefinition entry, int x, int y) {
        if (entry == null) return;
        if (!"item".equals(entry.entry_type) || "minecraft:empty".equals(entry.item_id)) {
            context.drawCenteredTextWithShadow(textRenderer,
                    Text.literal(LootEntryDisplay.symbol(entry.entry_type)), x + 8, y + 5,
                    0xFFCC66FF);
            return;
        }
        Identifier id = Identifier.tryParse(entry.item_id);
        if (id != null && Registries.ITEM.containsId(id)) context.drawItem(new ItemStack(Registries.ITEM.get(id)), x, y);
    }

    private String entryName(LootEntryDefinition entry) {
        if (entry == null) return "";
        if (!"item".equals(entry.entry_type) || "minecraft:empty".equals(entry.item_id)) {
            return LootEntryDisplay.label(entry.entry_type, entry.item_id, entry.source_reference).getString();
        }
        Identifier id = Identifier.tryParse(entry.item_id);
        if (id == null || !Registries.ITEM.containsId(id)) return entry.item_id;
        return new ItemStack(Registries.ITEM.get(id)).getName().getString();
    }

    private String trim(String value, int maxWidth) {
        if (textRenderer.getWidth(value) <= maxWidth) return value;
        String suffix = "…";
        return textRenderer.trimToWidth(value, Math.max(0, maxWidth - textRenderer.getWidth(suffix))) + suffix;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            setDragging(false);
            draggingScrollbar = false;
        }
        if (button == 0 && mouseX >= searchClearX() && mouseX < tableRight()
                && mouseY >= SEARCH_Y && mouseY < SEARCH_Y + SEARCH_H) {
            query = "";
            search.setText("");
            scroll = 0;
            return true;
        }
        if (button == 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, scrollbarX(), rowsTop(),
                rowsBottom() - rowsTop(), maxScroll())) {
            draggingScrollbar = true;
            setFocused(null);
            setDragging(true);
            updateScrollbar(mouseY);
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        List<RowData> data = rows();
        int rowIndex = ((int) mouseY - rowsTop()) / ROW_H;
        if (button == 0 && mouseX >= tableLeft() && mouseX < tableRight()
                && mouseY >= rowsTop() && mouseY < rowsBottom()
                && rowIndex >= 0 && rowIndex < visibleRows() && scroll + rowIndex < data.size()) {
            RowData row = data.get(scroll + rowIndex);
            if (!libraryPicker && mouseX >= deleteX() && mouseX < deleteX() + 18) {
                delete(row);
                return true;
            }
            if (mouseX >= stateX() && mouseX < deleteX() - 4) {
                activateState(row);
                return true;
            }
            if (!libraryPicker && !configScreen.isGlobalTarget()
                    && mouseX >= iconRight() && mouseX < statusRight()) {
                selectedId = row.table().id;
                toggleSelected();
                return true;
            }
            // The scrollbar separates the selectable table columns from the state/delete
            // actions. Do not treat clicks in that separator or the action columns as a
            // request to open the row.
            if (mouseX >= scrollbarX()) return true;
            if (row.table().id.equals(selectedId)) {
                editSelected();
                return true;
            }
            selectedId = row.table().id;
            clearAndInit();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(verticalAmount)));
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button != 0 && (draggingScrollbar)) return false;
        if (button == 0 && draggingScrollbar) {
            updateScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button != 0 && (draggingScrollbar)) return false;
        if (button != 0) return super.mouseReleased(mouseX, mouseY, button);
        boolean captured = draggingScrollbar;
        draggingScrollbar = false;
        boolean released = super.mouseReleased(mouseX, mouseY, button);
        return captured || released;
    }

    private void updateScrollbar(double mouseY) {
        scroll = RecipeStyleScrollBar.valueFromMouse(mouseY, rowsTop(), rowsBottom() - rowsTop(), maxScroll());
    }

    @Override public void close() {
        client.setScreen(libraryPicker ? new LootTablesScreen(configScreen) : configScreen);
    }
    private record RowData(LootTableDefinition table) {}
}

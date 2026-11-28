package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.CustomRecipeItemBridge;
import fr.zazac1.customloottables.LootTableDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
    private EditBox search;
    private String query = "";
    private String selectedId;
    private int scroll;
    private boolean draggingScrollbar;

    LootTablesScreen(ConfigScreen configScreen) {
        this(configScreen, false);
    }

    LootTablesScreen(ConfigScreen configScreen, boolean libraryPicker) {
        super(Component.translatable(libraryPicker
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
        search = new EditBox(font, tableLeft() + 3, SEARCH_Y + 6,
                tableRight() - tableLeft() - 22, SEARCH_H,
                Component.translatable("customloottables.search"));
        search.setBordered(false);
        search.setHint(Component.translatable("customloottables.search"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            scroll = 0;
            if (selectedRow() == null) selectedId = null;
        });
        addRenderableWidget(search);

        if (libraryPicker) {
            int importable = configScreen.importableGlobalCount();
            String libraryLabel = Component.translatable("customloottables.home.global_library").getString();
            Component found = Component.translatable("customloottables.library.found", rows().size());
            int importButtonX = 52 + font.width(libraryLabel);
            int importButtonRight = width - PAD - font.width(found) - 8;
            int importButtonW = Math.max(1, Math.min(200, importButtonRight - 8 - importButtonX));
            Button addAll = Button.builder(
                            Component.translatable("customloottables.library.add_all"), button ->
                                    minecraft.gui.setScreen(new ImportGlobalLootLibraryScreen(
                                            configScreen, this, importable)))
                    .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.library.import_global")))
                    .bounds(importButtonX, 4, importButtonW, 20).build();
            addAll.active = importable > 0;
            addRenderableWidget(addAll);
            addRenderableWidget(Button.builder(Component.translatable("customloottables.library.back_to_world"),
                            button -> onClose())
                    .bounds(width / 2 - 75, height - 22, 150, OUTER_BUTTON_H).build());
        } else {
            addRenderableWidget(Button.builder(Component.translatable("customloottables.button.add_table"), button ->
                            minecraft.gui.setScreen(new LootTableEditorScreen(configScreen, this, null)))
                    .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.library.add")))
                    .bounds(outerButtonX(), footerAddY(), OUTER_BUTTON_W, OUTER_BUTTON_H).build());
            String saveLabel = Component.translatable("customloottables.button.save").getString();
            int saveY = footerSaveY();
            addRenderableWidget(Button.builder(Component.empty(), button -> configScreen.saveFromSubmenu())
                    .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.library.save")))
                    .bounds(outerButtonX(), saveY, OUTER_BUTTON_W, SAVE_BUTTON_H).build());
            addRenderableOnly((ctx, mouseX, mouseY, delta) -> {
                int iconX = width / 2 - font.width(saveLabel) / 2 - 20;
                CustomLootTableSprites.draw(ctx, CustomLootTableSprites.SAVE, iconX, saveY + 3, 16, 16);
                ctx.centeredText(font, saveLabel, width / 2, saveY + 7, 0xFFFFFFFF);
            });
            addRenderableWidget(Button.builder(Component.translatable("customloottables.button.back"), button -> onClose())
                    .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.back")))
                    .bounds(PAD, footerSaveY() + 1, Math.min(86, Math.max(54, width / 6)), 20).build());

            if (showsGlobalLibraryButton()) {
                addRenderableWidget(Button.builder(Component.translatable("customloottables.library.add_from_global"),
                                button -> minecraft.gui.setScreen(new LootTablesScreen(configScreen, true)))
                        .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.library.open_global")))
                        .bounds(outerButtonX(), footerLibraryY(), OUTER_BUTTON_W, OUTER_BUTTON_H).build());
            }
        }

        if (selectedRow() != null) {
            int actionY = detailY() + 4;
            if (libraryPicker) {
                addRenderableWidget(Button.builder(
                                Component.translatable("customloottables.library.add_selected"), button -> editSelected())
                        .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.library.add_selected")))
                        .bounds(tableRight() - 202, actionY, 198, 18).build());
            } else {
                addRenderableWidget(Button.builder(Component.translatable("customloottables.button.duplicate"),
                                button -> duplicateSelected())
                        .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.library.duplicate")))
                        .bounds(tableRight() - 204, actionY, 96, 18).build());
                addRenderableWidget(Button.builder(Component.translatable("customloottables.preview.edit"),
                                button -> editSelected())
                        .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.library.edit")))
                        .bounds(tableRight() - 102, actionY, 96, 18).build());
            }
        }

        addVisibleRowActions();
    }

    /** Uses the same compact State and delete buttons as Custom Recipe's library rows. */
    private void addVisibleRowActions() {
        List<RowData> data = rows();
        int end = Math.min(data.size(), scroll + visibleRows());
        for (int index = scroll; index < end; index++) {
            RowData row = data.get(index);
            int y = rowsTop() + (index - scroll) * ROW_H;
            Component state = Component.translatable(libraryPicker
                    ? "customloottables.library.add"
                    : configScreen.isGlobalTarget()
                            ? (Boolean.TRUE.equals(row.table().global_auto_add)
                                    ? "customloottables.library.state.all_worlds"
                                    : "customloottables.library.state.library")
                            : "customloottables.library.state.world").withColor(
                    !libraryPicker && configScreen.isGlobalTarget()
                            && !Boolean.TRUE.equals(row.table().global_auto_add) ? 0x77BBFF : 0x55FF55);
            addRenderableWidget(Button.builder(state, button -> activateState(row))
                    .bounds(stateX(), y + 2, Math.max(1, deleteX() - stateX() - 4), 18).build());
            if (!libraryPicker) {
                addRenderableWidget(Button.builder(Component.empty(), button -> delete(row))
                        .bounds(deleteX(), y + 2, 18, 18).build());
                int iconY = y;
                addRenderableOnly((ctx, mouseX, mouseY, delta) ->
                        CustomLootTableSprites.draw(ctx, CustomLootTableSprites.REJECT,
                                deleteX(), iconY + 2, 18, 18));
            }
        }
    }

    private void activateState(RowData row) {
        if (libraryPicker) {
            configScreen.importFromGlobal(row.table());
            minecraft.gui.setScreen(new LootTablesScreen(configScreen));
            return;
        }
        selectedId = row.table().id;
        if (configScreen.isGlobalTarget()) toggleSelected();
        else rebuildWidgets();
    }

    private List<LootTableDefinition> displayedTables() {
        return libraryPicker ? configScreen.config().global_config.loot_tables : configScreen.tables();
    }

    private List<RowData> rows() {
        String lowered = query.strip().toLowerCase(Locale.ROOT);
        List<RowData> result = new ArrayList<>();
        // Like Custom Recipes, a world's library contains only definitions stored
        // in that world. Global templates stay in the Global Library until they are
        // copied manually or synchronized through the explicit All Worlds state.
        for (LootTableDefinition table : displayedTables()) result.add(new RowData(table));
        return result.stream().filter(row -> lowered.isEmpty()
                || row.table().id.toLowerCase(Locale.ROOT).contains(lowered)
                || row.table().mode.toLowerCase(Locale.ROOT).contains(lowered)
                || row.table().type.toLowerCase(Locale.ROOT).contains(lowered)).toList();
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
            minecraft.gui.setScreen(new LootTablesScreen(configScreen));
        } else {
            minecraft.gui.setScreen(new LootTableEditorScreen(configScreen, this, table));
        }
    }

    private void duplicateSelected() {
        if (libraryPicker) return;
        RowData row = selectedRow();
        if (row == null) return;
        configScreen.duplicateTable(row.table());
        selectedId = null;
        rebuildWidgets();
    }

    private void toggleSelected() {
        LootTableDefinition table = editable(selectedRow());
        if (table == null || libraryPicker) return;
        if (configScreen.isGlobalTarget()) configScreen.toggleGlobalAutoAdd(table);
        else table.enabled = !table.enabled;
        rebuildWidgets();
    }

    private void delete(RowData row) {
        if (row == null || libraryPicker) return;
        configScreen.deleteTable(row.table());
        if (row.table().id.equals(selectedId)) selectedId = null;
        scroll = Math.min(scroll, maxScroll());
        rebuildWidgets();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        super.extractBackground(context, mouseX, mouseY, delta);
        context.fill(tableLeft(), SEARCH_Y, tableRight(), SEARCH_Y + SEARCH_H, 0xFF000000);
        context.outline(tableLeft(), SEARCH_Y, tableRight() - tableLeft(), SEARCH_H, 0xFFAAAAAA);
        if (mouseX >= searchClearX() && mouseX < tableRight() && mouseY >= SEARCH_Y && mouseY < SEARCH_Y + SEARCH_H) {
            context.fill(searchClearX(), SEARCH_Y, tableRight(), SEARCH_Y + SEARCH_H, 0x443355BB);
        }
        context.fill(tableLeft(), HEADER_Y, tableRight(), rowsBottom(), 0x88101010);
        context.outline(tableLeft(), HEADER_Y, tableRight() - tableLeft(), rowsBottom() - HEADER_Y, 0xFF505050);
        context.fill(tableLeft() + 1, HEADER_Y + 1, tableRight() - 1, rowsTop() - 1, 0xDD252B2A);
        context.horizontalLine(tableLeft() + 1, tableRight() - 2, rowsTop() - 1, 0xFF596462);
        if (selectedRow() != null) {
            context.fill(tableLeft(), detailY(), tableRight(), detailY() + DETAIL_H, 0x88101010);
            context.outline(tableLeft(), detailY(), tableRight() - tableLeft(), DETAIL_H, 0xFF505050);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        drawRowFills(context, mouseX, mouseY);
        super.extractRenderState(context, mouseX, mouseY, delta);
        drawHeaders(context);
        drawRowContents(context);
        drawDetails(context, selectedRow());
        RecipeStyleScrollBar.draw(context, scrollbarX(), rowsTop(), rowsBottom() - rowsTop(),
                scroll, maxScroll(), draggingScrollbar);
        LootTargetBadge.draw(context, minecraft, configScreen,
                libraryPicker ? Component.translatable("customloottables.home.global_library").getString()
                        : configScreen.targetBadgeLabel(),
                libraryPicker || configScreen.isGlobalTarget());
        Component found = Component.translatable("customloottables.library.found", rows().size());
        context.text(font, found,
                Math.max(tableLeft(), tableRight() - font.width(found)), 18, 0xFFFFFF55);
        CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                searchClearX() + 1, SEARCH_Y, 18, 18);
    }

    private void drawHeaders(GuiGraphicsExtractor context) {
        int y = HEADER_Y + 4;
        int headerColor = 0xFFB8C7C1;
        context.centeredText(font, Component.translatable("customloottables.library.column.output"),
                (tableLeft() + iconRight()) / 2, y, headerColor);
        context.centeredText(font, Component.translatable("customloottables.library.column.status"),
                (iconRight() + statusRight()) / 2, y, headerColor);
        context.centeredText(font, Component.translatable("customloottables.library.column.mode"),
                (statusRight() + modeRight()) / 2, y, headerColor);
        context.text(font, Component.translatable("customloottables.library.column.table"),
                modeRight() + 6, y, headerColor);
        context.centeredText(font, Component.translatable(libraryPicker
                        ? "customloottables.library.column.add" : "customloottables.library.column.state"),
                (stateX() + deleteX()) / 2, y, headerColor);
        context.verticalLine(iconRight(), HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
        context.verticalLine(statusRight(), HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
        context.verticalLine(modeRight(), HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
        context.verticalLine(stateX(), HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
        context.verticalLine(deleteX() - 4, HEADER_Y + 1, rowsBottom() - 2, 0xFF39433F);
    }

    private void drawRowFills(GuiGraphicsExtractor context, int mouseX, int mouseY) {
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
            if (selected) context.outline(tableLeft() + 1, y,
                    tableRight() - tableLeft() - 2, ROW_H, 0xFFFFFFFF);
        }
    }

    /** Foreground content is rendered after widgets so icons keep their original brightness. */
    private void drawRowContents(GuiGraphicsExtractor context) {
        List<RowData> data = rows();
        if (data.isEmpty()) {
            context.centeredText(font, Component.translatable("customloottables.tables.empty"),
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
            context.centeredText(font, row.table().mode.toUpperCase(Locale.ROOT),
                    (statusRight() + modeRight()) / 2, y + 7, ScreenStyle.TEXT);
            context.text(font, trim(row.table().id, scrollbarX() - modeRight() - 12),
                    modeRight() + 6, y + 7, selected ? 0xFFFFEE88 : ScreenStyle.TEXT);
        }
    }

    private void drawDetails(GuiGraphicsExtractor context, RowData row) {
        if (row == null) return;
        LootTableDefinition table = row.table();
        context.text(font, Component.translatable("customloottables.library.detail"),
                tableLeft() + 8, detailY() + 7, 0xFFFFCC55);
        String info = Component.translatable("customloottables.library.detail_line", table.type,
                table.mode, table.rolls, table.entries.size()).getString();
        int textWidth = Math.max(40, tableRight() - tableLeft() - 224);
        context.text(font, trim(table.id, textWidth),
                tableLeft() + 8, detailY() + 23, ScreenStyle.TEXT);
        context.text(font, trim(info, textWidth),
                tableLeft() + 8, detailY() + 36, ScreenStyle.MUTED);
        context.text(font,
                Component.translatable("customloottables.builder.drops", table.entries.size()),
                tableLeft() + 8, detailY() + 52, 0xFF8FC7E8);

        if (table.entries.isEmpty()) {
            context.text(font,
                    Component.translatable("customloottables.preview.no_result"),
                    tableLeft() + 8, detailY() + 70, ScreenStyle.MUTED);
            return;
        }

        int cardWidth = 150;
        int columns = Math.max(1, (tableRight() - tableLeft() - 16) / cardWidth);
        int capacity = columns * 2;
        int shown = Math.min(table.entries.size() > capacity ? capacity - 1 : capacity,
                table.entries.size());
        for (int i = 0; i < shown; i++) {
            LootEntryDefinition entry = table.entries.get(i);
            int x = tableLeft() + 8 + (i % columns) * cardWidth;
            int y = detailY() + 66 + (i / columns) * 22;
            drawItem(context, entry, x, y + 1);
            context.text(font, trim(entryName(entry), 96),
                    x + 20, y + 5, ScreenStyle.TEXT);
            String amount = entry.min_count == entry.max_count
                    ? "×" + entry.min_count : entry.min_count + "–" + entry.max_count;
            context.text(font, amount,
                    x + 120, y + 5, 0xFFFFCC77);
        }
        if (shown < table.entries.size()) {
            int moreX = tableLeft() + 8 + (shown % columns) * cardWidth;
            int moreY = detailY() + 66 + (shown / columns) * 22;
            context.text(font,
                    Component.translatable("customloottables.preview.more", table.entries.size() - shown),
                    moreX, moreY + 5, 0xFF8FC7E8);
        }
    }

    private void drawFirstItem(GuiGraphicsExtractor context, LootTableDefinition table, int x, int y) {
        if (table.entries.isEmpty()) context.item(new ItemStack(Items.CHEST), x, y);
        else drawItem(context, table.entries.getFirst(), x, y);
    }

    private void drawItem(GuiGraphicsExtractor context, LootEntryDefinition entry, int x, int y) {
        var connection = minecraft.getConnection();
        ItemStack stack = CustomRecipeItemBridge.stack(entry, connection == null ? null : connection.registryAccess());
        if (!stack.isEmpty()) {
            stack.setCount(Math.max(1, entry.max_count));
            context.item(stack, x, y);
            context.itemDecorations(font, stack, x, y);
        }
    }

    private String entryName(LootEntryDefinition entry) {
        if (!entry.custom_item_name.isBlank()) return entry.custom_item_name;
        var connection = minecraft.getConnection();
        ItemStack stack = CustomRecipeItemBridge.stack(entry, connection == null ? null : connection.registryAccess());
        return stack.isEmpty() ? entry.item_id : stack.getHoverName().getString();
    }

    private String trim(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        String suffix = "…";
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width(suffix))) + suffix;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button == 1 && mouseX >= searchClearX() && mouseX < tableRight()
                && mouseY >= SEARCH_Y && mouseY < SEARCH_Y + SEARCH_H) {
            query = "";
            search.setValue("");
            scroll = 0;
            return true;
        }
        if (button == 1 && RecipeStyleScrollBar.hit(mouseX, mouseY, scrollbarX(), rowsTop(),
                rowsBottom() - rowsTop(), maxScroll())) {
            draggingScrollbar = true;
            updateScrollbar(mouseY);
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        List<RowData> data = rows();
        int rowIndex = ((int) mouseY - rowsTop()) / ROW_H;
        if (button == 1 && mouseX >= tableLeft() && mouseX < scrollbarX()
                && mouseY >= rowsTop() && mouseY < rowsBottom()
                && rowIndex >= 0 && rowIndex < visibleRows() && scroll + rowIndex < data.size()) {
            RowData row = data.get(scroll + rowIndex);
            if (!libraryPicker && !configScreen.isGlobalTarget()
                    && mouseX >= iconRight() && mouseX < statusRight()) {
                selectedId = row.table().id;
                toggleSelected();
                return true;
            }
            if (row.table().id.equals(selectedId)) {
                editSelected();
                return true;
            }
            selectedId = row.table().id;
            rebuildWidgets();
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
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double deltaX, double deltaY) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (draggingScrollbar) {
            updateScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        draggingScrollbar = false;
        return super.mouseReleased(event);
    }

    private void updateScrollbar(double mouseY) {
        scroll = RecipeStyleScrollBar.valueFromMouse(mouseY, rowsTop(), rowsBottom() - rowsTop(), maxScroll());
    }

    @Override public void onClose() {
        minecraft.gui.setScreen(libraryPicker ? new LootTablesScreen(configScreen) : configScreen);
    }
    private record RowData(LootTableDefinition table) {}
}


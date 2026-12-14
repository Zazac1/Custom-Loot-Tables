package fr.zazac1.customloottables.client;

import com.google.gson.Gson;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Visual loot-table builder based on Custom Recipe's two-panel recipe builder. */
final class LootTableEditorScreen extends StyledScreen {
    private static final Gson GSON = new Gson();
    private static final List<String> TYPES = List.of("chest", "block", "entity", "fishing", "gift", "generic");
    private static final int PAD = 12;
    private static final int PANEL_Y = 34;
    private static final int SLOT = 24;
    private static final int ID_TEXT_COLOR = 0xFFE0E0E0;
    private static final int INVALID_ID_COLOR = 0xFFFF5555;
    private final ConfigScreen configScreen;
    private final Screen returnScreen;
    private final LootTableDefinition original;
    private final LootTableDefinition draft;
    private final boolean addOnSave;
    private final boolean editingLoadedTable;
    private final boolean creatingNewTable;
    private final String initialDraft;
    private TextFieldWidget idField;
    private TextFieldWidget rollsField;
    private TextFieldWidget bonusRollsField;
    private TextFieldWidget searchField;
    private TextFieldWidget weightField;
    private TextFieldWidget minField;
    private TextFieldWidget maxField;
    private ButtonWidget modeButton;
    private ButtonWidget typeButton;
    private ButtonWidget resetButton;
    private ButtonWidget previewButton;
    private ButtonWidget poolPreviousButton;
    private ButtonWidget poolNextButton;
    private ButtonWidget poolAddButton;
    private ButtonWidget poolDeleteButton;
    private ButtonWidget poolConditionsButton;
    private ButtonWidget enchantmentsButton;
    private ButtonWidget mapGenerationButton;
    private ButtonWidget entryConditionsButton;
    private String query = "";
    private int selectedEntry = -1;
    private int selectedPool;
    private int entryScroll;
    private int suggestionScroll;
    private int tableIdScroll;
    private String suggestionCacheQuery;
    private List<ClientLootStacks.PaletteItem> suggestionCache = List.of();
    private String tableIdCacheQuery;
    private List<String> tableIdCache = List.of();
    private int tableIdSelection;
    private boolean draggingSuggestionScrollbar;
    private boolean draggingEntryScrollbar;
    private boolean draggingTableIdScrollbar;
    private boolean restoreSearchFocus;
    private boolean focusTableIdOnInit;
    private boolean invalidIdHighlight;
    private boolean numberProviderFieldsValid = true;
    private String error = "";

    LootTableEditorScreen(ConfigScreen configScreen, LootTableDefinition original) {
        this(configScreen, configScreen, original, original == null);
    }

    LootTableEditorScreen(ConfigScreen configScreen, Screen returnScreen, LootTableDefinition original) {
        this(configScreen, returnScreen, original, original == null);
    }

    LootTableEditorScreen(ConfigScreen configScreen, Screen returnScreen,
                          LootTableDefinition definition, boolean addOnSave) {
        this(configScreen, returnScreen, definition, addOnSave, false);
    }

    static LootTableEditorScreen editLoadedTable(ConfigScreen configScreen, Screen returnScreen,
                                                LootTableDefinition definition, boolean addOnSave) {
        return new LootTableEditorScreen(configScreen, returnScreen, definition, addOnSave, true);
    }

    static LootTableEditorScreen editRestoredTable(ConfigScreen configScreen, Screen returnScreen,
                                                   LootTableDefinition restoreMarker,
                                                   LootTableDefinition originalDraft) {
        return new LootTableEditorScreen(configScreen, returnScreen, originalDraft,
                restoreMarker, false, true);
    }

    private LootTableEditorScreen(ConfigScreen configScreen, Screen returnScreen,
                                  LootTableDefinition definition, boolean addOnSave, boolean editingLoadedTable) {
        this(configScreen, returnScreen, definition, addOnSave ? null : definition,
                addOnSave, editingLoadedTable);
    }

    private LootTableEditorScreen(ConfigScreen configScreen, Screen returnScreen,
                                  LootTableDefinition definition, LootTableDefinition replacementTarget,
                                  boolean addOnSave, boolean editingLoadedTable) {
        super(Text.translatable(!editingLoadedTable && (definition == null || addOnSave)
                ? "customloottables.editor.create" : "customloottables.editor.edit"));
        this.configScreen = configScreen;
        this.returnScreen = returnScreen;
        this.original = replacementTarget;
        this.draft = definition == null ? new LootTableDefinition() : definition.copy();
        ensureEditablePools(this.draft);
        this.addOnSave = addOnSave;
        this.editingLoadedTable = editingLoadedTable;
        this.creatingNewTable = definition == null && addOnSave && !editingLoadedTable;
        this.focusTableIdOnInit = creatingNewTable;
        if (editingLoadedTable) this.draft.mode = "replace";
        this.initialDraft = GSON.toJson(this.draft);
        if (!activeEntries().isEmpty()) selectedEntry = 0;
    }

    private static void ensureEditablePools(LootTableDefinition table) {
        if (!table.pools.isEmpty()) return;
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.name = "Pool 1";
        pool.rolls = table.rolls;
        pool.rolls_json = Integer.toString(table.rolls);
        pool.entries.addAll(table.entries);
        table.pools.add(pool);
        table.entries = new java.util.ArrayList<>();
    }

    private LootPoolDefinition activePool() {
        selectedPool = Math.max(0, Math.min(selectedPool, draft.pools.size() - 1));
        return draft.pools.get(selectedPool);
    }

    private List<LootEntryDefinition> activeEntries() { return activePool().entries; }

    private int leftX() { return PAD; }
    private boolean compactLayout() { return width < 520; }
    private int leftW() {
        return compactLayout()
                ? Math.max(128, width * 2 / 5)
                : Math.min(280, Math.max(190, width * 2 / 5));
    }
    private int rightX() { return leftX() + leftW() + 10; }
    private int rightW() { return width - rightX() - PAD; }
    private int bottom() { return height - 22; }
    private int panelH() { return bottom() - PANEL_Y - 4; }
    private int searchY() { return PANEL_Y + 24; }
    private int suggestionsY() { return searchY() + 22; }
    private int visibleSuggestions() { return Math.max(1, (bottom() - suggestionsY() - 4) / 20); }
    private int gridY() { return PANEL_Y + 150; }
    private int entryControlsY() { return bottom() - 94; }
    /** Keeps the selected-entry card three pixels above the parent panel's inner bottom edge. */
    private int entryPanelBottom() { return bottom() - 7; }
    /** Reserves a real gutter for the pool-entry scrollbar instead of drawing it on the panel border. */
    private int gridColumns() { return Math.max(1, (rightW() - 22) / SLOT); }
    /** Stops the item grid before the selected-entry card, including its eight-pixel top frame. */
    private int gridRows() { return Math.max(1, (entryControlsY() - gridY() - 12) / SLOT); }
    private int visibleEntries() { return gridColumns() * gridRows(); }
    /** Entry scrolling is expressed in whole rows so columns never shift between scroll positions. */
    private int maxEntryScroll() {
        return maxEntryScrollRows(activeEntries().size(), gridColumns(), gridRows());
    }
    static int maxEntryScrollRows(int itemCount, int columns, int visibleRows) {
        int safeColumns = Math.max(1, columns);
        int totalRows = (Math.max(0, itemCount) + safeColumns - 1) / safeColumns;
        return Math.max(0, totalRows - Math.max(1, visibleRows));
    }
    static int firstEntryForScrollRow(int scrollRow, int columns) {
        return Math.max(0, scrollRow) * Math.max(1, columns);
    }
    private int searchClearX() { return leftX() + leftW() - 22; }
    private int suggestionScrollbarX() { return leftX() + leftW() - RecipeStyleScrollBar.THUMB_WIDTH; }
    private int suggestionRowRight(int count) {
        return count > visibleSuggestions() ? suggestionScrollbarX() - 1 : leftX() + leftW() - 3;
    }
    private int suggestionScrollbarH() { return bottom() - suggestionsY() - 4; }
    private int entryScrollbarX() {
        return rightX() + rightW() - RecipeStyleScrollBar.THUMB_WIDTH - 3;
    }
    private int entryScrollbarH() { return Math.max(16, gridRows() * SLOT); }
    private int deleteEntryX() { return rightX() + rightW() - 25; }
    private int tableIdListX() { return rightX() + 4; }
    private int tableIdListY() { return PANEL_Y + 39; }
    private int tableIdListW() { return rightW() - 8; }
    private int visibleTableIds() {
        return Math.max(1, Math.min(5, (bottom() - tableIdListY() - 6) / 18));
    }
    private int tableIdListRows(int count) { return Math.max(1, Math.min(visibleTableIds(), count)); }
    private int tableIdListH(int count) { return tableIdListRows(count) * 18; }
    private int tableIdScrollbarX() { return tableIdListX() + tableIdListW() - RecipeStyleScrollBar.THUMB_WIDTH; }

    private boolean intersectsTableIdOverlay(int x, int y, int width, int height, int suggestionCount) {
        int overlayX = tableIdListX();
        int overlayY = tableIdListY();
        int overlayW = tableIdListW();
        int overlayH = tableIdListH(suggestionCount);
        return rectanglesIntersect(x, y, width, height, overlayX, overlayY, overlayW, overlayH);
    }

    static boolean rectanglesIntersect(int firstX, int firstY, int firstWidth, int firstHeight,
                                       int secondX, int secondY, int secondWidth, int secondHeight) {
        return firstX < secondX + secondWidth && firstX + firstWidth > secondX
                && firstY < secondY + secondHeight && firstY + firstHeight > secondY;
    }

    private void updateTableIdOverlayWidgets(boolean open, int suggestionCount) {
        updateTableIdOverlayWidget(modeButton, open, suggestionCount);
        updateTableIdOverlayWidget(typeButton, open, suggestionCount);
        updateTableIdOverlayWidget(rollsField, open, suggestionCount);
        updateTableIdOverlayWidget(bonusRollsField, open, suggestionCount);
        updateTableIdOverlayWidget(poolPreviousButton, open, suggestionCount);
        updateTableIdOverlayWidget(poolNextButton, open, suggestionCount);
        updateTableIdOverlayWidget(poolAddButton, open, suggestionCount);
        updateTableIdOverlayWidget(poolDeleteButton, open, suggestionCount);
        updateTableIdOverlayWidget(poolConditionsButton, open, suggestionCount);
        updateTableIdOverlayWidget(resetButton, open, suggestionCount);
        updateTableIdOverlayWidget(previewButton, open, suggestionCount);
    }

    private void updateTableIdOverlayWidget(ClickableWidget widget, boolean open, int suggestionCount) {
        if (widget == null) return;
        widget.visible = !open || !intersectsTableIdOverlay(
                widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), suggestionCount);
    }

    @Override
    protected void init() {
        // A resize or return from another screen cancels the previous mouse capture.
        draggingSuggestionScrollbar = false;
        draggingEntryScrollbar = false;
        draggingTableIdScrollbar = false;
        // The shared outline starts at leftX + 3: keep four pixels of inner text padding,
        // and stop the field before the clear button instead of drawing beneath it.
        int searchTextX = leftX() + 7;
        searchField = new TextFieldWidget(textRenderer, searchTextX, searchY() + 6,
                searchClearX() - searchTextX, suggestionsY() - (searchY() + 6),
                Text.translatable("customloottables.builder.search"));
        searchField.setDrawsBackground(false);
        searchField.setPlaceholder(Text.translatable("customloottables.builder.search"));
        searchField.setText(query);
        searchField.setChangedListener(value -> {
            query = value;
            suggestionScroll = 0;
            restoreSearchFocus = true;
        });
        addDrawableChild(searchField);
        if (restoreSearchFocus) {
            setFocused(searchField);
            searchField.setFocused(true);
            restoreSearchFocus = false;
        }

        idField = new TextFieldWidget(textRenderer, rightX() + 4, PANEL_Y + 18, rightW() - 8, 20,
                Text.translatable("customloottables.editor.id"));
        idField.setMaxLength(256);
        idField.setText(draft.id);
        idField.setEditable(!editingLoadedTable);
        idField.setEditableColor(invalidIdHighlight ? INVALID_ID_COLOR : ID_TEXT_COLOR);
        idField.setChangedListener(value -> {
            draft.id = value.strip();
            tableIdScroll = 0;
            tableIdSelection = 0;
            if (isValidTableId(draft.id)) clearInvalidId();
            refreshPreviewButton();
        });
        addDrawableChild(idField);
        if (focusTableIdOnInit) {
            setFocused(idField);
            idField.setFocused(true);
            idField.setCursorToEnd(false);
            focusTableIdOnInit = false;
        }

        int half = (rightW() - 12) / 2;
        int modeY = PANEL_Y + 42;
        modeButton = ButtonWidget.builder(Text.translatable("customloottables.editor.mode", modeLabel()), button -> {
            syncFields();
            draft.mode = switch (draft.mode) { case "append" -> "replace"; case "replace" -> "empty"; default -> "append"; };
            clearAndInit();
        }).tooltip(Tooltip.of(Text.translatable("customloottables.editor." + draft.mode + "_help")))
                .dimensions(rightX() + 4, modeY, half, 20).build();
        modeButton.active = !editingLoadedTable;
        addDrawableChild(modeButton);
        typeButton = ButtonWidget.builder(Text.translatable("customloottables.editor.type", typeLabel()), button -> {
            syncFields();
            int index = TYPES.indexOf(draft.type);
            draft.type = TYPES.get((Math.max(0, index) + 1) % TYPES.size());
            clearAndInit();
        }).tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.editor.type")))
                .dimensions(rightX() + 8 + half, modeY, half, 20).build();
        typeButton.active = !editingLoadedTable;
        addDrawableChild(typeButton);

        int rollsLabelW = Math.min(48, Math.max(34, textRenderer.getWidth(
                Text.translatable("customloottables.editor.rolls")) + 5));
        boolean showReset = shouldShowReset(original != null, editingLoadedTable);
        rollsField = numberProviderField(rightX() + 4 + rollsLabelW, PANEL_Y + 66,
                Math.max(28, half - rollsLabelW), currentRollsText(activePool()), true);
        int bonusX = rightX() + 8 + half;
        bonusRollsField = numberProviderField(bonusX + 38, PANEL_Y + 66,
                Math.max(28, rightW() - half - 50), currentBonusRollsText(activePool()), false);

        int poolY = PANEL_Y + 90;
        poolPreviousButton = ButtonWidget.builder(Text.literal("‹"), button -> selectPool(selectedPool - 1))
                .dimensions(rightX() + 4, poolY, 20, 18).build();
        poolPreviousButton.active = selectedPool > 0;
        addDrawableChild(poolPreviousButton);
        poolNextButton = ButtonWidget.builder(Text.literal("›"), button -> selectPool(selectedPool + 1))
                .dimensions(rightX() + 26, poolY, 20, 18).build();
        poolNextButton.active = selectedPool + 1 < draft.pools.size();
        addDrawableChild(poolNextButton);
        poolAddButton = ButtonWidget.builder(Text.literal("+"), button -> addPool())
                .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.pool.add")))
                .dimensions(rightX() + rightW() - 46, poolY, 20, 18).build();
        addDrawableChild(poolAddButton);
        poolDeleteButton = ButtonWidget.builder(Text.literal("−"), button -> deletePool())
                .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.pool.delete")))
                .dimensions(rightX() + rightW() - 24, poolY, 20, 18).build();
        poolDeleteButton.active = draft.pools.size() > 1;
        addDrawableChild(poolDeleteButton);
        poolConditionsButton = ButtonWidget.builder(Text.translatable(
                        "customloottables.conditions.pool_button", selectedPool + 1, draft.pools.size(),
                        LootConditionsEditorScreen.parse(activePool().conditions_json).size()),
                        button -> openPoolConditions())
                .tooltip(Tooltip.of(Text.translatable("customloottables.conditions.pool_help")))
                .dimensions(rightX() + 50, poolY, Math.max(32, rightW() - 100), 18).build();
        addDrawableChild(poolConditionsButton);

        if (showReset) {
            resetButton = ButtonWidget.builder(Text.translatable("customloottables.editor.reset_original"),
                            button -> requestReset())
                    .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.editor.reset_original")))
                    .dimensions(rightX() + 8 + half, PANEL_Y + 112, half, 18).build();
            addDrawableChild(resetButton);
        } else resetButton = null;

        int previewX = rightX() + 4;
        previewButton = ButtonWidget.builder(Text.translatable("customloottables.preview.open"),
                        button -> openPreview())
                .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.editor.preview")))
                .dimensions(previewX, PANEL_Y + 112, showReset ? half : rightW() - 8, 18).build();
        previewButton.active = canPreview(draft.id);
        addDrawableChild(previewButton);
        addDrawable((ctx, mouseX, mouseY, delta) -> {
            if (previewButton.visible) CustomLootTableSprites.draw(ctx, CustomLootTableSprites.EYE,
                    previewX + 3, PANEL_Y + 113, 16, 16);
        });

        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            int y = entryControlsY();
            int halfEntryButton = (rightW() - 12) / 2;
            entryConditionsButton = ButtonWidget.builder(Text.translatable(
                            "customloottables.conditions.entry_button",
                            LootConditionsEditorScreen.parse(entry.conditions_json).size()),
                            button -> openEntryConditions())
                    .tooltip(Tooltip.of(Text.translatable("customloottables.conditions.entry_help")))
                    .dimensions(rightX() + 4, y + 20,
                            !"item".equals(entry.entry_type) ? rightW() - 8 : halfEntryButton, 18).build();
            addDrawableChild(entryConditionsButton);
            if (!"item".equals(entry.entry_type)) {
                weightField = numberField(rightX() + 4, y + 56, rightW() - 8, entry.weight, 5);
                minField = maxField = null;
                enchantmentsButton = null;
                mapGenerationButton = null;
            } else {
                int fieldW = Math.max(30, (rightW() - 50) / 3);
                weightField = numberField(rightX() + 4, y + 56, fieldW, entry.weight, 5);
                minField = numberField(rightX() + 8 + fieldW, y + 56, fieldW, entry.min_count, 2);
                maxField = numberField(rightX() + 12 + fieldW * 2, y + 56, fieldW, entry.max_count, 2);
                bindLiveEntryNumbers(entry);
                if (isMapEntry(entry)) {
                    enchantmentsButton = null;
                    mapGenerationButton = ButtonWidget.builder(Text.translatable(
                                    entry.map_generation != null && entry.map_generation.enabled
                                            ? "customloottables.maps.button_active"
                                            : "customloottables.maps.button"), button -> openMapGeneration())
                            .tooltip(Tooltip.of(Text.translatable("customloottables.maps.button_help")))
                            .dimensions(rightX() + 8 + halfEntryButton, y + 20, halfEntryButton, 18).build();
                    addDrawableChild(mapGenerationButton);
                    int mapButtonX = rightX() + 8 + halfEntryButton;
                    addDrawable((context, mouseX, mouseY, delta) -> {
                        if (mapGenerationButton != null && mapGenerationButton.visible) {
                            context.drawItem(new ItemStack(net.minecraft.item.Items.FILLED_MAP),
                                    mapButtonX + 2, y + 21);
                        }
                    });
                } else {
                    mapGenerationButton = null;
                    enchantmentsButton = ButtonWidget.builder(Text.translatable("customloottables.enchantments.button"),
                                    button -> openEnchantments())
                            .tooltip(Tooltip.of(Text.translatable("customloottables.enchantments.tooltip")))
                            .dimensions(rightX() + 8 + halfEntryButton, y + 20, halfEntryButton, 18).build();
                    enchantmentsButton.active = "item".equals(entry.entry_type);
                    addDrawableChild(enchantmentsButton);
                }
            }
        } else {
            weightField = minField = maxField = null;
            enchantmentsButton = null;
            mapGenerationButton = null;
            entryConditionsButton = null;
        }

        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.cancel"),
                button -> close()).tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.cancel_unsaved")))
                .dimensions(width / 2 - 102, bottom(), 98, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.save"),
                button -> save()).tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.editor.save")))
                .dimensions(width / 2 + 4, bottom(), 98, 18).build());
        addDrawable((ctx, mouseX, mouseY, delta) -> {
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.REJECT,
                    width / 2 - 98, bottom(), 18, 18);
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.ACCEPT,
                    width / 2 + 8, bottom(), 18, 18);
        });
    }

    private TextFieldWidget numberField(int x, int y, int w, int value, int maxLength) {
        TextFieldWidget field = new TextFieldWidget(textRenderer, x, y, w, 20, Text.empty());
        field.setMaxLength(maxLength);
        field.setText(Integer.toString(value));
        field.setTextPredicate(text -> text.isEmpty() || text.chars().allMatch(Character::isDigit));
        addDrawableChild(field);
        return field;
    }

    /** Updates the slot count overlay while the user is typing, not only after leaving the entry. */
    private void bindLiveEntryNumbers(LootEntryDefinition entry) {
        weightField.setChangedListener(value -> entry.weight = parse(value, 1, 10_000));
        minField.setChangedListener(value -> {
            entry.min_count = parse(value, 1, 99);
            int typedMaximum = parse(maxField.getText(), 1, 99);
            entry.max_count = Math.max(entry.min_count, typedMaximum);
            if (typedMaximum < entry.min_count) {
                maxField.setText(Integer.toString(entry.min_count));
            }
        });
        maxField.setChangedListener(value ->
                entry.max_count = Math.max(entry.min_count, parse(value, 1, 99)));
    }

    private TextFieldWidget numberProviderField(int x, int y, int width, String value,
                                                boolean integerOnly) {
        TextFieldWidget field = new TextFieldWidget(textRenderer, x, y, width, 20, Text.empty());
        field.setMaxLength(32);
        field.setText(value);
        field.setTextPredicate(text -> text.isEmpty() || (integerOnly
                ? text.matches("[0-9\\-– ]*") : text.matches("[0-9.\\-– ]*")));
        addDrawableChild(field);
        return field;
    }

    static String currentRollsText(LootPoolDefinition pool) {
        if (pool.rolls_modified && !pool.rolls_provider_modified) return Integer.toString(pool.rolls);
        return LootNumberProviderEditor.display(pool.rolls_json, pool.rolls);
    }

    static String currentBonusRollsText(LootPoolDefinition pool) {
        if (pool.bonus_rolls_modified && !pool.bonus_rolls_provider_modified) {
            return LootNumberProviderEditor.display(Double.toString(pool.bonus_rolls), pool.bonus_rolls);
        }
        return LootNumberProviderEditor.display(pool.bonus_rolls_json, pool.bonus_rolls);
    }

    private List<ClientLootStacks.PaletteItem> suggestions() {
        if (query.equals(suggestionCacheQuery)) return suggestionCache;
        suggestionCacheQuery = query;
        suggestionCache = List.copyOf(ClientLootStacks.palette(query));
        return suggestionCache;
    }

    static List<String> tableIdSuggestions(Collection<String> availableIds, String query) {
        String lowered = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        return availableIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::strip)
                .distinct()
                .filter(id -> lowered.isEmpty() || id.toLowerCase(Locale.ROOT).contains(lowered))
                .sorted(Comparator.comparingInt((String id) -> tableIdMatchRank(id, lowered))
                        .thenComparing(String::compareTo))
                .toList();
    }

    static boolean canPreview(String id) {
        return isValidTableId(id);
    }

    static boolean isValidTableId(String id) {
        if (id == null) return false;
        String value = id.strip();
        int separator = value.indexOf(':');
        if (separator <= 0 || separator != value.lastIndexOf(':') || separator == value.length() - 1) {
            return false;
        }
        String namespace = value.substring(0, separator);
        String path = value.substring(separator + 1);
        return namespace.matches("[a-z0-9_.-]+")
                && path.matches("[a-z0-9/._-]+")
                && Identifier.tryParse(value) != null;
    }

    static boolean shouldShowReset(boolean existingCustomization, boolean editingLoadedTable) {
        return existingCustomization || editingLoadedTable;
    }

    static boolean shouldShowTableIdSuggestions(Collection<String> availableIds, String query, boolean focused) {
        if (!focused || query == null || query.isBlank()) return false;
        String current = query.strip();
        List<String> matches = tableIdSuggestions(availableIds, current);
        return !matches.isEmpty() && matches.stream().noneMatch(current::equals);
    }

    private static int tableIdMatchRank(String id, String query) {
        if (query.isEmpty()) return 2;
        String lowered = id.toLowerCase(Locale.ROOT);
        if (lowered.equals(query)) return 0;
        if (lowered.startsWith(query)) return 1;
        return 2;
    }

    private List<String> currentTableIdSuggestions() {
        String value = idField == null ? draft.id : idField.getText();
        if (value.equals(tableIdCacheQuery)) return tableIdCache;
        tableIdCacheQuery = value;
        tableIdCache = tableIdSuggestions(configScreen.catalogTableIds(), value);
        return tableIdCache;
    }

    private boolean tableIdListOpen() {
        if (!creatingNewTable || idField == null || !idField.isFocused() || idField.getText().isBlank()) return false;
        String current = idField.getText().strip();
        List<String> matches = currentTableIdSuggestions();
        return !matches.isEmpty() && matches.stream().noneMatch(current::equals);
    }

    private int maxTableIdScroll() {
        return Math.max(0, currentTableIdSuggestions().size() - visibleTableIds());
    }

    private void chooseTableId(String id) {
        draft.id = id;
        idField.setText(id);
        idField.setFocused(false);
        setFocused(null);
        tableIdScroll = 0;
        tableIdSelection = 0;
        updateTableIdOverlayWidgets(false, 0);
        refreshPreviewButton();
    }

    private void chooseItem(ClientLootStacks.PaletteItem choice) {
        syncFields();
        String nextId = idAfterFirstItem(creatingNewTable, draft.id, draft.entryCount());
        boolean prefixedNewId = !nextId.equals(draft.id);
        if (prefixedNewId) {
            draft.id = nextId;
            idField.setText(nextId);
        }
        LootEntryDefinition entry = new LootEntryDefinition();
        choice.copyTo(entry);
        activeEntries().add(entry);
        selectedEntry = activeEntries().size() - 1;
        entryScroll = maxEntryScroll();
        query = "";
        restoreSearchFocus = !prefixedNewId;
        focusTableIdOnInit = prefixedNewId;
        clearAndInit();
    }

    static String idAfterFirstItem(boolean creatingNewTable, String currentId, int existingEntryCount) {
        if (creatingNewTable && existingEntryCount == 0 && (currentId == null || currentId.isBlank())) {
            return "customloottables:";
        }
        return currentId == null ? "" : currentId;
    }

    static SearchClearState searchClearState(String currentTableId) {
        return new SearchClearState("", 0, false, currentTableId);
    }

    record SearchClearState(String query, int suggestionScroll, boolean restoreSearchFocus, String tableId) { }

    private void clearItemSearch() {
        SearchClearState cleared = searchClearState(idField.getText());
        query = cleared.query();
        suggestionScroll = cleared.suggestionScroll();
        searchField.setText(cleared.query());
        // setText invokes the regular typing listener, so override its focus request afterwards.
        restoreSearchFocus = cleared.restoreSearchFocus();
        // Deliberately do not change focus, rebuild widgets, or write draft/idField.
    }

    private void syncFields() {
        numberProviderFieldsValid = true;
        String providerError = Text.translatable("customloottables.error.invalid_roll_range").getString();
        if (providerError.equals(error)) error = "";
        if (idField != null) draft.id = idField.getText().strip();
        if (rollsField != null) {
            LootPoolDefinition pool = activePool();
            String input = rollsField.getText().strip();
            if (!sameProviderText(input, currentRollsText(pool))) {
                LootNumberProviderEditor.Parsed parsed = LootNumberProviderEditor.parse(
                        input, true, 0.0D, 64.0D);
                if (parsed.valid()) {
                    pool.rolls = (int) parsed.min();
                    pool.rolls_json = parsed.json();
                    pool.rolls_provider_modified = true;
                    pool.rolls_modified = false;
                } else rejectNumberProviderInput();
            }
        }
        if (bonusRollsField != null) {
            LootPoolDefinition pool = activePool();
            String input = bonusRollsField.getText().strip();
            if (!sameProviderText(input, currentBonusRollsText(pool))) {
                LootNumberProviderEditor.Parsed parsed = LootNumberProviderEditor.parse(
                        input, false, 0.0D, 64.0D);
                if (parsed.valid()) {
                    pool.bonus_rolls = parsed.min();
                    pool.bonus_rolls_json = parsed.json();
                    pool.bonus_rolls_provider_modified = true;
                    pool.bonus_rolls_modified = false;
                } else rejectNumberProviderInput();
            }
        }
        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            if (weightField != null) entry.weight = parse(weightField, 1, 10_000);
            if (minField != null) entry.min_count = parse(minField, 1, 99);
            if (maxField != null) entry.max_count = Math.max(entry.min_count, parse(maxField, 1, 99));
        }
    }

    private static boolean sameProviderText(String first, String second) {
        return first.replace('–', '-').replace(" ", "")
                .equals(second.replace('–', '-').replace(" ", ""));
    }

    private void rejectNumberProviderInput() {
        numberProviderFieldsValid = false;
        error = Text.translatable("customloottables.error.invalid_roll_range").getString();
    }

    private void refreshPreviewButton() {
        if (previewButton != null) previewButton.active = canPreview(draft.id);
    }

    private void clearInvalidId() {
        invalidIdHighlight = false;
        error = "";
        if (idField != null) idField.setEditableColor(ID_TEXT_COLOR);
    }

    private void rejectInvalidId() {
        invalidIdHighlight = true;
        error = Text.translatable("customloottables.error.invalid_table").getString();
        if (idField != null) {
            idField.setEditableColor(INVALID_ID_COLOR);
            setFocused(idField);
            idField.setFocused(true);
            String value = idField.getText();
            if (value.startsWith(":")) idField.setCursor(0, false);
            else idField.setCursorToEnd(false);
        }
        refreshPreviewButton();
    }

    private void openPreview() {
        syncFields();
        if (!canPreview(draft.id)) {
            rejectInvalidId();
            return;
        }
        client.setScreen(new LootPreviewScreen(this, draft.copy()));
    }

    private void requestReset() {
        syncFields();
        client.setScreen(new ResetLootTableScreen(this, original != null, this::resetToOriginal));
    }

    private void resetToOriginal() {
        if (original != null) configScreen.restoreOriginal(original.id);
        client.setScreen(returnScreen);
    }

    private static int parse(TextFieldWidget field, int min, int max) {
        return parse(field.getText(), min, max);
    }

    static int parse(String value, int min, int max) {
        try { return Math.max(min, Math.min(max, Integer.parseInt(value))); }
        catch (RuntimeException ignored) { return min; }
    }

    private void selectPool(int index) {
        syncFields();
        selectedPool = Math.max(0, Math.min(index, draft.pools.size() - 1));
        selectedEntry = activeEntries().isEmpty() ? -1 : 0;
        entryScroll = 0;
        clearAndInit();
    }

    private void addPool() {
        syncFields();
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.name = "Pool " + (draft.pools.size() + 1);
        draft.pools.add(pool);
        selectPool(draft.pools.size() - 1);
    }

    private void deletePool() {
        if (draft.pools.size() <= 1) return;
        draft.pools.remove(selectedPool);
        selectPool(Math.min(selectedPool, draft.pools.size() - 1));
    }

    private void openEnchantments() {
        syncFields();
        if (selectedEntry < 0 || selectedEntry >= activeEntries().size()) return;
        LootEntryDefinition entry = activeEntries().get(selectedEntry);
        if (!EnchantmentEditorScreen.isNormallyEnchantable(ClientLootStacks.fromEntry(entry))) {
            client.setScreen(new EnchantmentWarningScreen(this, entry));
        } else {
            client.setScreen(new EnchantmentEditorScreen(this, entry));
        }
    }

    private static boolean isMapEntry(LootEntryDefinition entry) {
        return "item".equals(entry.entry_type) && ("minecraft:map".equals(entry.item_id)
                || entry.map_generation != null && entry.map_generation.enabled);
    }

    private void openMapGeneration() {
        syncFields();
        if (selectedEntry < 0 || selectedEntry >= activeEntries().size()) return;
        client.setScreen(new MapGenerationEditorScreen(this, activeEntries().get(selectedEntry)));
    }

    private void openPoolConditions() {
        syncFields();
        client.setScreen(LootConditionsEditorScreen.forPool(this, activePool()));
    }

    private void openEntryConditions() {
        syncFields();
        if (selectedEntry < 0 || selectedEntry >= activeEntries().size()) return;
        client.setScreen(LootConditionsEditorScreen.forEntry(this, activePool(),
                activeEntries().get(selectedEntry)));
    }

    private String modeLabel() {
        return Text.translatable(switch (draft.mode) {
            case "replace" -> "customloottables.mode.replace";
            case "empty" -> "customloottables.mode.empty";
            default -> "customloottables.mode.append";
        }).getString();
    }

    private String typeLabel() { return Text.translatable("customloottables.type." + draft.type).getString(); }

    private void save() {
        syncFields();
        if (!numberProviderFieldsValid) return;
        if (!isValidTableId(draft.id)) {
            rejectInvalidId();
            return;
        }
        boolean duplicate = configScreen.tables().stream()
                .anyMatch(table -> table != original && table.id.equals(draft.id));
        if (duplicate) {
            error = Text.translatable("customloottables.error.duplicate_table").getString();
            return;
        }
        if (draft.enabled && draft.entryCount() == 0 && !"empty".equals(draft.mode)) {
            error = Text.translatable("customloottables.error.no_items").getString();
            return;
        }
        if (original == null || addOnSave) configScreen.addTable(draft);
        else configScreen.replaceTable(original, draft);
        if (returnScreen instanceof LoadedLootTablesScreen loadedTables) {
            loadedTables.showConfiguredResult();
        }
        client.setScreen(returnScreen);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        panel(context, leftX(), PANEL_Y, leftW(), panelH());
        panel(context, rightX(), PANEL_Y, rightW(), panelH());
        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            context.fill(rightX() + 3, entryControlsY() - 8, rightX() + rightW() - 3,
                    entryPanelBottom(), 0x55202A35);
            context.drawBorder(rightX() + 3, entryControlsY() - 8, rightW() - 6,
                    entryPanelBottom() - entryControlsY() + 8, 0xFF40506A);
        }
        context.fill(leftX() + 3, searchY(), leftX() + leftW() - 3, searchY() + 20, 0xFF000000);
        context.drawBorder(leftX() + 3, searchY(), leftW() - 6, 20, 0xFFAAAAAA);
        if (mouseX >= searchClearX() && mouseX < leftX() + leftW() - 3
                && mouseY >= searchY() && mouseY < searchY() + 20) {
            context.fill(searchClearX(), searchY(), leftX() + leftW() - 3, searchY() + 20, 0x443355BB);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean tableIdOverlayOpen = tableIdListOpen();
        int tableIdSuggestionCount = tableIdOverlayOpen ? currentTableIdSuggestions().size() : 0;
        updateTableIdOverlayWidgets(tableIdOverlayOpen, tableIdSuggestionCount);
        super.render(context, mouseX, mouseY, delta);
        LootTargetBadge.draw(context, client, configScreen, configScreen.targetCompactBadgeLabel());
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, ScreenStyle.TEXT);

        context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.builder.item_palette"),
                leftX() + 4, PANEL_Y + 8, 0xFFEECC77);
        CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                searchClearX() + 1, searchY() + 1, 18, 18);
        List<ClientLootStacks.PaletteItem> suggestions = suggestions();
        int first = Math.min(suggestionScroll, Math.max(0, suggestions.size() - visibleSuggestions()));
        int end = Math.min(suggestions.size(), first + visibleSuggestions());
        int rowRight = suggestionRowRight(suggestions.size());
        int labelX = leftX() + 25;
        int labelWidth = Math.max(0, rowRight - labelX - 5);
        for (int i = first; i < end; i++) {
            ClientLootStacks.PaletteItem choice = suggestions.get(i);
            int y = suggestionsY() + (i - first) * 20;
            boolean hovered = mouseX >= leftX() + 3 && mouseX < rowRight
                    && mouseY >= y && mouseY < y + 19;
            context.fill(leftX() + 3, y, rowRight, y + 19, hovered ? 0x66335588 : 0x44000000);
            if (choice.isEmptyEntry()) context.drawCenteredTextWithShadow(textRenderer, "E",
                    leftX() + 13, y + 5, 0xFFCC66FF);
            else context.drawItem(choice.stack(), leftX() + 5, y + 1);
            context.drawTextWithShadow(textRenderer, ellipsize(choice.paletteLabel(), labelWidth),
                    labelX, y + 5, ScreenStyle.TEXT);
        }
        drawSuggestionScrollbar(context, suggestions.size());

        context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.editor.id"),
                rightX() + 4, PANEL_Y + 6, ScreenStyle.MUTED);
        if (invalidIdHighlight) context.drawBorder(idField.getX() - 1, idField.getY() - 1,
                idField.getWidth() + 2, idField.getHeight() + 2, INVALID_ID_COLOR);
        if (!tableIdOverlayOpen || !intersectsTableIdOverlay(
                rightX() + 8, PANEL_Y + 72, 58, 10, tableIdSuggestionCount)) {
            context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.editor.rolls"),
                    rightX() + 8, PANEL_Y + 72, ScreenStyle.MUTED);
            context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.editor.bonus_rolls"),
                    rightX() + 8 + (rightW() - 12) / 2, PANEL_Y + 72, ScreenStyle.MUTED);
        }
        if (!tableIdOverlayOpen || !intersectsTableIdOverlay(
                rightX() + 4, gridY() - 12, rightW() - 8, 10, tableIdSuggestionCount)) {
            context.drawTextWithShadow(textRenderer,
                    Text.translatable("customloottables.builder.drops", activeEntries().size()), rightX() + 4,
                    gridY() - 12, 0xFF8FC7E8);
        }

        int firstEntry = firstEntryForScrollRow(Math.min(entryScroll, maxEntryScroll()), gridColumns());
        int limit = Math.min(activeEntries().size(), firstEntry + visibleEntries());
        for (int index = firstEntry; index < limit; index++) {
            int visibleIndex = index - firstEntry;
            int x = rightX() + 8 + (visibleIndex % gridColumns()) * SLOT;
            int y = gridY() + (visibleIndex / gridColumns()) * SLOT;
            if (tableIdOverlayOpen && intersectsTableIdOverlay(
                    x, y, 20, 20, tableIdSuggestionCount)) continue;
            LootEntryDefinition entry = activeEntries().get(index);
            context.fill(x, y, x + 20, y + 20, index == selectedEntry ? 0xAA335588 : 0xAA303030);
            context.drawBorder(x, y, 20, 20, index == selectedEntry ? 0xFFFFFFFF : 0xFF666666);
            ItemStack stack = ClientLootStacks.fromEntry(entry);
            if (!stack.isEmpty()) context.drawItem(stack, x + 2, y + 2);
            else context.drawCenteredTextWithShadow(textRenderer,
                    LootEntryDisplay.symbol(entry.entry_type), x + 10, y + 6, 0xFFCC66FF);
            if (!stack.isEmpty() && entry.max_count > 1) {
                context.drawItemInSlot(textRenderer, stack, x + 2, y + 2, Integer.toString(entry.max_count));
            }
            if (mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20) {
                List<Text> tooltip = new java.util.ArrayList<>();
                if ("empty".equals(entry.entry_type)) {
                    tooltip.add(Text.translatable("customloottables.entry.empty"));
                    tooltip.add(Text.translatable("customloottables.entry.empty_weight", entry.weight));
                    tooltip.add(Text.translatable("customloottables.entry.empty_help"));
                } else {
                    tooltip.add(stack.isEmpty()
                            ? LootEntryDisplay.label(entry.entry_type, entry.item_id, entry.source_reference)
                            : stack.getName());
                    String technicalId = entry.item_id == null || entry.item_id.isBlank()
                            ? entry.source_reference : entry.item_id;
                    if (technicalId != null && !technicalId.isBlank()) tooltip.add(Text.literal(technicalId)
                            .styled(style -> style.withColor(0xAAAAAA)));
                    if ("item".equals(entry.entry_type)) tooltip.add(Text.translatable(
                            "customloottables.preview.item_details",
                            entry.min_count, entry.max_count, entry.weight));
                    else tooltip.add(Text.translatable("customloottables.entry.empty_weight", entry.weight));
                }
                entry.enchantments.forEach(enchantment -> {
                    StringBuilder text = new StringBuilder(enchantment.enchantment_id)
                            .append(" · ").append(enchantment.chance).append('%');
                    for (int level = 0; level < enchantment.level_weights.size(); level++) {
                        int weight = enchantment.level_weights.get(level);
                        if (weight > 0) text.append(" · L").append(level + 1).append('×').append(weight);
                    }
                    tooltip.add(Text.literal(text.toString()));
                });
                if (!entry.detected_enchantment_functions.isEmpty()) {
                    if (Screen.hasShiftDown()) {
                        tooltip.add(Text.translatable("customloottables.enchantments.detected_vanilla"));
                        entry.detected_enchantment_functions.forEach(rule -> tooltip.add(Text.literal(rule)));
                    } else {
                        tooltip.add(Text.translatable("customloottables.enchantments.hold_shift_details")
                                .styled(style -> style.withColor(0xFFCC55)));
                    }
                }
                if (entry.disable_vanilla_enchantments) {
                    tooltip.add(Text.translatable("customloottables.enchantments.vanilla_disabled_tooltip"));
                }
                fr.zazac1.customloottables.MapGenerationDefinition map = entry.map_generation == null
                        ? fr.zazac1.customloottables.MapGenerationDefinition.fromFunctions(entry.functions_json)
                        : entry.map_generation;
                if (map.enabled) tooltip.add(Text.translatable("customloottables.maps.tooltip_summary",
                        map.destination, map.decoration, map.zoom, map.search_radius));
                List<String> conditions = LootConditionDescriptions.describe(
                        activePool().conditions_json, entry.conditions_json);
                if (!conditions.isEmpty()) {
                    tooltip.add(Text.translatable("customloottables.conditions.title"));
                    conditions.forEach(condition -> tooltip.add(Text.literal(condition)
                            .styled(style -> style.withColor(condition.startsWith("JSON:")
                                    ? 0x888888 : 0xFFCC55))));
                }
                drawProgressiveItemTooltip(context, tooltip, mouseX, mouseY);
            }
        }
        if (activeEntries().isEmpty() && (!tableIdOverlayOpen || !intersectsTableIdOverlay(
                rightX() + 8, gridY() + 12, rightW() - 16, 10, tableIdSuggestionCount))) {
            context.drawCenteredTextWithShadow(textRenderer,
                    ellipsize(Text.translatable("customloottables.builder.empty_hint").getString(), rightW() - 16),
                    rightX() + rightW() / 2, gridY() + 12, ScreenStyle.MUTED);
        }

        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            int y = entryControlsY();
            String entryName = LootEntryDisplay.label(
                    entry.entry_type, entry.item_id, entry.source_reference).getString();
            context.drawTextWithShadow(textRenderer, ellipsize(entryName, rightW() - 40),
                    rightX() + 8, y + 5, ScreenStyle.TEXT);
            CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                    deleteEntryX(), y, 18, 18);
            context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.entry.weight"),
                    rightX() + 4, y + 45, ScreenStyle.MUTED);
            if ("item".equals(entry.entry_type)) {
                int fieldW = Math.max(30, (rightW() - 50) / 3);
                context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.entry.min"), rightX() + 8 + fieldW, y + 45, ScreenStyle.MUTED);
                context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.entry.max"), rightX() + 12 + fieldW * 2, y + 45, ScreenStyle.MUTED);
            }
        }
        if ("empty".equals(draft.mode)) context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.builder.empty_mode"), rightX() + rightW() / 2,
                gridY() + gridRows() * SLOT - 10, ScreenStyle.RED);
        if (!error.isBlank()) context.drawCenteredTextWithShadow(textRenderer, error, width / 2, height - 43, ScreenStyle.RED);
        RecipeStyleScrollBar.draw(context, entryScrollbarX(), gridY(), entryScrollbarH(),
                entryScroll, maxEntryScroll(), draggingEntryScrollbar);
        drawTableIdSuggestions(context, mouseX, mouseY);
        drawTechnicalTooltip(context, mouseX, mouseY);
    }

    private void drawTechnicalTooltip(DrawContext context, int mouseX, int mouseY) {
        int half = (rightW() - 12) / 2;
        if (inside(mouseX, mouseY, rightX() + 4, PANEL_Y + 66, 48, 20)) {
            drawWrappedTooltip(context, List.of(Text.translatable("customloottables.tooltip.editor.rolls")),
                    mouseX, mouseY);
        } else if (inside(mouseX, mouseY, rightX() + 8 + half, PANEL_Y + 66, 40, 20)) {
            drawWrappedTooltip(context, List.of(Text.translatable("customloottables.tooltip.editor.bonus_rolls")),
                    mouseX, mouseY);
        } else if (inside(mouseX, mouseY, rightX() + 48, PANEL_Y + 90,
                Math.max(1, rightW() - 96), 18)) {
            drawWrappedTooltip(context, List.of(Text.translatable("customloottables.tooltip.editor.pool")),
                    mouseX, mouseY);
        } else if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            int y = entryControlsY() + 42;
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            int fieldW = !"item".equals(entry.entry_type)
                    ? rightW() - 8 : Math.max(30, (rightW() - 50) / 3);
            if (inside(mouseX, mouseY, rightX() + 4, y, fieldW, 18)) {
                drawWrappedTooltip(context, List.of(Text.translatable("customloottables.tooltip.entry.weight")),
                        mouseX, mouseY);
            } else if ("item".equals(entry.entry_type)
                    && inside(mouseX, mouseY, rightX() + 8 + fieldW, y, fieldW, 18)) {
                drawWrappedTooltip(context, List.of(Text.translatable("customloottables.tooltip.entry.minimum")),
                        mouseX, mouseY);
            } else if ("item".equals(entry.entry_type)
                    && inside(mouseX, mouseY, rightX() + 12 + fieldW * 2, y, fieldW, 18)) {
                drawWrappedTooltip(context, List.of(Text.translatable("customloottables.tooltip.entry.maximum")),
                        mouseX, mouseY);
            }
        }
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private void drawSuggestionScrollbar(DrawContext context, int count) {
        RecipeStyleScrollBar.draw(context, suggestionScrollbarX(), suggestionsY(), suggestionScrollbarH(),
                suggestionScroll, Math.max(0, count - visibleSuggestions()), draggingSuggestionScrollbar);
    }

    private void drawTableIdSuggestions(DrawContext context, int mouseX, int mouseY) {
        if (!tableIdListOpen()) return;
        List<String> ids = currentTableIdSuggestions();
        if (ids.isEmpty()) return;
        tableIdScroll = Math.min(tableIdScroll, Math.max(0, ids.size() - visibleTableIds()));
        tableIdSelection = Math.min(tableIdSelection, ids.size() - 1);
        int x = tableIdListX();
        int y = tableIdListY();
        int width = tableIdListW();
        int height = tableIdListH(ids.size());
        context.getMatrices().push();
        context.getMatrices().translate(0.0F, 0.0F, 500.0F);
        context.fill(x, y, x + width, y + height, 0xFF000000);
        context.drawBorder(x, y, width, height, 0xFF9AA4AA);
        context.enableScissor(x + 1, y + 1, x + width - 1, y + height - 1);
        int rowRight = ids.size() > visibleTableIds() ? tableIdScrollbarX() - 1 : x + width - 1;
        int end = Math.min(ids.size(), tableIdScroll + visibleTableIds());
        for (int index = tableIdScroll; index < end; index++) {
            int rowY = y + (index - tableIdScroll) * 18;
            boolean hovered = mouseX >= x + 1 && mouseX < rowRight
                    && mouseY >= rowY && mouseY < rowY + 18;
            int color = index == tableIdSelection ? 0xFF334F78 : hovered ? 0xFF263A55 : 0xFF000000;
            context.fill(x + 1, rowY + 1, rowRight, rowY + 17, color);
            context.drawTextWithShadow(textRenderer, ellipsize(ids.get(index), rowRight - x - 8),
                    x + 4, rowY + 5, ScreenStyle.TEXT);
        }
        int maxScroll = Math.max(0, ids.size() - visibleTableIds());
        if (maxScroll > 0) RecipeStyleScrollBar.draw(context, tableIdScrollbarX(), y, height,
                tableIdScroll, maxScroll, draggingTableIdScrollbar);
        context.disableScissor();
        context.getMatrices().pop();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (tableIdListOpen()) {
            List<String> ids = currentTableIdSuggestions();
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP) {
                int delta = keyCode == GLFW.GLFW_KEY_DOWN ? 1 : -1;
                tableIdSelection = Math.max(0, Math.min(ids.size() - 1, tableIdSelection + delta));
                if (tableIdSelection < tableIdScroll) tableIdScroll = tableIdSelection;
                if (tableIdSelection >= tableIdScroll + visibleTableIds()) {
                    tableIdScroll = tableIdSelection - visibleTableIds() + 1;
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER
                    || keyCode == GLFW.GLFW_KEY_TAB) {
                chooseTableId(ids.get(tableIdSelection));
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                idField.setFocused(false);
                setFocused(null);
                updateTableIdOverlayWidgets(false, 0);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            setDragging(false);
            draggingSuggestionScrollbar = false;
            draggingEntryScrollbar = false;
            draggingTableIdScrollbar = false;
        }
        if (tableIdListOpen()) {
            List<String> ids = currentTableIdSuggestions();
            int max = Math.max(0, ids.size() - visibleTableIds());
            int listHeight = tableIdListH(ids.size());
            boolean insideList = mouseX >= tableIdListX() && mouseX < tableIdListX() + tableIdListW()
                    && mouseY >= tableIdListY() && mouseY < tableIdListY() + listHeight;
            if (button == 0 && max > 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, tableIdScrollbarX(),
                    tableIdListY(), listHeight, max)) {
                draggingTableIdScrollbar = true;
                setDragging(true);
                tableIdScroll = RecipeStyleScrollBar.valueFromMouse(
                        mouseY, tableIdListY(), listHeight, max);
                return true;
            }
            int rowRight = ids.size() > visibleTableIds()
                    ? tableIdScrollbarX() - 1 : tableIdListX() + tableIdListW() - 1;
            int row = ((int) mouseY - tableIdListY()) / 18;
            if (button == 0 && mouseX >= tableIdListX() && mouseX < rowRight
                    && mouseY >= tableIdListY() && mouseY < tableIdListY() + listHeight
                    && row >= 0 && row < tableIdListRows(ids.size()) && tableIdScroll + row < ids.size()) {
                chooseTableId(ids.get(tableIdScroll + row));
                return true;
            }
            if (!insideList && !idField.isMouseOver(mouseX, mouseY)) {
                idField.setFocused(false);
                setFocused(null);
                updateTableIdOverlayWidgets(false, 0);
            }
        }
        if (button == 0 && mouseX >= searchClearX() && mouseX < leftX() + leftW() - 3
                && mouseY >= searchY() && mouseY < searchY() + 20) {
            clearItemSearch();
            return true;
        }
        int suggestionMax = Math.max(0, suggestions().size() - visibleSuggestions());
        if (button == 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, suggestionScrollbarX(),
                suggestionsY(), suggestionScrollbarH(), suggestionMax)) {
            draggingSuggestionScrollbar = true;
            setFocused(null);
            setDragging(true);
            suggestionScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, suggestionsY(),
                    suggestionScrollbarH(), suggestionMax);
            return true;
        }
        if (button == 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, entryScrollbarX(),
                gridY(), entryScrollbarH(), maxEntryScroll())) {
            draggingEntryScrollbar = true;
            setFocused(null);
            setDragging(true);
            entryScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, gridY(), entryScrollbarH(), maxEntryScroll());
            return true;
        }
        if (button == 0 && selectedEntry >= 0 && selectedEntry < activeEntries().size()
                && mouseX >= deleteEntryX() && mouseX < deleteEntryX() + 18
                && mouseY >= entryControlsY() && mouseY < entryControlsY() + 18) {
            activeEntries().remove(selectedEntry);
            selectedEntry = Math.min(selectedEntry, activeEntries().size() - 1);
            entryScroll = Math.min(entryScroll, maxEntryScroll());
            clearAndInit();
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;
        List<ClientLootStacks.PaletteItem> suggestions = suggestions();
        int first = Math.min(suggestionScroll, Math.max(0, suggestions.size() - visibleSuggestions()));
        int row = ((int) mouseY - suggestionsY()) / 20;
        if (mouseX >= leftX() + 3 && mouseX < suggestionRowRight(suggestions.size()) && mouseY >= suggestionsY()
                && row >= 0 && row < visibleSuggestions() && first + row < suggestions.size()) {
            chooseItem(suggestions.get(first + row));
            return true;
        }
        int col = ((int) mouseX - rightX() - 8) / SLOT;
        int gridRow = ((int) mouseY - gridY()) / SLOT;
        if (mouseX >= rightX() + 8 && mouseX < rightX() + rightW() - 4 && mouseY >= gridY()
                && col >= 0 && col < gridColumns() && gridRow >= 0 && gridRow < gridRows()) {
            int index = firstEntryForScrollRow(entryScroll, gridColumns())
                    + gridRow * gridColumns() + col;
            if (index < activeEntries().size()) {
                syncFields();
                selectedEntry = index;
                clearAndInit();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button != 0 && (draggingSuggestionScrollbar || draggingEntryScrollbar || draggingTableIdScrollbar)) return false;
        if (button == 0 && draggingTableIdScrollbar) {
            List<String> ids = currentTableIdSuggestions();
            tableIdScroll = RecipeStyleScrollBar.valueFromMouse(
                    mouseY, tableIdListY(), tableIdListH(ids.size()), maxTableIdScroll());
            return true;
        }
        if (button == 0 && draggingSuggestionScrollbar) {
            int max = Math.max(0, suggestions().size() - visibleSuggestions());
            suggestionScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, suggestionsY(), suggestionScrollbarH(), max);
            return true;
        }
        if (button == 0 && draggingEntryScrollbar) {
            entryScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, gridY(), entryScrollbarH(), maxEntryScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button != 0 && (draggingSuggestionScrollbar || draggingEntryScrollbar || draggingTableIdScrollbar)) return false;
        if (button != 0) return super.mouseReleased(mouseX, mouseY, button);
        boolean captured = draggingSuggestionScrollbar || draggingEntryScrollbar || draggingTableIdScrollbar;
        draggingSuggestionScrollbar = false;
        draggingEntryScrollbar = false;
        draggingTableIdScrollbar = false;
        boolean released = super.mouseReleased(mouseX, mouseY, button);
        return captured || released;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int direction = -(int) Math.signum(verticalAmount);
        if (tableIdListOpen() && mouseX >= tableIdListX()
                && mouseX < tableIdListX() + tableIdListW()
                && mouseY >= tableIdListY() && mouseY < tableIdListY()
                        + tableIdListH(currentTableIdSuggestions().size())) {
            int max = maxTableIdScroll();
            tableIdScroll = Math.max(0, Math.min(max, tableIdScroll + direction));
            tableIdSelection = Math.max(tableIdScroll,
                    Math.min(tableIdSelection, tableIdScroll + visibleTableIds() - 1));
            return true;
        }
        if (mouseX < rightX()) {
            int max = Math.max(0, suggestions().size() - visibleSuggestions());
            suggestionScroll = Math.max(0, Math.min(max, suggestionScroll + direction));
            return true;
        }
        entryScroll = Math.max(0, Math.min(maxEntryScroll(), entryScroll + direction));
        return true;
    }

    private String ellipsize(String value, int maxWidth) {
        if (textRenderer.getWidth(value) <= maxWidth) return value;
        String suffix = "…";
        return textRenderer.trimToWidth(value, Math.max(0, maxWidth - textRenderer.getWidth(suffix))) + suffix;
    }

    private void panel(DrawContext context, int x, int y, int w, int h) {
        context.fill(x, y, x + w, y + h, 0x99141A20);
        context.drawBorder(x, y, w, h, 0xFF40506A);
    }

    @Override
    public void close() {
        syncFields();
        if (!GSON.toJson(draft).equals(initialDraft)) {
            client.setScreen(new SaveChangesScreen(this, this::save, () -> client.setScreen(returnScreen)));
        } else client.setScreen(returnScreen);
    }
}

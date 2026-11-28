package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.google.gson.Gson;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import fr.zazac1.customloottables.client.compat.Tooltip;
import fr.zazac1.customloottables.client.compat.Button;
import net.minecraft.client.gui.widget.Widget;
import fr.zazac1.customloottables.client.compat.EditBox;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.widget.Widget;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.lwjgl.glfw.GLFW;

/** Visual loot-table builder based on Custom Recipe's two-panel recipe builder. */
final class LootTableEditorScreen extends StyledScreen {
    private static final Gson GSON = new Gson();
    private static final List<String> TYPES = Java8.list("chest", "block", "entity", "fishing", "gift", "generic");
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
    private EditBox idField;
    private EditBox rollsField;
    private EditBox bonusRollsField;
    private EditBox searchField;
    private EditBox weightField;
    private EditBox minField;
    private EditBox maxField;
    private Button modeButton;
    private Button typeButton;
    private Button resetButton;
    private Button previewButton;
    private Button poolPreviousButton;
    private Button poolNextButton;
    private Button poolAddButton;
    private Button poolDeleteButton;
    private Button poolConditionsButton;
    private Button enchantmentsButton;
    private Button mapGenerationButton;
    private Button entryConditionsButton;
    private String query = "";
    private int selectedEntry = -1;
    private int selectedPool;
    private int entryScroll;
    private int suggestionScroll;
    private int tableIdScroll;
    private String suggestionCacheQuery;
    private List<ClientLootStacks.PaletteItem> suggestionCache = Java8.list();
    private String tableIdCacheQuery;
    private List<String> tableIdCache = Java8.list();
    private int tableIdSelection;
    private boolean draggingSuggestionScrollbar;
    private boolean draggingEntryScrollbar;
    private boolean draggingTableIdScrollbar;
    private boolean restoreSearchFocus;
    private boolean focusTableIdOnInit;
    private boolean invalidIdHighlight;
    private boolean numberProviderFieldsValid = true;
    private String error = "";

    @com.github.bsideup.jabel.Desugar
    private record WidgetVisibility(Widget widget, boolean visible) {}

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
        super(new net.minecraft.util.text.TranslationTextComponent(!editingLoadedTable && (definition == null || addOnSave)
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

    private void updateTableIdOverlayWidget(Widget widget, boolean open, int suggestionCount) {
        if (widget == null) return;
        widget.visible = !open || !intersectsTableIdOverlay(
                widget.x, widget.y, widget.getWidth(), widget.getHeight(), suggestionCount);
    }

    @Override
    protected void init() {
        // The shared outline starts at leftX + 3: keep four pixels of inner text padding,
        // and stop the field before the clear button instead of drawing beneath it.
        int searchTextX = leftX() + 7;
        searchField = new EditBox(font, searchTextX, searchY() + 6,
                searchClearX() - searchTextX, 18,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.search"));
        searchField.setBordered(false);
        searchField.setHint(new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.search"));
        searchField.setValue(query);
        searchField.setResponder(value -> {
            query = value;
            suggestionScroll = 0;
            restoreSearchFocus = true;
        });
        addRenderableWidget(searchField);
        if (restoreSearchFocus) {
            setFocused(searchField);
            searchField.setFocused(true);
            restoreSearchFocus = false;
        }

        idField = new EditBox(font, rightX() + 4, PANEL_Y + 18, rightW() - 8, 20,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.id"));
        idField.setMaxLength(256);
        idField .setValue(draft.id);
        idField.setEditable(!editingLoadedTable);
        idField .setTextColor(invalidIdHighlight ? INVALID_ID_COLOR : ID_TEXT_COLOR);
        idField .setResponder(value -> {
            draft.id = value.trim();
            tableIdScroll = 0;
            tableIdSelection = 0;
            if (isValidTableId(draft.id)) clearInvalidId();
            refreshPreviewButton();
        });
        addRenderableWidget(idField);
        if (focusTableIdOnInit) {
            setFocused(idField);
            idField.setFocused(true);
            idField.moveCursorToEnd();
            focusTableIdOnInit = false;
        }

        int half = (rightW() - 12) / 2;
        int modeY = PANEL_Y + 42;
        modeButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.mode", modeLabel()), button -> {
            syncFields();
            draft.mode = switch (draft.mode) { case "append" -> "replace"; case "replace" -> "empty"; default -> "append"; };
            rebuildWidgets();
        }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.editor." + draft.mode + "_help")))
                 .bounds(rightX() + 4, modeY, half, 20).build();
        modeButton.active = !editingLoadedTable;
        addRenderableWidget(modeButton);
        typeButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.type", typeLabel()), button -> {
            syncFields();
            int index = TYPES.indexOf(draft.type);
            draft.type = TYPES.get((Math.max(0, index) + 1) % TYPES.size());
            rebuildWidgets();
        }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.type")))
                 .bounds(rightX() + 8 + half, modeY, half, 20).build();
        typeButton.active = !editingLoadedTable;
        addRenderableWidget(typeButton);

        int rollsLabelW = Math.min(48, Math.max(34, font.width(
                new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.rolls")) + 5));
        boolean showReset = shouldShowReset(original != null, editingLoadedTable);
        rollsField = numberProviderField(rightX() + 4 + rollsLabelW, PANEL_Y + 66,
                Math.max(28, half - rollsLabelW), currentRollsText(activePool()), true);
        int bonusX = rightX() + 8 + half;
        bonusRollsField = numberProviderField(bonusX + 38, PANEL_Y + 66,
                Math.max(28, rightW() - half - 50), currentBonusRollsText(activePool()), false);

        int poolY = PANEL_Y + 90;
        poolPreviousButton = Button.builder(new net.minecraft.util.text.StringTextComponent("‹"), button -> selectPool(selectedPool - 1))
                 .bounds(rightX() + 4, poolY, 20, 18).build();
        poolPreviousButton.active = selectedPool > 0;
        addRenderableWidget(poolPreviousButton);
        poolNextButton = Button.builder(new net.minecraft.util.text.StringTextComponent("›"), button -> selectPool(selectedPool + 1))
                 .bounds(rightX() + 26, poolY, 20, 18).build();
        poolNextButton.active = selectedPool + 1 < draft.pools.size();
        addRenderableWidget(poolNextButton);
        poolAddButton = Button.builder(new net.minecraft.util.text.StringTextComponent("+"), button -> addPool())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.pool.add")))
                 .bounds(rightX() + rightW() - 46, poolY, 20, 18).build();
        addRenderableWidget(poolAddButton);
        poolDeleteButton = Button.builder(new net.minecraft.util.text.StringTextComponent("−"), button -> deletePool())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.pool.delete")))
                 .bounds(rightX() + rightW() - 24, poolY, 20, 18).build();
        poolDeleteButton.active = draft.pools.size() > 1;
        addRenderableWidget(poolDeleteButton);
        poolConditionsButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent(
                        "customloottables.conditions.pool_button", selectedPool + 1, draft.pools.size(),
                        LootConditionsEditorScreen.parse(activePool().conditions_json).size()),
                        button -> openPoolConditions())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.pool_help")))
                 .bounds(rightX() + 50, poolY, Math.max(32, rightW() - 100), 18).build();
        addRenderableWidget(poolConditionsButton);

        if (showReset) {
            resetButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.reset_original"),
                            button -> requestReset())
                    .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.reset_original")))
                     .bounds(rightX() + 8 + half, PANEL_Y + 112, half, 18).build();
            addRenderableWidget(resetButton);
        } else resetButton = null;

        int previewX = rightX() + 4;
        previewButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.open"),
                        button -> openPreview())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.preview")))
                 .bounds(previewX, PANEL_Y + 112, showReset ? half : rightW() - 8, 18).build();
        previewButton.active = canPreview(draft.id);
        addRenderableWidget(previewButton);
        addLegacyRenderable((ctx, mouseX, mouseY, delta) -> {
            if (previewButton.visible) CustomLootTableSprites.draw(ctx, CustomLootTableSprites.EYE,
                    previewX + 3, PANEL_Y + 113, 16, 16);
        });

        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            int y = entryControlsY();
            int halfEntryButton = (rightW() - 12) / 2;
            entryConditionsButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent(
                            "customloottables.conditions.entry_button",
                            LootConditionsEditorScreen.parse(entry.conditions_json).size()),
                            button -> openEntryConditions())
                    .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.entry_help")))
                     .bounds(rightX() + 4, y + 20,
                            !"item".equals(entry.entry_type) ? rightW() - 8 : halfEntryButton, 18).build();
            addRenderableWidget(entryConditionsButton);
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
                    mapGenerationButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent(
                                    entry.map_generation != null && entry.map_generation.enabled
                                            ? "customloottables.maps.button_active"
                                            : "customloottables.maps.button"), button -> openMapGeneration())
                            .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.maps.button_help")))
                             .bounds(rightX() + 8 + halfEntryButton, y + 20, halfEntryButton, 18).build();
                    addRenderableWidget(mapGenerationButton);
                    int mapButtonX = rightX() + 8 + halfEntryButton;
                    addLegacyRenderable((context, mouseX, mouseY, delta) -> {
                        if (mapGenerationButton != null && mapGenerationButton.visible) {
                            context.renderItem(ClientLootStacks.stack(net.minecraft.item.Items.FILLED_MAP),
                                    mapButtonX + 2, y + 21);
                        }
                    });
                } else {
                    mapGenerationButton = null;
                    enchantmentsButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.button"),
                                    button -> openEnchantments())
                            .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.tooltip")))
                             .bounds(rightX() + 8 + halfEntryButton, y + 20, halfEntryButton, 18).build();
                    enchantmentsButton.active = "item".equals(entry.entry_type);
                    addRenderableWidget(enchantmentsButton);
                }
            }
        } else {
            weightField = minField = maxField = null;
            enchantmentsButton = null;
            mapGenerationButton = null;
            entryConditionsButton = null;
        }

        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.cancel"),
                button -> onClose()).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.cancel_unsaved")))
                 .bounds(width / 2 - 102, bottom(), 98, 18).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.save"),
                button -> save()).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.save")))
                 .bounds(width / 2 + 4, bottom(), 98, 18).build());
        addLegacyRenderable((ctx, mouseX, mouseY, delta) -> {
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.REJECT,
                    width / 2 - 98, bottom(), 18, 18);
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.ACCEPT,
                    width / 2 + 8, bottom(), 18, 18);
        });
    }

    private EditBox numberField(int x, int y, int w, int value, int maxLength) {
        EditBox field = new ValidatedEditBox(font, x, y, w, 20, new net.minecraft.util.text.StringTextComponent(""),
                text -> text.isEmpty() || text.chars().allMatch(Character::isDigit));
        field.setMaxLength(maxLength);
        field.setValue(Integer.toString(value));
        addRenderableWidget(field);
        return field;
    }

    /** Updates the slot count overlay while the user is typing, not only after leaving the entry. */
    private void bindLiveEntryNumbers(LootEntryDefinition entry) {
        weightField .setResponder(value -> entry.weight = parse(value, 1, 10_000));
        minField .setResponder(value -> {
            entry.min_count = parse(value, 1, 99);
            int typedMaximum = parse(maxField.getValue(), 1, 99);
            entry.max_count = Math.max(entry.min_count, typedMaximum);
            if (typedMaximum < entry.min_count) {
                maxField .setValue(Integer.toString(entry.min_count));
            }
        });
        maxField .setResponder(value ->
                entry.max_count = Math.max(entry.min_count, parse(value, 1, 99)));
    }

    private EditBox numberProviderField(int x, int y, int width, String value,
                                                boolean integerOnly) {
        EditBox field = new ValidatedEditBox(font, x, y, width, 20, new net.minecraft.util.text.StringTextComponent(""),
                text -> text.isEmpty() || (integerOnly
                        ? text.matches("[0-9\\-– ]*") : text.matches("[0-9.\\-– ]*")));
        field.setMaxLength(32);
        field .setValue(value);
        addRenderableWidget(field);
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
        suggestionCache = Java8.listCopy(ClientLootStacks.palette(query));
        return suggestionCache;
    }

    static List<String> tableIdSuggestions(Collection<String> availableIds, String query) {
        String lowered = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return availableIds.stream()
                .filter(id -> id != null && !id.trim().isEmpty())
                .map(String::trim)
                .distinct()
                .filter(id -> lowered.isEmpty() || id.toLowerCase(Locale.ROOT).contains(lowered))
                .sorted(Comparator.comparingInt((String id) -> tableIdMatchRank(id, lowered))
                        .thenComparing(String::compareTo))
                .collect(java.util.stream.Collectors.toList());
    }

    static boolean canPreview(String id) {
        return isValidTableId(id);
    }

    static boolean isValidTableId(String id) {
        if (id == null) return false;
        String value = id.trim();
        int separator = value.indexOf(':');
        if (separator <= 0 || separator != value.lastIndexOf(':') || separator == value.length() - 1) {
            return false;
        }
        String namespace = value.substring(0, separator);
        String path = value.substring(separator + 1);
        return namespace.matches("[a-z0-9_.-]+")
                && path.matches("[a-z0-9/._-]+")
                && ResourceLocation.tryParse(value) != null;
    }

    static boolean shouldShowReset(boolean existingCustomization, boolean editingLoadedTable) {
        return existingCustomization || editingLoadedTable;
    }

    static boolean shouldShowResetButton(LootTableDefinition original, boolean editingLoadedTable) {
        return shouldShowReset(original != null, editingLoadedTable);
    }

    static boolean shouldShowTableIdSuggestions(Collection<String> availableIds, String query, boolean focused) {
        if (!focused || query == null || query.trim().isEmpty()) return false;
        String current = query.trim();
        List<String> matches = tableIdSuggestions(availableIds, current);
        return !matches.isEmpty() && matches.stream().noneMatch(current::equals);
    }

    static boolean shouldShowIdSuggestions(Collection<String> availableIds, String query, boolean focused) {
        return shouldShowTableIdSuggestions(availableIds, query, focused);
    }

    static String restorationId(LootTableDefinition original) {
        return original == null ? null : original.id;
    }

    static String idAfterAddingItem(String currentId, int entryCountBeforeAdd) {
        return entryCountBeforeAdd == 0 && (currentId == null || currentId.trim().isEmpty())
                ? "customloottables:" : currentId;
    }

    static String paletteDisplayId(LootEntryDefinition entry) {
        if (entry == null) return "";
        return entry.source_reference != null && !entry.source_reference.trim().isEmpty()
                ? entry.source_reference : entry.item_id;
    }

    static boolean paletteMatches(String query, LootEntryDefinition entry, String name, String translatedName) {
        String lowered = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (lowered.isEmpty()) return true;
        if (entry == null) return false;
        String itemId = entry.item_id == null ? "" : entry.item_id;
        String sourceReference = entry.source_reference == null ? "" : entry.source_reference;
        return itemId.toLowerCase(Locale.ROOT).contains(lowered)
                || sourceReference.toLowerCase(Locale.ROOT).contains(lowered)
                || (name != null && name.toLowerCase(Locale.ROOT).contains(lowered))
                || (translatedName != null && translatedName.toLowerCase(Locale.ROOT).contains(lowered));
    }

    private static int tableIdMatchRank(String id, String query) {
        if (query.isEmpty()) return 2;
        String lowered = id.toLowerCase(Locale.ROOT);
        if (lowered.equals(query)) return 0;
        if (lowered.startsWith(query)) return 1;
        int separator = lowered.indexOf(':');
        if (separator >= 0 && lowered.substring(separator + 1).startsWith(query)) return 2;
        return 3;
    }

    private List<String> currentTableIdSuggestions() {
        String value = idField == null ? draft.id : idField.getValue();
        if (value.equals(tableIdCacheQuery)) return tableIdCache;
        tableIdCacheQuery = value;
        tableIdCache = tableIdSuggestions(configScreen.catalogTableIds(), value);
        return tableIdCache;
    }

    private boolean tableIdListOpen() {
        if (!creatingNewTable || idField == null || !idField.isFocused() || idField.getValue().trim().isEmpty()) return false;
        String current = idField.getValue().trim();
        List<String> matches = currentTableIdSuggestions();
        return !matches.isEmpty() && matches.stream().noneMatch(current::equals);
    }

    private int maxTableIdScroll() {
        return Math.max(0, currentTableIdSuggestions().size() - visibleTableIds());
    }

    private void chooseTableId(String id) {
        draft.id = id;
        idField .setValue(id);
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
            idField .setValue(nextId);
        }
        LootEntryDefinition entry = new LootEntryDefinition();
        choice.copyTo(entry);
        activeEntries().add(entry);
        selectedEntry = activeEntries().size() - 1;
        entryScroll = maxEntryScroll();
        query = "";
        restoreSearchFocus = !prefixedNewId;
        focusTableIdOnInit = prefixedNewId;
        rebuildWidgets();
    }

    static String idAfterFirstItem(boolean creatingNewTable, String currentId, int existingEntryCount) {
        if (creatingNewTable && existingEntryCount == 0 && (currentId == null || currentId.trim().isEmpty())) {
            return "customloottables:";
        }
        return currentId == null ? "" : currentId;
    }

    static SearchClearState searchClearState(String currentTableId) {
        return new SearchClearState("", 0, false, currentTableId);
    }

    @com.github.bsideup.jabel.Desugar

    record SearchClearState(String query, int suggestionScroll, boolean restoreSearchFocus, String tableId) { }

    private void clearItemSearch() {
        SearchClearState cleared = searchClearState(idField.getValue());
        query = cleared.query();
        suggestionScroll = cleared.suggestionScroll();
        searchField .setValue(cleared.query());
        // setText invokes the regular typing listener, so override its focus request afterwards.
        restoreSearchFocus = cleared.restoreSearchFocus();
        // Deliberately do not change focus, rebuild widgets, or write draft/idField.
    }

    private void syncFields() {
        numberProviderFieldsValid = true;
        String providerError = new net.minecraft.util.text.TranslationTextComponent("customloottables.error.invalid_roll_range").getString();
        if (providerError.equals(error)) error = "";
        if (idField != null) draft.id = idField.getValue().trim();
        if (rollsField != null) {
            LootPoolDefinition pool = activePool();
            String input = rollsField.getValue().trim();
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
            String input = bonusRollsField.getValue().trim();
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
        error = new net.minecraft.util.text.TranslationTextComponent("customloottables.error.invalid_roll_range").getString();
    }

    private void refreshPreviewButton() {
        if (previewButton != null) previewButton.active = canPreview(draft.id);
    }

    private void clearInvalidId() {
        invalidIdHighlight = false;
        error = "";
        if (idField != null) idField .setTextColor(ID_TEXT_COLOR);
    }

    private void rejectInvalidId() {
        invalidIdHighlight = true;
        error = new net.minecraft.util.text.TranslationTextComponent("customloottables.error.invalid_table").getString();
        if (idField != null) {
            idField .setTextColor(INVALID_ID_COLOR);
            setFocused(idField);
            idField.setFocused(true);
            String value = idField.getValue();
            if (value.startsWith(":")) idField.moveCursorTo(0);
            else idField.moveCursorToEnd();
        }
        refreshPreviewButton();
    }

    private void openPreview() {
        syncFields();
        if (!canPreview(draft.id)) {
            rejectInvalidId();
            return;
        }
        minecraft.setScreen(new LootPreviewScreen(this, draft.copy()));
    }

    private void requestReset() {
        syncFields();
        minecraft.setScreen(new ResetLootTableScreen(this, original != null, this::resetToOriginal));
    }

    private void resetToOriginal() {
        if (original != null) configScreen.restoreOriginal(original.id);
        minecraft.setScreen(returnScreen);
    }

    private static int parse(EditBox field, int min, int max) {
        return parse(field.getValue(), min, max);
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
        rebuildWidgets();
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
            minecraft.setScreen(new EnchantmentWarningScreen(this, entry));
        } else {
            minecraft.setScreen(new EnchantmentEditorScreen(this, entry));
        }
    }

    private static boolean isMapEntry(LootEntryDefinition entry) {
        return "item".equals(entry.entry_type) && ("minecraft:map".equals(entry.item_id)
                || entry.map_generation != null && entry.map_generation.enabled);
    }

    private void openMapGeneration() {
        syncFields();
        if (selectedEntry < 0 || selectedEntry >= activeEntries().size()) return;
        minecraft.setScreen(new MapGenerationEditorScreen(this, activeEntries().get(selectedEntry)));
    }

    private void openPoolConditions() {
        syncFields();
        minecraft.setScreen(LootConditionsEditorScreen.forPool(this, activePool()));
    }

    private void openEntryConditions() {
        syncFields();
        if (selectedEntry < 0 || selectedEntry >= activeEntries().size()) return;
        minecraft.setScreen(LootConditionsEditorScreen.forEntry(this, activePool(),
                activeEntries().get(selectedEntry)));
    }

    private String modeLabel() {
        return new net.minecraft.util.text.TranslationTextComponent(switch (draft.mode) {
            case "replace" -> "customloottables.mode.replace";
            case "empty" -> "customloottables.mode.empty";
            default -> "customloottables.mode.append";
        }).getString();
    }

    private String typeLabel() { return new net.minecraft.util.text.TranslationTextComponent("customloottables.type." + draft.type).getString(); }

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
            error = new net.minecraft.util.text.TranslationTextComponent("customloottables.error.duplicate_table").getString();
            return;
        }
        if (draft.enabled && draft.entryCount() == 0 && !"empty".equals(draft.mode)) {
            error = new net.minecraft.util.text.TranslationTextComponent("customloottables.error.no_items").getString();
            return;
        }
        if (original == null || addOnSave) configScreen.addTable(draft);
        else configScreen.replaceTable(original, draft);
        if (returnScreen instanceof LoadedLootTablesScreen loadedTables) {
            loadedTables.showConfiguredResult();
        }
        minecraft.setScreen(returnScreen);
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        panel(context, leftX(), PANEL_Y, leftW(), panelH());
        panel(context, rightX(), PANEL_Y, rightW(), panelH());
        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            context.fill(rightX() + 3, entryControlsY() - 8, rightX() + rightW() - 3,
                    entryPanelBottom(), 0x55202A35);
            context .renderOutline(rightX() + 3, entryControlsY() - 8, rightW() - 6,
                    entryPanelBottom() - entryControlsY() + 8, 0xFF40506A);
        }
        context.fill(leftX() + 3, searchY(), leftX() + leftW() - 3, searchY() + 20, 0xFF000000);
        context.renderOutline(leftX() + 3, searchY(), leftW() - 6, 20, 0xFFAAAAAA);
        if (mouseX >= searchClearX() && mouseX < leftX() + leftW() - 3
                && mouseY >= searchY() && mouseY < searchY() + 20) {
            context.fill(searchClearX(), searchY(), leftX() + leftW() - 3, searchY() + 20, 0x443355BB);
        }
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        boolean tableIdOverlayOpen = tableIdListOpen();
        int tableIdSuggestionCount = tableIdOverlayOpen ? currentTableIdSuggestions().size() : 0;
        updateTableIdOverlayWidgets(tableIdOverlayOpen, tableIdSuggestionCount);
        super.render(context, mouseX, mouseY, delta);
        LootTargetBadge.draw(context, minecraft, configScreen, configScreen.targetCompactBadgeLabel());
        context .drawCenteredString(font, title, width / 2, 10, ScreenStyle.TEXT);

        context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.item_palette"),
                leftX() + 4, PANEL_Y + 8, 0xFFEECC77);
        CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                searchClearX() + 1, searchY() + 1, 18, 18);
        List<ClientLootStacks.PaletteItem> suggestions = suggestions();
        int first = Math.min(suggestionScroll, Math.max(0, suggestions.size() - visibleSuggestions()));
        int end = Math.min(suggestions.size(), first + visibleSuggestions());
        int rowRight = suggestionRowRight(suggestions.size());
        for (int i = first; i < end; i++) {
            ClientLootStacks.PaletteItem choice = suggestions.get(i);
            int y = suggestionsY() + (i - first) * 20;
            boolean hovered = mouseX >= leftX() + 3 && mouseX < rowRight
                    && mouseY >= y && mouseY < y + 19;
            context.fill(leftX() + 3, y, rowRight, y + 19, hovered ? 0x66335588 : 0x44000000);
            if (choice.isEmptyEntry()) context .drawCenteredString(font, "E",
                    leftX() + 13, y + 5, 0xFFCC66FF);
            else context .renderItem(choice.stack(), leftX() + 5, y + 1);
            context .drawString(font, ellipsize(choice.paletteLabel(), leftW() - 31),
                    leftX() + 25, y + 5, ScreenStyle.TEXT);
        }
        drawSuggestionScrollbar(context, suggestions.size());

        context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.id"),
                rightX() + 4, PANEL_Y + 6, ScreenStyle.MUTED);
        if (invalidIdHighlight) context .renderOutline(idField.x - 1, idField.y - 1,
                idField.getWidth() + 2, idField.getHeight() + 2, INVALID_ID_COLOR);
        if (!tableIdOverlayOpen || !intersectsTableIdOverlay(
                rightX() + 8, PANEL_Y + 72, 58, 10, tableIdSuggestionCount)) {
            context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.rolls"),
                    rightX() + 8, PANEL_Y + 72, ScreenStyle.MUTED);
            context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.bonus_rolls"),
                    rightX() + 8 + (rightW() - 12) / 2, PANEL_Y + 72, ScreenStyle.MUTED);
        }
        if (!tableIdOverlayOpen || !intersectsTableIdOverlay(
                rightX() + 4, gridY() - 12, rightW() - 8, 10, tableIdSuggestionCount)) {
            context .drawString(font,
                    new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.drops", activeEntries().size()), rightX() + 4,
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
            context .renderOutline(x, y, 20, 20, index == selectedEntry ? 0xFFFFFFFF : 0xFF666666);
            ItemStack stack = ClientLootStacks.fromEntry(entry);
            if (!stack.isEmpty()) context .renderItem(stack, x + 2, y + 2);
            else context .drawCenteredString(font,
                    LootEntryDisplay.symbol(entry.entry_type), x + 10, y + 6, 0xFFCC66FF);
            if (!stack.isEmpty() && entry.max_count > 1) {
                context.renderItemDecorations(font, stack, x + 2, y + 2, Integer.toString(entry.max_count));
            }
            if (mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20) {
                List<ITextComponent> tooltip = new java.util.ArrayList<>();
                if ("empty".equals(entry.entry_type)) {
                    tooltip.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.empty"));
                    tooltip.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.empty_weight", entry.weight));
                    tooltip.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.empty_help"));
                } else {
                    tooltip.add(stack.isEmpty()
                            ? LootEntryDisplay.label(entry.entry_type, entry.item_id, entry.source_reference)
                            : stack.getHoverName());
                    String technicalId = entry.item_id == null || entry.item_id.trim().isEmpty()
                            ? entry.source_reference : entry.item_id;
                    if (technicalId != null && !technicalId.trim().isEmpty()) tooltip.add(new net.minecraft.util.text.StringTextComponent(technicalId)
                            .withStyle(style -> style.withColor(net.minecraft.util.text.Color.fromRgb(0xAAAAAA))));
                    if ("item".equals(entry.entry_type)) tooltip.add(new net.minecraft.util.text.TranslationTextComponent(
                            "customloottables.preview.item_details",
                            entry.min_count, entry.max_count, entry.weight));
                    else tooltip.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.empty_weight", entry.weight));
                }
                entry.enchantments.forEach(enchantment -> {
                    StringBuilder text = new StringBuilder(enchantment.enchantment_id)
                            .append(" · ").append(enchantment.chance).append('%');
                    for (int level = 0; level < enchantment.level_weights.size(); level++) {
                        int weight = enchantment.level_weights.get(level);
                        if (weight > 0) text.append(" · L").append(level + 1).append('×').append(weight);
                    }
                    tooltip.add(new net.minecraft.util.text.StringTextComponent(text.toString()));
                });
                if (!entry.detected_enchantment_functions.isEmpty()) {
                    if (hasShiftDown()) {
                        tooltip.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.detected_vanilla"));
                        entry.detected_enchantment_functions.forEach(rule -> tooltip.add(new net.minecraft.util.text.StringTextComponent(rule)));
                    } else {
                        tooltip.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.hold_shift_details")
                                .withStyle(style -> style.withColor(net.minecraft.util.text.Color.fromRgb(0xFFCC55))));
                    }
                }
                if (entry.disable_vanilla_enchantments) {
                    tooltip.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.vanilla_disabled_tooltip"));
                }
                fr.zazac1.customloottables.MapGenerationDefinition map = entry.map_generation == null
                        ? fr.zazac1.customloottables.MapGenerationDefinition.fromFunctions(entry.functions_json)
                        : entry.map_generation;
                if (map.enabled) tooltip.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.maps.tooltip_summary",
                        map.destination, map.decoration, map.zoom, map.search_radius));
                List<String> conditions = LootConditionDescriptions.describe(
                        activePool().conditions_json, entry.conditions_json);
                if (!conditions.isEmpty()) {
                    tooltip.add(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.title"));
                    conditions.forEach(condition -> tooltip.add(new net.minecraft.util.text.StringTextComponent(condition)
                            .withStyle(style -> style.withColor(net.minecraft.util.text.Color.fromRgb(condition.startsWith("JSON:")
                                    ? 0x888888 : 0xFFCC55)))));
                }
                drawProgressiveItemTooltip(context, tooltip, mouseX, mouseY);
            }
        }
        if (activeEntries().isEmpty() && (!tableIdOverlayOpen || !intersectsTableIdOverlay(
                rightX() + 8, gridY() + 12, rightW() - 16, 10, tableIdSuggestionCount))) {
            context .drawCenteredString(font,
                    ellipsize(new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.empty_hint").getString(), rightW() - 16),
                    rightX() + rightW() / 2, gridY() + 12, ScreenStyle.MUTED);
        }

        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            int y = entryControlsY();
            String entryName = LootEntryDisplay.label(
                    entry.entry_type, entry.item_id, entry.source_reference).getString();
            context .drawString(font, ellipsize(entryName, rightW() - 40),
                    rightX() + 8, y + 5, ScreenStyle.TEXT);
            CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                    deleteEntryX(), y, 18, 18);
            context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.weight"),
                    rightX() + 4, y + 45, ScreenStyle.MUTED);
            if ("item".equals(entry.entry_type)) {
                int fieldW = Math.max(30, (rightW() - 50) / 3);
                context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.min"), rightX() + 8 + fieldW, y + 45, ScreenStyle.MUTED);
                context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.max"), rightX() + 12 + fieldW * 2, y + 45, ScreenStyle.MUTED);
            }
        }
        if ("empty".equals(draft.mode)) context .drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.empty_mode"), rightX() + rightW() / 2,
                gridY() + gridRows() * SLOT - 10, ScreenStyle.RED);
        if (!error.trim().isEmpty()) context .drawCenteredString(font, error, width / 2, height - 43, ScreenStyle.RED);
        RecipeStyleScrollBar.draw(context, entryScrollbarX(), gridY(), entryScrollbarH(),
                entryScroll, maxEntryScroll(), draggingEntryScrollbar);
        drawTableIdSuggestions(context, mouseX, mouseY);
        drawTechnicalTooltip(context, mouseX, mouseY);
    }

    private void drawTechnicalTooltip(GuiGraphics context, int mouseX, int mouseY) {
        int half = (rightW() - 12) / 2;
        if (inside(mouseX, mouseY, rightX() + 4, PANEL_Y + 66, 48, 20)) {
            drawWrappedTooltip(context, Java8.list(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.rolls")),
                    mouseX, mouseY);
        } else if (inside(mouseX, mouseY, rightX() + 8 + half, PANEL_Y + 66, 40, 20)) {
            drawWrappedTooltip(context, Java8.list(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.bonus_rolls")),
                    mouseX, mouseY);
        } else if (inside(mouseX, mouseY, rightX() + 48, PANEL_Y + 90,
                Math.max(1, rightW() - 96), 18)) {
            drawWrappedTooltip(context, Java8.list(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.pool")),
                    mouseX, mouseY);
        } else if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            int y = entryControlsY() + 42;
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            int fieldW = !"item".equals(entry.entry_type)
                    ? rightW() - 8 : Math.max(30, (rightW() - 50) / 3);
            if (inside(mouseX, mouseY, rightX() + 4, y, fieldW, 18)) {
                drawWrappedTooltip(context, Java8.list(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.entry.weight")),
                        mouseX, mouseY);
            } else if ("item".equals(entry.entry_type)
                    && inside(mouseX, mouseY, rightX() + 8 + fieldW, y, fieldW, 18)) {
                drawWrappedTooltip(context, Java8.list(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.entry.minimum")),
                        mouseX, mouseY);
            } else if ("item".equals(entry.entry_type)
                    && inside(mouseX, mouseY, rightX() + 12 + fieldW * 2, y, fieldW, 18)) {
                drawWrappedTooltip(context, Java8.list(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.entry.maximum")),
                        mouseX, mouseY);
            }
        }
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private void drawSuggestionScrollbar(GuiGraphics context, int count) {
        RecipeStyleScrollBar.draw(context, suggestionScrollbarX(), suggestionsY(), suggestionScrollbarH(),
                suggestionScroll, Math.max(0, count - visibleSuggestions()), draggingSuggestionScrollbar);
    }

    private void drawTableIdSuggestions(GuiGraphics context, int mouseX, int mouseY) {
        if (!tableIdListOpen()) return;
        List<String> ids = currentTableIdSuggestions();
        if (ids.isEmpty()) return;
        tableIdScroll = Math.min(tableIdScroll, Math.max(0, ids.size() - visibleTableIds()));
        tableIdSelection = Math.min(tableIdSelection, ids.size() - 1);
        int x = tableIdListX();
        int y = tableIdListY();
        int width = tableIdListW();
        int height = tableIdListH(ids.size());
        context.fill(x, y, x + width, y + height, 0xFF000000);
        context .renderOutline(x, y, width, height, 0xFF9AA4AA);
        context.enableScissor(x + 1, y + 1, x + width - 1, y + height - 1);
        int rowRight = ids.size() > visibleTableIds() ? tableIdScrollbarX() - 1 : x + width - 1;
        int end = Math.min(ids.size(), tableIdScroll + visibleTableIds());
        for (int index = tableIdScroll; index < end; index++) {
            int rowY = y + (index - tableIdScroll) * 18;
            boolean hovered = mouseX >= x + 1 && mouseX < rowRight
                    && mouseY >= rowY && mouseY < rowY + 18;
            int color = index == tableIdSelection ? 0xFF334F78 : hovered ? 0xFF263A55 : 0xFF000000;
            context.fill(x + 1, rowY + 1, rowRight, rowY + 17, color);
            context .drawString(font, ellipsize(ids.get(index), rowRight - x - 8),
                    x + 4, rowY + 5, ScreenStyle.TEXT);
        }
        int maxScroll = Math.max(0, ids.size() - visibleTableIds());
        if (maxScroll > 0) RecipeStyleScrollBar.draw(context, tableIdScrollbarX(), y, height,
                tableIdScroll, maxScroll, draggingTableIdScrollbar);
        context.disableScissor();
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
        if (tableIdListOpen()) {
            List<String> ids = currentTableIdSuggestions();
            int max = Math.max(0, ids.size() - visibleTableIds());
            int listHeight = tableIdListH(ids.size());
            boolean insideList = mouseX >= tableIdListX() && mouseX < tableIdListX() + tableIdListW()
                    && mouseY >= tableIdListY() && mouseY < tableIdListY() + listHeight;
            if (button == 0 && max > 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, tableIdScrollbarX(),
                    tableIdListY(), listHeight, max)) {
                draggingTableIdScrollbar = true;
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
            suggestionScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, suggestionsY(),
                    suggestionScrollbarH(), suggestionMax);
            return true;
        }
        if (button == 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, entryScrollbarX(),
                gridY(), entryScrollbarH(), maxEntryScroll())) {
            draggingEntryScrollbar = true;
            entryScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, gridY(), entryScrollbarH(), maxEntryScroll());
            return true;
        }
        if (button == 0 && selectedEntry >= 0 && selectedEntry < activeEntries().size()
                && mouseX >= deleteEntryX() && mouseX < deleteEntryX() + 18
                && mouseY >= entryControlsY() && mouseY < entryControlsY() + 18) {
            activeEntries().remove(selectedEntry);
            selectedEntry = Math.min(selectedEntry, activeEntries().size() - 1);
            entryScroll = Math.min(entryScroll, maxEntryScroll());
            rebuildWidgets();
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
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
                rebuildWidgets();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingTableIdScrollbar) {
            List<String> ids = currentTableIdSuggestions();
            tableIdScroll = RecipeStyleScrollBar.valueFromMouse(
                    mouseY, tableIdListY(), tableIdListH(ids.size()), maxTableIdScroll());
            return true;
        }
        if (draggingSuggestionScrollbar) {
            int max = Math.max(0, suggestions().size() - visibleSuggestions());
            suggestionScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, suggestionsY(), suggestionScrollbarH(), max);
            return true;
        }
        if (draggingEntryScrollbar) {
            entryScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, gridY(), entryScrollbarH(), maxEntryScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingTableIdScrollbar = false;
        draggingSuggestionScrollbar = false;
        draggingEntryScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        int direction = -(int) Math.signum(amount);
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
        if (font.width(value) <= maxWidth) return value;
        String suffix = "…";
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width(suffix))) + suffix;
    }

    private void panel(GuiGraphics context, int x, int y, int w, int h) {
        context.fill(x, y, x + w, y + h, 0x99141A20);
        context.renderOutline(x, y, w, h, 0xFF40506A);
    }

    @Override
    public void onClose() {
        syncFields();
        if (!GSON.toJson(draft).equals(initialDraft)) {
            minecraft.setScreen(new SaveChangesScreen(this, this::save, () -> minecraft.setScreen(returnScreen)));
        } else minecraft.setScreen(returnScreen);
    }
}

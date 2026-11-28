package fr.zazac1.customloottables.client;

import com.google.gson.Gson;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.CustomRecipeItemBridge;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.lwjgl.glfw.GLFW;

/** Visual loot-table builder based on Custom Recipe's two-panel recipe builder. */
final class LootTableEditorScreen extends StyledScreen {
    private static final Gson GSON = new Gson();
    private static final List<String> TYPES = fr.zazac1.customloottables.Java8.list("chest", "block", "entity", "fishing", "gift", "generic");
    private static final int PAD = 12;
    private static final int PANEL_Y = 34;
    private static final int SLOT = 24;
    private static final int ID_SUGGESTION_ROW_HEIGHT = 18;
    private static final int MAX_ID_SUGGESTION_ROWS = 4;
    private static final String NEW_TABLE_ID_PREFIX = "customloottables:";
    private static final int ID_TEXT_COLOR = 0xFFE0E0E0;
    private static final int INVALID_ID_COLOR = 0xFFFF5555;
    private final ConfigScreen configScreen;
    private final Screen returnScreen;
    private final LootTableDefinition original;
    private final LootTableDefinition draft;
    private final boolean addOnSave;
    private final boolean editingLoadedTable;
    private final String initialDraft;
    private EditBox idField;
    private EditBox rollsField;
    private EditBox searchField;
    private EditBox weightField;
    private EditBox minField;
    private EditBox maxField;
    private Button previewButton;
    private String query = "";
    private int selectedEntry = -1;
    private int selectedPool;
    private int entryScroll;
    private int suggestionScroll;
    private int idSuggestionScroll;
    private int idSuggestionSelection;
    private boolean draggingSuggestionScrollbar;
    private boolean draggingEntryScrollbar;
    private boolean restoreSearchFocus;
    private boolean restoreIdFocus;
    private boolean invalidIdHighlight;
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

    private LootTableEditorScreen(ConfigScreen configScreen, Screen returnScreen,
                                  LootTableDefinition definition, boolean addOnSave, boolean editingLoadedTable) {
        super(new net.minecraft.util.text.TranslationTextComponent(!editingLoadedTable && (definition == null || addOnSave)
                ? "customloottables.editor.create" : "customloottables.editor.edit"));
        this.configScreen = configScreen;
        this.returnScreen = returnScreen;
        this.original = addOnSave ? null : definition;
        this.draft = definition == null ? new LootTableDefinition() : definition.copy();
        this.addOnSave = addOnSave;
        this.editingLoadedTable = editingLoadedTable;
        ensureEditablePools();
        if (editingLoadedTable) this.draft.mode = "replace";
        this.initialDraft = GSON.toJson(this.draft);
        if (!activeEntries().isEmpty()) selectedEntry = 0;
    }

    private void ensureEditablePools() {
        if (!draft.pools.isEmpty()) return;
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.name = "Pool 1";
        pool.rolls = draft.rolls;
        pool.rolls_json = Integer.toString(draft.rolls);
        for (LootEntryDefinition entry : draft.entries) pool.entries.add(entry.copy());
        draft.pools.add(pool);
    }

    private LootPoolDefinition activePool() {
        ensureEditablePools();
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
    private int entryControlsY() { return bottom() - 52; }
    private int gridColumns() { return Math.max(1, (rightW() - 16) / SLOT); }
    private int gridRows() { return Math.max(1, (entryControlsY() - gridY() - 6) / SLOT); }
    private int visibleEntries() { return gridColumns() * gridRows(); }
    private int maxEntryScroll() { return Math.max(0, activeEntries().size() - visibleEntries()); }
    private int searchClearX() { return leftX() + leftW() - 22; }
    private int suggestionScrollbarX() { return leftX() + leftW() - RecipeStyleScrollBar.THUMB_WIDTH; }
    private int suggestionRowRight(int count) {
        return count > visibleSuggestions() ? suggestionScrollbarX() - 1 : leftX() + leftW() - 3;
    }
    private int suggestionScrollbarH() { return bottom() - suggestionsY() - 4; }
    private int entryScrollbarX() { return rightX() + rightW() - RecipeStyleScrollBar.THUMB_WIDTH; }
    private int entryScrollbarH() { return Math.max(16, entryControlsY() - gridY() - 4); }
    private int deleteEntryX() { return rightX() + rightW() - 25; }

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
        idField.setValue(draft.id);
        idField.setEditable(!editingLoadedTable);
        if (!editingLoadedTable) {
            idField.setResponder(value -> {
                draft.id = value.trim();
                idSuggestionScroll = 0;
                idSuggestionSelection = 0;
                if (isValidTableId(draft.id) && invalidIdHighlight) clearInvalidId();
                updatePreviewState();
            });
        }
        idField.setTextColor(invalidIdHighlight ? INVALID_ID_COLOR : ID_TEXT_COLOR);
        addRenderableWidget(idField);
        if (restoreIdFocus) {
            setFocused(idField);
            idField.setFocused(true);
            idField.setCursorPosition(idField.getValue().length());
            restoreIdFocus = false;
        }

        int half = (rightW() - 12) / 2;
        int modeY = PANEL_Y + 42;
        Button modeButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.mode", modeLabel()), button -> {
            syncFields();
            draft.mode = switch (draft.mode) { case "append" -> "replace"; case "replace" -> "empty"; default -> "append"; };
            rebuildWidgets();
        }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.editor." + draft.mode + "_help")))
                .bounds(rightX() + 4, modeY, half, 20).build();
        modeButton.active = !editingLoadedTable;
        addRenderableWidget(modeButton);
        Button typeButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.type", typeLabel()), button -> {
            syncFields();
            int index = TYPES.indexOf(draft.type);
            draft.type = TYPES.get((Math.max(0, index) + 1) % TYPES.size());
            rebuildWidgets();
        }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.type")))
                .bounds(rightX() + 8 + half, modeY, half, 20).build();
        typeButton.active = !editingLoadedTable;
        addRenderableWidget(typeButton);

        int rollsLabelW = Math.min(58, Math.max(42, font.width(
                new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.rolls")) + 8));
        boolean showReset = shouldShowReset(original != null, editingLoadedTable);
        rollsField = numberField(rightX() + 4 + rollsLabelW, PANEL_Y + 66,
                Math.max(34, showReset ? half - rollsLabelW : rightW() - 8 - rollsLabelW), activePool().rolls, 2);
        if (showReset) {
            addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.restore"),
                    button -> confirmResetToOriginal())
                    .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.reset_original")))
                    .bounds(rightX() + 8 + half, PANEL_Y + 66, half, 20).build());
        }

        int poolY = PANEL_Y + 90;
        int poolLabelWidth = Math.max(44, rightW() - 100);
        addRenderableWidget(Button.builder(new net.minecraft.util.text.StringTextComponent("‹"), button -> selectPool(-1))
                .bounds(rightX() + 4, poolY, 20, 18).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent(
                        "customloottables.conditions.pool_button", selectedPool + 1, draft.pools.size(),
                        LootConditionsEditorScreen.conditionCount(activePool().conditions_json)),
                        button -> openPoolConditions())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.pool_help")))
                .bounds(rightX() + 26, poolY, poolLabelWidth, 18).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.StringTextComponent("›"), button -> selectPool(1))
                .bounds(rightX() + 28 + poolLabelWidth, poolY, 20, 18).build());
        Button removePool = Button.builder(new net.minecraft.util.text.StringTextComponent("−"), button -> removePool())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.pool.delete")))
                .bounds(rightX() + rightW() - 46, poolY, 20, 18).build();
        removePool.active = draft.pools.size() > 1;
        addRenderableWidget(removePool);
        addRenderableWidget(Button.builder(new net.minecraft.util.text.StringTextComponent("+"), button -> addPool())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.pool.add")))
                .bounds(rightX() + rightW() - 24, poolY, 20, 18).build());

        int previewX = rightX() + 4;
        previewButton = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.open"), button -> openPreview())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.editor.preview")))
                .bounds(previewX, PANEL_Y + 114, rightW() - 8, 18).build();
        previewButton.active = canPreview(idField.getValue());
        addRenderableWidget(previewButton);
        addLegacyRenderable((ctx, mouseX, mouseY, delta) -> {
            CustomLootTableSprites.draw(ctx, CustomLootTableSprites.EYE,
                    previewX + 3, PANEL_Y + 115, 16, 16);
        });

        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            int y = entryControlsY();
            addRenderableWidget(Button.builder(new net.minecraft.util.text.StringTextComponent("Edit"), button -> {
                syncFields(); minecraft.setScreen(new LootEntryFeaturesScreen(this, entry));
            }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.entry_help")))
                    .bounds(rightX() + rightW() - 118, y - 3, 88, 18).build());
            int fieldW = Math.max(30, (rightW() - 50) / 3);
            weightField = numberField(rightX() + 4, y + 18, fieldW, entry.weight, 5);
            minField = numberField(rightX() + 8 + fieldW, y + 18, fieldW, entry.min_count, 2);
            maxField = numberField(rightX() + 12 + fieldW * 2, y + 18, fieldW, entry.max_count, 2);
        } else {
            weightField = minField = maxField = null;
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
        EditBox field = new EditBox(font, x, y, w, 20, new net.minecraft.util.text.StringTextComponent(""));
        field.setMaxLength(maxLength);
        field.setValue(Integer.toString(value));
        field.setFilter(text -> text.isEmpty() || text.chars().allMatch(Character::isDigit));
        addRenderableWidget(field);
        return field;
    }

    private void openPoolConditions() {
        syncFields();
        minecraft.setScreen(LootConditionsEditorScreen.forPool(this, activePool()));
    }

    static List<String> tableIdSuggestions(List<String> availableIds, String input) {
        String query = input == null ? "" : input.trim().toLowerCase(Locale.ROOT);
        return availableIds.stream()
                .filter(id -> id != null && ResourceLocation.tryParse(id) != null)
                .distinct()
                .filter(id -> query.isEmpty() || id.toLowerCase(Locale.ROOT).contains(query))
                .sorted(Comparator
                        .comparingInt((String id) -> suggestionRank(id, query))
                        .thenComparing((String id) -> id))
                .collect(java.util.stream.Collectors.toList());
    }

    private static int suggestionRank(String id, String query) {
        if (query.isEmpty()) return 0;
        String lowered = id.toLowerCase(Locale.ROOT);
        if (lowered.equals(query)) return 0;
        if (lowered.startsWith(query)) return 1;
        int separator = lowered.indexOf(':');
        if (separator >= 0 && lowered.substring(separator + 1).startsWith(query)) return 2;
        return 3;
    }

    static boolean isValidTableId(String id) {
        if (id == null) return false;
        String value = id.trim();
        int separator = value.indexOf(':');
        if (separator <= 0 || separator != value.lastIndexOf(':') || separator == value.length() - 1) return false;
        String namespace = value.substring(0, separator);
        String path = value.substring(separator + 1);
        return namespace.matches("[a-z0-9_.-]+")
                && path.matches("[a-z0-9/._-]+")
                && ResourceLocation.tryParse(value) != null;
    }

    static boolean canPreview(String id) {
        return isValidTableId(id);
    }

    static boolean shouldShowReset(boolean existingCustomization, boolean editingLoadedTable) {
        return existingCustomization || editingLoadedTable;
    }

    static String idAfterAddingItem(String currentId, int entryCountBeforeAdd) {
        return entryCountBeforeAdd == 0 && (currentId == null || currentId.trim().isEmpty())
                ? NEW_TABLE_ID_PREFIX : currentId;
    }

    static boolean shouldShowIdSuggestions(List<String> availableIds, String input, boolean focused) {
        if (!focused || input == null || input.trim().isEmpty()) return false;
        String normalized = input.trim();
        if (availableIds.stream().anyMatch(id -> id != null && id.equalsIgnoreCase(normalized))) return false;
        return !tableIdSuggestions(availableIds, normalized).isEmpty();
    }

    static String restorationId(LootTableDefinition original) {
        return original == null ? null : original.id;
    }

    private List<String> idSuggestions() {
        return tableIdSuggestions(configScreen.catalogTableIds(), idField == null ? draft.id : idField.getValue());
    }

    private boolean showIdSuggestions() {
        return addOnSave && !editingLoadedTable && idField != null
                && shouldShowIdSuggestions(configScreen.catalogTableIds(), idField.getValue(), idField.isFocused());
    }

    private int visibleIdSuggestionRows() {
        return Math.max(1, Math.min(MAX_ID_SUGGESTION_ROWS,
                Math.max(1, (bottom() - idSuggestionY() - 4) / ID_SUGGESTION_ROW_HEIGHT)));
    }

    private int idSuggestionX() { return rightX() + 4; }
    private int idSuggestionY() { return PANEL_Y + 38; }
    private int idSuggestionW() { return rightW() - 8; }

    private boolean idFieldHit(double mouseX, double mouseY) {
        return mouseX >= rightX() + 4 && mouseX < rightX() + rightW() - 4
                && mouseY >= PANEL_Y + 18 && mouseY < PANEL_Y + 38;
    }

    private void chooseTableId(String id) {
        idField.setValue(id);
        draft.id = id;
        clearInvalidId();
        idField.setFocused(false);
        updatePreviewState();
    }

    private void updatePreviewState() {
        if (previewButton != null) previewButton.active = canPreview(idField == null ? draft.id : idField.getValue());
    }

    private void openPreview() {
        syncFields();
        if (!canPreview(draft.id)) {
            rejectInvalidId();
            return;
        }
        minecraft.setScreen(new LootPreviewScreen(this, draft.copy()));
    }

    private void confirmResetToOriginal() {
        minecraft.setScreen(new ResetLootTableScreen(this, original != null, () -> {
            String id = restorationId(original);
            if (id != null) configScreen.restoreOriginal(id);
            minecraft.setScreen(returnScreen);
        }));
    }

    private List<ItemChoice> suggestions() {
        String lowered = query.trim().toLowerCase(Locale.ROOT);
        List<ItemChoice> choices = new ArrayList<>();
        for (CustomRecipeItemBridge.SavedItem item : CustomRecipeItemBridge.customItems()) choices.add(new ItemChoice(item.entry(), item.stack, item.name, 0));
        for (ResourceLocation id : Registry.ITEM.keySet()) {
            if (Registry.ITEM.get(id) == Items.AIR) continue;
            LootEntryDefinition entry = new LootEntryDefinition(); entry.item_id = id.toString();
            ItemStack stack = new ItemStack(Registry.ITEM.get(id));
            choices.add(new ItemChoice(entry, stack, stack.getHoverName().getString(), "minecraft".equals(id.getNamespace()) ? 2 : 1));
        }
        return choices.stream().filter(choice -> lowered.isEmpty() || choice.entry.item_id.toLowerCase(Locale.ROOT).contains(lowered)
                        || choice.entry.source_reference.toLowerCase(Locale.ROOT).contains(lowered) || choice.name.toLowerCase(Locale.ROOT).contains(lowered))
                .sorted(Comparator.comparingInt((ItemChoice choice) -> choice.priority).thenComparing(choice -> choice.name.toLowerCase(Locale.ROOT)).thenComparing(choice -> choice.entry.item_id))
                .collect(java.util.stream.Collectors.toList());
    }

    static String paletteIdentifier(LootEntryDefinition entry) {
        if (entry != null && entry.source_reference != null && !entry.source_reference.trim().isEmpty()) {
            return entry.source_reference;
        }
        return entry == null || entry.item_id == null ? "" : entry.item_id;
    }

    private void chooseItem(ItemChoice choice) {
        syncFields();
        int entryCountBeforeAdd = activeEntries().size();
        activeEntries().add(choice.entry.copy());
        selectedEntry = activeEntries().size() - 1;
        entryScroll = Math.max(0, activeEntries().size() - visibleEntries());
        String updatedId = idAfterAddingItem(draft.id, entryCountBeforeAdd);
        boolean initializedId = !Objects.equals(updatedId, draft.id);
        draft.id = updatedId;
        query = "";
        restoreIdFocus = initializedId;
        restoreSearchFocus = !initializedId;
        rebuildWidgets();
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
        searchField.setValue(cleared.query());
        // setValue invokes the normal typing responder; cancel only its deferred focus request.
        restoreSearchFocus = cleared.restoreSearchFocus();
        // Deliberately do not rebuild, change focus, or touch draft/idField.
    }

    private void syncFields() {
        if (idField != null) draft.id = idField.getValue().trim();
        if (rollsField != null) {
            activePool().rolls = parse(rollsField, 1, 64);
            activePool().rolls_json = Integer.toString(activePool().rolls);
            activePool().rolls_modified = true;
            draft.rolls = draft.pools.get(0).rolls;
        }
        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            if (weightField != null) entry.weight = parse(weightField, 1, 10_000);
            if (minField != null) entry.min_count = parse(minField, 1, 99);
            if (maxField != null) entry.max_count = Math.max(entry.min_count, parse(maxField, 1, 99));
        }
    }

    private void selectPool(int direction) {
        syncFields();
        selectedPool = Math.floorMod(selectedPool + direction, draft.pools.size());
        selectedEntry = activeEntries().isEmpty() ? -1 : 0;
        entryScroll = 0;
        rebuildWidgets();
    }

    private void addPool() {
        syncFields();
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.name = "Pool " + (draft.pools.size() + 1);
        draft.pools.add(pool);
        selectedPool = draft.pools.size() - 1;
        selectedEntry = -1;
        entryScroll = 0;
        rebuildWidgets();
    }

    private void removePool() {
        if (draft.pools.size() <= 1) return;
        syncFields();
        draft.pools.remove(selectedPool);
        selectedPool = Math.min(selectedPool, draft.pools.size() - 1);
        selectedEntry = activeEntries().isEmpty() ? -1 : 0;
        entryScroll = 0;
        rebuildWidgets();
    }

    private static int parse(EditBox field, int min, int max) {
        try { return Math.max(min, Math.min(max, Integer.parseInt(field.getValue()))); }
        catch (RuntimeException ignored) { return min; }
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
        if (editingLoadedTable) draft.mode = "replace";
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
        minecraft.setScreen(returnScreen);
    }

    private void clearInvalidId() {
        invalidIdHighlight = false;
        error = "";
        if (idField != null) idField.setTextColor(ID_TEXT_COLOR);
    }

    private void rejectInvalidId() {
        invalidIdHighlight = true;
        error = new net.minecraft.util.text.TranslationTextComponent("customloottables.error.invalid_table").getString();
        if (idField != null) {
            idField.setTextColor(INVALID_ID_COLOR);
            setFocused(idField);
            idField.setFocused(true);
            String value = idField.getValue();
            idField.setCursorPosition(value.startsWith(":") ? 0 : value.length());
        }
        updatePreviewState();
    }

    @Override
    public void renderBackground(GuiGraphics context) {
        super.renderBackground(context);
        panel(context, leftX(), PANEL_Y, leftW(), panelH());
        panel(context, rightX(), PANEL_Y, rightW(), panelH());
        context.fill(leftX() + 3, searchY(), leftX() + leftW() - 3, searchY() + 20, 0xFF000000);
        context.renderOutline(leftX() + 3, searchY(), leftW() - 6, 20, 0xFFAAAAAA);
        if (backgroundMouseX >= searchClearX() && backgroundMouseX < leftX() + leftW() - 3
                && backgroundMouseY >= searchY() && backgroundMouseY < searchY() + 20) {
            context.fill(searchClearX(), searchY(), leftX() + leftW() - 3, searchY() + 20, 0x443355BB);
        }
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        LootTargetBadge.draw(context, minecraft, configScreen, configScreen.targetCompactBadgeLabel());
        context.drawCenteredString(font, title, width / 2, 10, ScreenStyle.TEXT);

        context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.item_palette"),
                leftX() + 4, PANEL_Y + 8, 0xFFEECC77);
        CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                searchClearX() + 1, searchY() + 1, 18, 18);
        List<ItemChoice> suggestions = suggestions();
        int first = Math.min(suggestionScroll, Math.max(0, suggestions.size() - visibleSuggestions()));
        int end = Math.min(suggestions.size(), first + visibleSuggestions());
        int rowRight = suggestionRowRight(suggestions.size());
        for (int i = first; i < end; i++) {
            ItemChoice choice = suggestions.get(i);
            int y = suggestionsY() + (i - first) * 20;
            boolean hovered = mouseX >= leftX() + 3 && mouseX < rowRight
                    && mouseY >= y && mouseY < y + 19;
            context.fill(leftX() + 3, y, rowRight, y + 19, hovered ? 0x66335588 : 0x44000000);
            context.renderItem(choice.stack, leftX() + 5, y + 1);
            context.drawString(font, ellipsize(paletteIdentifier(choice.entry), leftW() - 31), leftX() + 25, y + 5, ScreenStyle.TEXT);
        }
        drawSuggestionScrollbar(context, suggestions.size());

        context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.id"),
                rightX() + 4, PANEL_Y + 6, ScreenStyle.MUTED);
        context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.editor.rolls"),
                rightX() + 8, PANEL_Y + 72, ScreenStyle.MUTED);
        context.drawString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.drops", activeEntries().size()), rightX() + 4,
                gridY() - 12, 0xFF8FC7E8);

        int firstEntry = Math.min(entryScroll, maxEntryScroll());
        int limit = Math.min(activeEntries().size(), firstEntry + visibleEntries());
        for (int index = firstEntry; index < limit; index++) {
            int visibleIndex = index - firstEntry;
            int x = rightX() + 8 + (visibleIndex % gridColumns()) * SLOT;
            int y = gridY() + (visibleIndex / gridColumns()) * SLOT;
            LootEntryDefinition entry = activeEntries().get(index);
            context.fill(x, y, x + 20, y + 20, index == selectedEntry ? 0xAA335588 : 0xAA303030);
            context.renderOutline(x, y, 20, 20, index == selectedEntry ? 0xFFFFFFFF : 0xFF666666);
            ItemStack stack = CustomRecipeItemBridge.stackFor(entry);
            if (!stack.isEmpty()) context.renderItem(stack, x + 2, y + 2);
            if (!stack.isEmpty() && entry.max_count > 1) {
                context.renderItemDecorations(font, stack, x + 2, y + 2, Integer.toString(entry.max_count));
            }
            if (mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20) {
                context.renderComponentTooltip(font, fr.zazac1.customloottables.Java8.list(new net.minecraft.util.text.StringTextComponent(entry.item_id),
                        new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.item_details", entry.min_count, entry.max_count, entry.weight)), mouseX, mouseY);
            }
        }
        if (activeEntries().isEmpty()) context.drawCenteredString(font,
                ellipsize(new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.empty_hint").getString(), rightW() - 16),
                rightX() + rightW() / 2, gridY() + 12, ScreenStyle.MUTED);

        if (selectedEntry >= 0 && selectedEntry < activeEntries().size()) {
            LootEntryDefinition entry = activeEntries().get(selectedEntry);
            int y = entryControlsY();
            context.drawString(font, ellipsize(entry.item_id, rightW() - 42), rightX() + 4, y, ScreenStyle.TEXT);
            CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                    deleteEntryX(), y - 3, 18, 18);
            int fieldW = Math.max(30, (rightW() - 50) / 3);
            context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.weight"), rightX() + 4, y + 8, ScreenStyle.MUTED);
            context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.min"), rightX() + 8 + fieldW, y + 8, ScreenStyle.MUTED);
            context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.max"), rightX() + 12 + fieldW * 2, y + 8, ScreenStyle.MUTED);
        }
        if ("empty".equals(draft.mode)) context.drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.builder.empty_mode"), rightX() + rightW() / 2,
                gridY() + gridRows() * SLOT - 10, ScreenStyle.RED);
        if (!error.trim().isEmpty()) context.drawCenteredString(font, error, width / 2, height - 43, ScreenStyle.RED);
        RecipeStyleScrollBar.draw(context, entryScrollbarX(), gridY(), entryScrollbarH(),
                entryScroll, maxEntryScroll(), draggingEntryScrollbar);
        drawIdSuggestions(context, mouseX, mouseY);
    }

    private void drawIdSuggestions(GuiGraphics context, int mouseX, int mouseY) {
        if (!showIdSuggestions()) return;
        List<String> suggestions = idSuggestions();
        int visibleRows = Math.min(visibleIdSuggestionRows(), suggestions.size());
        int maxScroll = Math.max(0, suggestions.size() - visibleRows);
        idSuggestionScroll = Math.max(0, Math.min(maxScroll, idSuggestionScroll));
        int x = idSuggestionX();
        int y = idSuggestionY();
        int width = idSuggestionW();
        int height = visibleRows * ID_SUGGESTION_ROW_HEIGHT;
        boolean scrollable = maxScroll > 0;
        int rowRight = x + width - (scrollable ? RecipeStyleScrollBar.THUMB_WIDTH : 0);
        context.pose().pushPose();
        context.pose().translate(0.0F, 0.0F, 400.0F);
        context.fill(x, y, x + width, y + height, 0xFF000000);
        context.enableScissor(x + 1, y + 1, x + width - 1, y + height - 1);
        for (int row = 0; row < visibleRows; row++) {
            int index = idSuggestionScroll + row;
            int rowY = y + row * ID_SUGGESTION_ROW_HEIGHT;
            boolean hovered = mouseX >= x && mouseX < rowRight && mouseY >= rowY
                    && mouseY < rowY + ID_SUGGESTION_ROW_HEIGHT;
            if (hovered || index == idSuggestionSelection) {
                context.fill(x + 1, rowY + 1, rowRight, rowY + ID_SUGGESTION_ROW_HEIGHT,
                        hovered ? 0xFF334F70 : 0xFF24364A);
            }
            context.drawString(font, ellipsize(suggestions.get(index), Math.max(20, rowRight - x - 8)),
                    x + 4, rowY + 5, ScreenStyle.TEXT);
        }
        if (scrollable) RecipeStyleScrollBar.draw(context, x + width - RecipeStyleScrollBar.THUMB_WIDTH,
                y + 1, Math.max(8, height - 2), idSuggestionScroll, maxScroll, false);
        context.disableScissor();
        context.renderOutline(x, y, width, height, 0xFF718096);
        context.pose().popPose();
    }

    private void drawSuggestionScrollbar(GuiGraphics context, int count) {
        RecipeStyleScrollBar.draw(context, suggestionScrollbarX(), suggestionsY(), suggestionScrollbarH(),
                suggestionScroll, Math.max(0, count - visibleSuggestions()), draggingSuggestionScrollbar);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // The palette clear affordance is intentionally handled before the table-ID popup:
        // it clears only the item search and must not dismiss or refocus another field.
        if (button == 0 && mouseX >= searchClearX() && mouseX < leftX() + leftW() - 3
                && mouseY >= searchY() && mouseY < searchY() + 20) {
            clearItemSearch();
            return true;
        }
        if (button == 0 && showIdSuggestions()) {
            List<String> ids = idSuggestions();
            int visibleRows = Math.min(visibleIdSuggestionRows(), ids.size());
            int maxScroll = Math.max(0, ids.size() - visibleRows);
            int x = idSuggestionX();
            int y = idSuggestionY();
            int width = idSuggestionW();
            int height = visibleRows * ID_SUGGESTION_ROW_HEIGHT;
            int scrollbarX = x + width - RecipeStyleScrollBar.THUMB_WIDTH;
            if (maxScroll > 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, scrollbarX,
                    y + 1, Math.max(8, height - 2), maxScroll)) {
                idSuggestionScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, y + 1,
                        Math.max(8, height - 2), maxScroll);
                idSuggestionSelection = idSuggestionScroll;
                return true;
            }
            int rowRight = x + width - (maxScroll > 0 ? RecipeStyleScrollBar.THUMB_WIDTH : 0);
            if (mouseX >= x && mouseX < rowRight && mouseY >= y && mouseY < y + height) {
                int index = idSuggestionScroll + ((int) mouseY - y) / ID_SUGGESTION_ROW_HEIGHT;
                if (index >= 0 && index < ids.size()) chooseTableId(ids.get(index));
                return true;
            }
            if (!idFieldHit(mouseX, mouseY)) idField.setFocused(false);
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
                && mouseY >= entryControlsY() - 3 && mouseY < entryControlsY() + 15) {
            activeEntries().remove(selectedEntry);
            selectedEntry = Math.min(selectedEntry, activeEntries().size() - 1);
            entryScroll = Math.min(entryScroll, maxEntryScroll());
            rebuildWidgets();
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        List<ItemChoice> suggestions = suggestions();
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
            int index = entryScroll + gridRow * gridColumns() + col;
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
        draggingSuggestionScrollbar = false;
        draggingEntryScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        int direction = -(int) Math.signum(verticalAmount);
        if (showIdSuggestions()) {
            List<String> ids = idSuggestions();
            int visibleRows = Math.min(visibleIdSuggestionRows(), ids.size());
            int x = idSuggestionX();
            int y = idSuggestionY();
            int height = visibleRows * ID_SUGGESTION_ROW_HEIGHT;
            if (mouseX >= x && mouseX < x + idSuggestionW() && mouseY >= y && mouseY < y + height) {
                int max = Math.max(0, ids.size() - visibleRows);
                idSuggestionScroll = Math.max(0, Math.min(max, idSuggestionScroll + direction));
                idSuggestionSelection = Math.max(idSuggestionScroll,
                        Math.min(idSuggestionSelection, idSuggestionScroll + visibleRows - 1));
                return true;
            }
        }
        if (mouseX < rightX()) {
            int max = Math.max(0, suggestions().size() - visibleSuggestions());
            suggestionScroll = Math.max(0, Math.min(max, suggestionScroll + direction));
            return true;
        }
        entryScroll = Math.max(0, Math.min(maxEntryScroll(), entryScroll + direction * gridColumns()));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (showIdSuggestions()) {
            List<String> ids = idSuggestions();
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                idField.setFocused(false);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN) {
                int delta = keyCode == GLFW.GLFW_KEY_UP ? -1 : 1;
                idSuggestionSelection = Math.max(0, Math.min(ids.size() - 1, idSuggestionSelection + delta));
                int visibleRows = Math.min(visibleIdSuggestionRows(), ids.size());
                if (idSuggestionSelection < idSuggestionScroll) idSuggestionScroll = idSuggestionSelection;
                if (idSuggestionSelection >= idSuggestionScroll + visibleRows) {
                    idSuggestionScroll = idSuggestionSelection - visibleRows + 1;
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                chooseTableId(ids.get(Math.max(0, Math.min(ids.size() - 1, idSuggestionSelection))));
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
    private static final class ItemChoice {
        final LootEntryDefinition entry; final ItemStack stack; final String name; final int priority;
        ItemChoice(LootEntryDefinition entry, ItemStack stack, String name, int priority) { this.entry=entry; this.stack=stack.copy(); this.name=name; this.priority=priority; }
    }
}

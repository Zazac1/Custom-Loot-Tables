package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.mixin.client.ChatInputSuggestorAccessor;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.CommandSuggestionHelper;
import net.minecraft.client.gui.screen.Screen;
import fr.zazac1.customloottables.client.compat.Tooltip;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Scrollable catalogue of the condition types used by vanilla 1.21.1 loot tables. */
final class LootConditionsEditorScreen extends StyledScreen {
    private enum Preset {
        KILLED_BY_PLAYER("killed_by_player"), SURVIVES_EXPLOSION("survives_explosion"),
        RANDOM_CHANCE("random_chance"), KILLED_BY_ENTITY("killed_by_entity"),
        ENTITY_TYPE("entity_type"), DAMAGE_TAG("damage_tag"), MATCH_TOOL("match_tool"),
        TOOL_ENCHANTMENT("tool_enchantment"), ENTITY_ON_FIRE("entity_on_fire"),
        ATTACKER_ENCHANTMENT("attacker_enchantment"),
        BLOCK_STATE("block_state"), BIOME("biome"), DIMENSION("dimension"),
        STRUCTURE("structure"), ENCHANTED_CHANCE("enchanted_chance"),
        TABLE_BONUS("table_bonus"), RAW_JSON("raw_json");

        final String key;
        Preset(String key) { this.key = key; }
    }

    private static final int PAD = 12;
    private static final int TOP = 38;
    private static final int ROW_H = 30;
    private static final int CATALOGUE_ROW_H = 22;
    private final Screen returnScreen;
    private final LootPoolDefinition pool;
    private final LootEntryDefinition entry;
    private final List<JsonObject> conditions;
    private final Set<Integer> logicalSelection = new LinkedHashSet<>();
    private final String inheritedConditions;
    private Preset preset = Preset.KILLED_BY_PLAYER;
    private String chance = "100";
    private String entityType = "minecraft:skeleton";
    private String entityRole = "attacker";
    private String damageTag = "minecraft:is_lightning";
    private String toolSelector = "minecraft:shears";
    private String toolEnchantmentId = "minecraft:silk_touch";
    private String toolEnchantmentMin = "1";
    private String attackerEnchantmentId = "#minecraft:smelts_loot";
    private String attackerEnchantmentMin = "1";
    private String blockId = "minecraft:stone";
    private String blockProperty = "age";
    private String blockValue = "0";
    private String biomeId = "minecraft:plains";
    private String dimensionId = "minecraft:overworld";
    private String structureId = "#minecraft:village";
    private String rawJson = "{\"condition\":\"minecraft:killed_by_player\"}";
    private String enchantmentId = "minecraft:looting";
    private String unenchantedChance = "10";
    private String enchantedBaseChance = "12";
    private String enchantedPerLevelChance = "1";
    private String tableBonusChances = "5, 10, 25, 100";
    private int selected = -1;
    private int scroll;
    private int catalogueScroll;
    private int formPage;
    private boolean draggingCatalogueScrollbar;
    private String error = "";
    private EditBox fieldA;
    private EditBox fieldB;
    private EditBox fieldC;
    private EditBox fieldD;
    private Button roleButton;
    private final Map<EditBox, List<String>> autocompleteSources = new IdentityHashMap<>();
    private final Map<EditBox, CommandSuggestionHelper> autocompleteSuggestors = new IdentityHashMap<>();
    private static final int AUTOCOMPLETE_VISIBLE_ROWS = 6;

    static LootConditionsEditorScreen forPool(Screen returnScreen, LootPoolDefinition pool) {
        return new LootConditionsEditorScreen(returnScreen, pool, null);
    }

    static LootConditionsEditorScreen forEntry(Screen returnScreen, LootPoolDefinition pool,
                                               LootEntryDefinition entry) {
        return new LootConditionsEditorScreen(returnScreen, pool, entry);
    }

    private LootConditionsEditorScreen(Screen returnScreen, LootPoolDefinition pool, LootEntryDefinition entry) {
        super(new net.minecraft.util.text.TranslationTextComponent(entry == null
                ? "customloottables.conditions.pool_title" : "customloottables.conditions.entry_title"));
        this.returnScreen = returnScreen;
        this.pool = pool;
        this.entry = entry;
        this.conditions = parse(entry == null ? pool.conditions_json : entry.conditions_json);
        this.inheritedConditions = entry == null ? "[]" : pool.conditions_json;
        if (!conditions.isEmpty()) selected = 0;
    }

    private int leftX() { return PAD; }
    private int gap() { return 10; }
    private int leftW() { return Math.max(145, (width - PAD * 2 - gap()) * 3 / 5); }
    private int rightX() { return leftX() + leftW() + gap(); }
    private int rightW() { return width - rightX() - PAD; }
    private int bottom() { return height - 24; }
    private int listY() { return TOP + 28; }
    private int listBottom() { return bottom() - 34; }
    private int conditionListBottom() { return listBottom() - 48; }
    private int visibleRows() { return Math.max(1, (conditionListBottom() - listY()) / ROW_H); }
    private int maxScroll() { return Math.max(0, conditions.size() - visibleRows()); }
    private int catalogueVisibleRows() {
        return Math.max(1, Math.min(9, (listBottom() - listY() - 190) / CATALOGUE_ROW_H));
    }
    private int catalogueMaxScroll() { return Math.max(0, Preset.values().length - catalogueVisibleRows()); }
    private int catalogueBottom() { return listY() + catalogueVisibleRows() * CATALOGUE_ROW_H; }
    private int catalogueScrollbarX() { return rightX() + rightW() - 16; }
    private int formY() { return catalogueBottom() + 8; }
    private int visibleFormRows() { return Math.max(1, (bottom() - formY() - 50) / 34); }
    private boolean formRowVisible(int row) { return row >= formPage * visibleFormRows() && row < (formPage + 1) * visibleFormRows(); }
    private int formRowY(int row) { return formY() + Math.max(0, row - formPage * visibleFormRows()) * 34; }
    private void changeFormPage(int direction) {
        syncPresetValues();
        formPage = Math.max(0, Math.min((Math.max(1, formRows()) - 1) / visibleFormRows(), formPage + direction));
        rebuildWidgets();
    }

    @Override
    protected void init() {
        formPage = Math.min(formPage, (Math.max(1, formRows()) - 1) / visibleFormRows());
        fieldA = fieldB = fieldC = fieldD = null;
        roleButton = null;
        autocompleteSources.clear();
        autocompleteSuggestors.clear();
        switch (preset) {
            case RANDOM_CHANCE -> fieldA = decimalField(0, chance);
            case KILLED_BY_ENTITY -> fieldA = autocompleteField(0, entityType,
                    ConditionSuggestionCatalog.Kind.ENTITY);
            case ENTITY_TYPE -> {
                fieldA = autocompleteField(0, entityType, ConditionSuggestionCatalog.Kind.ENTITY);
                roleButton = Button.builder(roleText(), button -> {
                    syncPresetValues();
                    entityRole = switch (entityRole) {
                        case "attacker" -> "direct_attacker";
                        case "direct_attacker" -> "this";
                        case "this" -> "last_damage_player";
                        default -> "attacker";
                    };
                    button.setMessage(roleText());
                }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.entity_role_help")))
                         .bounds(rightX() + 6, formRowY(1) + 11, rightW() - 12, 20).build();
                addRenderableWidget(roleButton);
            }
            case DAMAGE_TAG -> fieldA = autocompleteField(0, damageTag,
                    ConditionSuggestionCatalog.Kind.DAMAGE_TAG);
            case MATCH_TOOL -> fieldA = autocompleteField(0, toolSelector,
                    ConditionSuggestionCatalog.Kind.ITEM);
            case TOOL_ENCHANTMENT -> {
                fieldA = autocompleteField(0, toolEnchantmentId, ConditionSuggestionCatalog.Kind.ENCHANTMENT);
                fieldB = textField(1, toolEnchantmentMin);
            }
            case ATTACKER_ENCHANTMENT -> {
                fieldA = autocompleteField(0, attackerEnchantmentId, ConditionSuggestionCatalog.Kind.ENCHANTMENT);
                fieldB = textField(1, attackerEnchantmentMin);
            }
            case BLOCK_STATE -> {
                fieldA = autocompleteField(0, blockId, ConditionSuggestionCatalog.Kind.BLOCK);
                fieldB = textField(1, blockProperty);
                fieldC = textField(2, blockValue);
            }
            case BIOME -> fieldA = autocompleteField(0, biomeId, ConditionSuggestionCatalog.Kind.BIOME);
            case DIMENSION -> fieldA = autocompleteField(0, dimensionId, ConditionSuggestionCatalog.Kind.DIMENSION);
            case STRUCTURE -> fieldA = autocompleteField(0, structureId, ConditionSuggestionCatalog.Kind.STRUCTURE);
            case RAW_JSON -> fieldA = textField(0, rawJson, 8192);
            case ENCHANTED_CHANCE -> {
                fieldA = autocompleteField(0, enchantmentId, ConditionSuggestionCatalog.Kind.ENCHANTMENT);
                fieldB = decimalField(1, unenchantedChance);
                fieldC = decimalField(2, enchantedBaseChance);
                fieldD = decimalField(3, enchantedPerLevelChance);
            }
            case TABLE_BONUS -> {
                fieldA = autocompleteField(0, enchantmentId, ConditionSuggestionCatalog.Kind.ENCHANTMENT);
                fieldB = textField(1, tableBonusChances);
            }
            default -> { }
        }

        if (roleButton != null) { roleButton.visible = formRowVisible(1); roleButton.active = roleButton.visible; }
        int addY = formY() + Math.min(formRows(), visibleFormRows()) * 34 + 4;
        if (formRows() > visibleFormRows()) {
            int pageY = addY;
            Button previous = Button.builder(new net.minecraft.util.text.StringTextComponent("<"), button -> changeFormPage(-1)).bounds(rightX() + 6, pageY, 24, 16).build();
            previous.active = formPage > 0; addRenderableWidget(previous);
            Button next = Button.builder(new net.minecraft.util.text.StringTextComponent(">"), button -> changeFormPage(1)).bounds(rightX() + rightW() - 30, pageY, 24, 16).build();
            next.active = (formPage + 1) * visibleFormRows() < formRows(); addRenderableWidget(next);
            addY += 20;
        }
        addRenderableWidget(Button.builder(addButtonText(), button -> addCondition())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.preset_help." + preset.key)))
                 .bounds(rightX() + 6, addY, rightW() - 12, 20).build());

        Button remove = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.remove"),
                        button -> removeSelected())
                 .bounds(leftX() + 4, listBottom() + 6, leftW() - 8, 20).build();
        remove.active = selected >= 0 && selected < conditions.size();
        addRenderableWidget(remove);

        addLogicalOperatorButtons();

        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.cancel"), button -> onClose())
                 .bounds(width / 2 - 102, bottom(), 98, 20).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.save"), button -> save())
                 .bounds(width / 2 + 4, bottom(), 98, 20).build());
    }

    private void addLogicalOperatorButtons() {
        int y = conditionListBottom() + 20;
        int gap = 3;
        int available = leftW() - 8;
        int buttonW = Math.max(36, (available - gap * 3) / 4);
        Button not = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.logic_not"),
                        button -> applyLogicalNot())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.logic_not_help")))
                 .bounds(leftX() + 4, y, buttonW, 20).build();
        Button and = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.logic_and"),
                        button -> applyLogicalGroup("minecraft:all_of"))
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.logic_and_help")))
                 .bounds(leftX() + 4 + buttonW + gap, y, buttonW, 20).build();
        Button or = Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.logic_or"),
                        button -> applyLogicalGroup("minecraft:any_of"))
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.logic_or_help")))
                 .bounds(leftX() + 4 + (buttonW + gap) * 2, y, buttonW, 20).build();
        Button ungroup = Button.builder(new net.minecraft.util.text.TranslationTextComponent(
                        "customloottables.conditions.logic_ungroup"), button -> applyLogicalUngroup())
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.logic_ungroup_help")))
                 .bounds(leftX() + 4 + (buttonW + gap) * 3, y,
                        available - (buttonW + gap) * 3, 20).build();
        not.active = logicalSelection.size() == 1;
        and.active = logicalSelection.size() >= 2;
        or.active = logicalSelection.size() >= 2;
        ungroup.active = logicalGroupIndex() >= 0;
        addRenderableWidget(not);
        addRenderableWidget(and);
        addRenderableWidget(or);
        addRenderableWidget(ungroup);
    }

    private EditBox textField(int row, String value) {
        return textField(row, value, 256);
    }

    private EditBox textField(int row, String value, int maxLength) {
        EditBox field = new EditBox(font, rightX() + 6,
                formRowY(row) + 12, rightW() - 12, 20, new net.minecraft.util.text.StringTextComponent(""));
        // Set the limit before the text: EditBox truncates immediately when
        // setText is called, so raising the limit afterwards cannot recover raw JSON.
        field.setMaxLength(maxLength);
        field .setValue(value);
        field.visible = formRowVisible(row);
        field.active = field.visible;
        addRenderableWidget(field);
        return field;
    }

    private EditBox decimalField(int row, String value) {
        EditBox field = new EditBox(font, rightX() + 6,
                formRowY(row) + 12, rightW() - 12, 20, new net.minecraft.util.text.StringTextComponent(""));
        field.setFilter(text -> text.isEmpty() || text.matches("[0-9]*[.]?[0-9]*"));
        field.setMaxLength(256);
        field.setValue(value);
        field.visible = formRowVisible(row);
        field.active = field.visible;
        addRenderableWidget(field);
        return field;
    }

    private EditBox autocompleteField(int row, String value, ConditionSuggestionCatalog.Kind kind) {
        EditBox field = textField(row, value);
        List<String> source = ConditionSuggestionCatalog.values(kind);
        autocompleteSources.put(field, source);
        AutocompleteOwnerScreen owner = new AutocompleteOwnerScreen();
        // Native chat suggestions open above owner.height - 15. Align that edge with this field.
        owner.init(minecraft, width, field.y + 15);
        CommandSuggestionHelper suggestor = new CommandSuggestionHelper(minecraft, owner, field, font,
                false, true, 0, AUTOCOMPLETE_VISIBLE_ROWS, true, 0xFF05070A);
        autocompleteSuggestors.put(field, suggestor);
        field .setResponder(ignored -> refreshAutocomplete(field));
        refreshAutocomplete(field);
        return field;
    }

    private void refreshAutocomplete(EditBox field) {
        List<String> matches = ConditionSuggestionCatalog.matches(
                autocompleteSources.getOrDefault(field, Java8.list()), field.getValue(), 100);
        CommandSuggestionHelper suggestor = autocompleteSuggestors.get(field);
        if (suggestor == null) return;
        SuggestionsBuilder builder = new SuggestionsBuilder(field.getValue(), 0);
        matches.forEach(builder::suggest);
        suggestor.setAllowSuggestions(false);
        ((ChatInputSuggestorAccessor) suggestor).customLootTables$setPendingSuggestions(builder.buildFuture());
        if (!matches.isEmpty()) suggestor.showSuggestions(false);
    }

    private EditBox focusedAutocompleteField() {
        for (EditBox field : new EditBox[]{fieldA, fieldB, fieldC, fieldD}) {
            if (field != null && field.isFocused() && autocompleteSuggestors.containsKey(field)) return field;
        }
        return null;
    }

    private static final class AutocompleteOwnerScreen extends Screen {
        private AutocompleteOwnerScreen() { super(new net.minecraft.util.text.StringTextComponent("")); }
    }

    private int formRows() {
        return switch (preset) {
            case RANDOM_CHANCE, KILLED_BY_ENTITY, DAMAGE_TAG, MATCH_TOOL, BIOME,
                    DIMENSION, STRUCTURE, RAW_JSON -> 1;
            case ENTITY_TYPE, TABLE_BONUS, TOOL_ENCHANTMENT, ATTACKER_ENCHANTMENT -> 2;
            case BLOCK_STATE -> 3;
            case ENCHANTED_CHANCE -> 4;
            default -> 0;
        };
    }

    private ITextComponent presetText(Preset value) {
        return new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.preset." + value.key);
    }

    private ITextComponent addButtonText() {
        return new net.minecraft.util.text.TranslationTextComponent(switch (preset) {
            case RAW_JSON -> hasSelected() ? "customloottables.conditions.apply_json"
                    : "customloottables.conditions.add_json";
            default -> "customloottables.conditions.add";
        });
    }

    private ITextComponent roleText() { return new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.role." + entityRole); }

    private void syncPresetValues() {
        switch (preset) {
            case RANDOM_CHANCE -> chance = text(fieldA, chance);
            case KILLED_BY_ENTITY, ENTITY_TYPE -> entityType = text(fieldA, entityType);
            case DAMAGE_TAG -> damageTag = text(fieldA, damageTag);
            case MATCH_TOOL -> toolSelector = text(fieldA, toolSelector);
            case TOOL_ENCHANTMENT -> {
                toolEnchantmentId = text(fieldA, toolEnchantmentId);
                toolEnchantmentMin = text(fieldB, toolEnchantmentMin);
            }
            case ATTACKER_ENCHANTMENT -> {
                attackerEnchantmentId = text(fieldA, attackerEnchantmentId);
                attackerEnchantmentMin = text(fieldB, attackerEnchantmentMin);
            }
            case BLOCK_STATE -> {
                blockId = text(fieldA, blockId);
                blockProperty = text(fieldB, blockProperty);
                blockValue = text(fieldC, blockValue);
            }
            case BIOME -> biomeId = text(fieldA, biomeId);
            case DIMENSION -> dimensionId = text(fieldA, dimensionId);
            case STRUCTURE -> structureId = text(fieldA, structureId);
            case RAW_JSON -> rawJson = text(fieldA, rawJson);
            case ENCHANTED_CHANCE -> {
                enchantmentId = text(fieldA, enchantmentId);
                unenchantedChance = text(fieldB, unenchantedChance);
                enchantedBaseChance = text(fieldC, enchantedBaseChance);
                enchantedPerLevelChance = text(fieldD, enchantedPerLevelChance);
            }
            case TABLE_BONUS -> {
                enchantmentId = text(fieldA, enchantmentId);
                tableBonusChances = text(fieldB, tableBonusChances);
            }
            default -> { }
        }
    }

    private static String text(EditBox field, String fallback) {
        return field == null ? fallback : field.getValue();
    }

    private void addCondition() {
        syncPresetValues();
        error = "";
        if (preset == Preset.RAW_JSON) {
            JsonObject raw = parseRawCondition(rawJson);
            if (raw == null) { error("customloottables.conditions.invalid_json"); return; }
            if (hasSelected()) conditions.set(selected, raw); else {
                conditions.add(raw);
                selected = conditions.size() - 1;
            }
            scroll = Math.max(0, Math.min(selected, Math.max(0, conditions.size() - visibleRows())));
            refreshAfterEdit();
            return;
        }

        JsonObject condition = createCondition();
        if (condition == null) return;
        conditions.add(condition);
        selected = conditions.size() - 1;
        scroll = Math.max(0, conditions.size() - visibleRows());
        refreshAfterEdit();
    }

    private void applyLogicalNot() {
        if (logicalSelection.size() != 1) return;
        int index = logicalSelection.iterator().next();
        if (index < 0 || index >= conditions.size()) return;
        conditions.set(index, toggleNot(conditions.get(index)));
        selected = index;
        logicalSelection.clear();
        refreshAfterEdit();
    }

    private void applyLogicalGroup(String operator) {
        int index = groupConditions(conditions, logicalSelection, operator);
        if (index < 0) return;
        selected = index;
        logicalSelection.clear();
        refreshAfterEdit();
    }

    private int logicalGroupIndex() {
        if (logicalSelection.size() == 1) {
            int checked = logicalSelection.iterator().next();
            if (checked >= 0 && checked < conditions.size() && isLogicalGroup(conditions.get(checked))) {
                return checked;
            }
        }
        return hasSelected() && isLogicalGroup(conditions.get(selected)) ? selected : -1;
    }

    private void applyLogicalUngroup() {
        int index = logicalGroupIndex();
        int restored = ungroupCondition(conditions, index);
        if (restored <= 0) return;
        selected = index;
        logicalSelection.clear();
        refreshAfterEdit();
    }

    static JsonObject toggleNot(JsonObject condition) {
        if (condition != null && "minecraft:inverted".equals(
                condition.has("condition") ? condition.get("condition").getAsString() : "")
                && condition.has("term") && condition.get("term").isJsonObject()) {
            return Java8.jsonCopy(condition.getAsJsonObject("term"));
        }
        JsonObject inverted = new JsonObject();
        inverted.addProperty("condition", "minecraft:inverted");
        inverted.add("term", condition == null ? new JsonObject() : Java8.jsonCopy(condition));
        return inverted;
    }

    static int groupConditions(List<JsonObject> conditions, Set<Integer> indices, String operator) {
        if (conditions == null || indices == null || indices.size() < 2
                || !("minecraft:any_of".equals(operator) || "minecraft:all_of".equals(operator))) return -1;
        List<Integer> selectedIndices = indices.stream().filter(index -> index >= 0 && index < conditions.size())
                .sorted().collect(java.util.stream.Collectors.toList());
        if (selectedIndices.size() < 2) return -1;
        JsonArray terms = new JsonArray();
        selectedIndices.forEach(index -> terms.add(Java8.jsonCopy(conditions.get(index))));
        JsonObject group = new JsonObject();
        group.addProperty("condition", operator);
        group.add("terms", terms);
        int first = selectedIndices.get(0);
        for (int cursor = selectedIndices.size() - 1; cursor >= 0; cursor--) {
            conditions.remove((int) selectedIndices.get(cursor));
        }
        conditions.add(first, group);
        return first;
    }

    private static boolean isLogicalGroup(JsonObject condition) {
        if (condition == null || !condition.has("condition") || !condition.has("terms")
                || !condition.get("terms").isJsonArray()) return false;
        String type = condition.get("condition").getAsString();
        return "minecraft:any_of".equals(type) || "minecraft:all_of".equals(type);
    }

    static int ungroupCondition(List<JsonObject> conditions, int index) {
        if (conditions == null || index < 0 || index >= conditions.size()) return 0;
        JsonObject group = conditions.get(index);
        if (!isLogicalGroup(group)) return 0;
        JsonArray terms = group.getAsJsonArray("terms");
        List<JsonObject> restored = new ArrayList<>();
        for (JsonElement term : terms) {
            if (!term.isJsonObject()) return 0;
            restored.add(Java8.jsonCopy(term.getAsJsonObject()));
        }
        if (restored.isEmpty()) return 0;
        conditions.remove(index);
        conditions.addAll(index, restored);
        return restored.size();
    }

    private JsonObject createCondition() {
        JsonObject condition = new JsonObject();
        switch (preset) {
            case KILLED_BY_PLAYER -> condition.addProperty("condition", "minecraft:killed_by_player");
            case SURVIVES_EXPLOSION -> condition.addProperty("condition", "minecraft:survives_explosion");
            case RANDOM_CHANCE -> {
                Double percent = percent(chance);
                if (percent == null) return invalid("customloottables.conditions.invalid_chance");
                condition.addProperty("condition", "minecraft:random_chance");
                condition.addProperty("chance", percent / 100.0D);
            }
            case KILLED_BY_ENTITY -> {
                if (!validSelector(entityType)) return invalid("customloottables.conditions.invalid_entity");
                condition.addProperty("condition", "minecraft:damage_source_properties");
                JsonObject predicate = new JsonObject();
                JsonObject sourceEntity = new JsonObject();
                sourceEntity.addProperty("type", entityType.trim());
                predicate.add("source_entity", sourceEntity);
                condition.add("predicate", predicate);
            }
            case ENTITY_TYPE -> {
                if (!validSelector(entityType)) return invalid("customloottables.conditions.invalid_entity");
                condition.addProperty("condition", "minecraft:entity_properties");
                condition.addProperty("entity", entityRole);
                JsonObject predicate = new JsonObject();
                predicate.addProperty("type", entityType.trim());
                condition.add("predicate", predicate);
            }
            case DAMAGE_TAG -> {
                if (!validIdentifier(damageTag)) return invalid("customloottables.conditions.invalid_damage_tag");
                condition.addProperty("condition", "minecraft:damage_source_properties");
                JsonObject predicate = new JsonObject();
                JsonArray tags = new JsonArray();
                JsonObject tag = new JsonObject();
                tag.addProperty("id", stripHash(damageTag));
                tag.addProperty("expected", true);
                tags.add(tag);
                predicate.add("tags", tags);
                condition.add("predicate", predicate);
            }
            case MATCH_TOOL -> {
                if (!validSelector(toolSelector)) return invalid("customloottables.conditions.invalid_item");
                condition.addProperty("condition", "minecraft:match_tool");
                JsonObject predicate = new JsonObject();
                predicate.addProperty("items", toolSelector.trim());
                condition.add("predicate", predicate);
            }
            case TOOL_ENCHANTMENT -> {
                Integer minimum = positiveInt(toolEnchantmentMin);
                if (!validSelector(toolEnchantmentId) || minimum == null) {
                    return invalid("customloottables.conditions.invalid_enchantment_level");
                }
                condition = toolEnchantmentCondition(toolEnchantmentId, minimum);
            }
            case ENTITY_ON_FIRE -> {
                condition.addProperty("condition", "minecraft:entity_properties");
                condition.addProperty("entity", "this");
                JsonObject flags = new JsonObject();
                flags.addProperty("is_on_fire", true);
                JsonObject predicate = new JsonObject();
                predicate.add("flags", flags);
                condition.add("predicate", predicate);
            }
            case ATTACKER_ENCHANTMENT -> {
                Integer minimum = positiveInt(attackerEnchantmentMin);
                if (!validSelector(attackerEnchantmentId) || minimum == null) {
                    return invalid("customloottables.conditions.invalid_enchantment_level");
                }
                condition = attackerEnchantmentCondition(attackerEnchantmentId, minimum);
            }
            case BLOCK_STATE -> {
                if (!validIdentifier(blockId) || blockProperty.trim().isEmpty() || blockValue.trim().isEmpty()) {
                    return invalid("customloottables.conditions.invalid_block_state");
                }
                condition.addProperty("condition", "minecraft:block_state_property");
                condition.addProperty("block", stripHash(blockId));
                JsonObject properties = new JsonObject();
                properties.addProperty(blockProperty.trim(), blockValue.trim());
                condition.add("properties", properties);
            }
            case BIOME -> {
                if (!validSelector(biomeId)) return invalid("customloottables.conditions.invalid_biome");
                condition.addProperty("condition", "customloottables:biome_location");
                condition.add("biomes", registrySelector(biomeId));
            }
            case DIMENSION -> {
                if (!validIdentifier(dimensionId)) return invalid("customloottables.conditions.invalid_dimension");
                condition.addProperty("condition", "minecraft:location_check");
                JsonObject predicate = new JsonObject();
                predicate.addProperty("dimension", stripHash(dimensionId));
                condition.add("predicate", predicate);
            }
            case STRUCTURE -> {
                if (!validSelector(structureId)) return invalid("customloottables.conditions.invalid_structure");
                condition.addProperty("condition", "customloottables:structure_area");
                condition.add("structures", registrySelector(structureId));
            }
            case ENCHANTED_CHANCE -> {
                Double unenchanted = percent(unenchantedChance);
                Double base = percent(enchantedBaseChance);
                Double perLevel = percent(enchantedPerLevelChance);
                if (!validIdentifier(enchantmentId) || unenchanted == null || base == null || perLevel == null) {
                    return invalid("customloottables.conditions.invalid_enchanted_chance");
                }
                condition.addProperty("condition", "minecraft:random_chance_with_enchanted_bonus");
                condition.addProperty("enchantment", stripHash(enchantmentId));
                condition.addProperty("unenchanted_chance", unenchanted / 100.0D);
                JsonObject enchanted = new JsonObject();
                enchanted.addProperty("type", "minecraft:linear");
                enchanted.addProperty("base", base / 100.0D);
                enchanted.addProperty("per_level_above_first", perLevel / 100.0D);
                condition.add("enchanted_chance", enchanted);
            }
            case TABLE_BONUS -> {
                JsonArray chances = chanceArray(tableBonusChances);
                if (!validIdentifier(enchantmentId) || chances == null) {
                    return invalid("customloottables.conditions.invalid_table_bonus");
                }
                condition.addProperty("condition", "minecraft:table_bonus");
                condition.addProperty("enchantment", stripHash(enchantmentId));
                condition.add("chances", chances);
            }
            default -> { return null; }
        }
        return condition;
    }

    private JsonObject invalid(String key) { error(key); return null; }
    private boolean hasSelected() { return selected >= 0 && selected < conditions.size(); }
    private void refreshAfterEdit() { scroll = Math.min(scroll, maxScroll()); error = ""; rebuildWidgets(); }
    private void error(String key) { error = new net.minecraft.util.text.TranslationTextComponent(key).getString(); }

    private static Double percent(String value) {
        try {
            double parsed = Double.parseDouble(value.trim());
            return parsed >= 0.0D && parsed <= 100.0D ? parsed : null;
        } catch (RuntimeException ignored) { return null; }
    }

    private static Integer positiveInt(String value) {
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed >= 1 ? parsed : null;
        } catch (RuntimeException ignored) { return null; }
    }

    static JsonObject toolEnchantmentCondition(String selector, int minimum) {
        JsonObject condition = new JsonObject();
        condition.addProperty("condition", "minecraft:match_tool");
        condition.add("predicate", enchantmentPredicate(selector, minimum));
        return condition;
    }

    static JsonObject attackerEnchantmentCondition(String selector, int minimum) {
        JsonObject mainhand = enchantmentPredicate(selector, minimum);
        JsonObject equipment = new JsonObject();
        equipment.add("mainhand", mainhand);
        JsonObject predicate = new JsonObject();
        predicate.add("equipment", equipment);
        JsonObject condition = new JsonObject();
        condition.addProperty("condition", "minecraft:entity_properties");
        condition.addProperty("entity", "direct_attacker");
        condition.add("predicate", predicate);
        return condition;
    }

    private static JsonObject enchantmentPredicate(String selector, int minimum) {
        JsonObject levels = new JsonObject();
        levels.addProperty("min", minimum);
        JsonObject enchantment = new JsonObject();
        enchantment.addProperty("enchantments", selector.trim());
        enchantment.add("levels", levels);
        JsonArray enchantments = new JsonArray();
        enchantments.add(enchantment);
        JsonObject components = new JsonObject();
        components.add("minecraft:enchantments", enchantments);
        JsonObject predicate = new JsonObject();
        predicate.add("predicates", components);
        return predicate;
    }

    private static JsonArray chanceArray(String text) {
        JsonArray result = new JsonArray();
        try {
            for (String part : text.split(",")) {
                Double value = percent(part);
                if (value == null) return null;
                result.add(value / 100.0D);
            }
        } catch (RuntimeException ignored) { return null; }
        return result.size() == 0 ? null : result;
    }

    private static boolean validSelector(String value) { return value != null && !value.trim().isEmpty() && validIdentifier(value); }
    private static boolean validIdentifier(String value) { return value != null && ResourceLocation.tryParse(stripHash(value)) != null; }
    private static String stripHash(String value) {
        String stripped = value == null ? "" : value.trim();
        return stripped.startsWith("#") ? stripped.substring(1) : stripped;
    }

    /** Holder-set codec: tags are single #identifiers, direct values are a list. */
    static JsonElement registrySelector(String selector) {
        String value = selector == null ? "" : selector.trim();
        if (value.startsWith("#")) return new com.google.gson.JsonPrimitive(value);
        JsonArray values = new JsonArray();
        values.add(value);
        return values;
    }

    private void removeSelected() {
        if (!hasSelected()) return;
        conditions.remove(selected);
        logicalSelection.clear();
        selected = Math.min(selected, conditions.size() - 1);
        scroll = Math.min(scroll, maxScroll());
        rebuildWidgets();
    }

    private void save() {
        String json = serialize(conditions);
        if (entry == null) { pool.conditions_json = json; pool.conditions_modified = true; }
        else { entry.conditions_json = json; entry.conditions_modified = true; }
        minecraft.setScreen(returnScreen);
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        ScreenStyle.panel(context, leftX(), TOP, leftX() + leftW(), listBottom() + 32);
        ScreenStyle.panel(context, rightX(), TOP, rightX() + rightW(), listBottom() + 32);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context .drawCenteredString(font, title, width / 2, 12, ScreenStyle.TEXT);
        context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.configured", conditions.size()),
                leftX() + 6, TOP + 8, 0xFF8FC7E8);
        context .drawString(font, ellipsize(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.catalogue").getString(), rightW() - 12),
                rightX() + 6, TOP + 8, 0xFFEECC77);

        List<ITextComponent> hoveredTooltip = renderConfiguredConditions(context, mouseX, mouseY);
        renderCatalogue(context, mouseX, mouseY);
        renderFormLabels(context);

        int infoY = formY() + formRows() * 34 + 31;
        if (infoY + 10 < listBottom()) context .drawString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.preserve_help"), rightX() + 6, infoY, ScreenStyle.MUTED);
        if (!"[]".equals(inheritedConditions.trim()) && infoY + 35 < listBottom()) {
            context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.inherited"),
                    rightX() + 6, infoY + 20, 0xFFFFCC55);
            List<String> inherited = LootConditionDescriptions.describe(inheritedConditions);
            int y = infoY + 34;
            for (String line : inherited) {
                if (line.startsWith("JSON:") || y >= listBottom() - 12) continue;
                context .drawString(font, ellipsize(line, rightW() - 12), rightX() + 6, y, ScreenStyle.MUTED);
                y += 12;
            }
        }
        if (!error.trim().isEmpty()) context .drawCenteredString(font, error,
                rightX() + rightW() / 2, listBottom() - 14, ScreenStyle.RED);
        renderAutocomplete(context, mouseX, mouseY);
        if (hoveredTooltip != null) drawWrappedTooltip(context, hoveredTooltip, mouseX, mouseY);
    }

    private void renderAutocomplete(GuiGraphics context, int mouseX, int mouseY) {
        EditBox field = focusedAutocompleteField();
        if (field == null) return;
        CommandSuggestionHelper suggestor = autocompleteSuggestors.get(field);
        if (suggestor != null) {
            // Keep the native chat popup above catalogue rows, fields, and buttons.
            suggestor.render(context.pose(), mouseX, mouseY);
        }
    }

    private List<ITextComponent> renderConfiguredConditions(GuiGraphics context, int mouseX, int mouseY) {
        List<ITextComponent> hoveredTooltip = null;
        context.enableScissor(leftX() + 2, listY(), leftX() + leftW() - 2, conditionListBottom());
        int end = Math.min(conditions.size(), scroll + visibleRows());
        for (int index = scroll; index < end; index++) {
            int y = listY() + (index - scroll) * ROW_H;
            JsonObject condition = conditions.get(index);
            boolean hovered = mouseX >= leftX() + 4 && mouseX < leftX() + leftW() - 8
                    && mouseY >= y && mouseY < y + ROW_H - 2;
            context.fill(leftX() + 4, y, leftX() + leftW() - 8, y + ROW_H - 2,
                    index == selected ? 0xAA334F78 : hovered ? 0x66335588 : 0x44000000);
            int boxX = leftX() + 8;
            int boxY = y + 8;
            if (logicalSelection.contains(index)) {
                CustomLootTableSprites.draw(context, CustomLootTableSprites.ACCEPT,
                        boxX - 2, boxY - 2, 16, 16);
            } else context .renderOutline(boxX, boxY, 11, 11, 0xFF7A8799);
            String summary = LootConditionDescriptions.summary(condition);
            context .drawString(font, ellipsize(summary, leftW() - 42), leftX() + 24, y + 5, ScreenStyle.TEXT);
            context .drawString(font, ellipsize(condition.toString(), leftW() - 42), leftX() + 24, y + 17, ScreenStyle.MUTED);
            if (hovered) hoveredTooltip = Java8.list(new net.minecraft.util.text.StringTextComponent(summary), new net.minecraft.util.text.StringTextComponent("JSON: " + condition));
        }
        context.disableScissor();
        RecipeStyleScrollBar.draw(context, leftX() + leftW() - RecipeStyleScrollBar.THUMB_WIDTH,
                listY(), conditionListBottom() - listY(), scroll, maxScroll(), false);
        context .drawString(font, ellipsize(new net.minecraft.util.text.TranslationTextComponent("customloottables.conditions.logic_title").getString(), leftW() - 12),
                leftX() + 6, conditionListBottom() + 5, 0xFFEECC77);
        return hoveredTooltip;
    }

    private void renderCatalogue(GuiGraphics context, int mouseX, int mouseY) {
        context.enableScissor(rightX() + 2, listY(), rightX() + rightW() - 2, catalogueBottom());
        int end = Math.min(Preset.values().length, catalogueScroll + catalogueVisibleRows());
        for (int index = catalogueScroll; index < end; index++) {
            Preset value = Preset.values()[index];
            int y = listY() + (index - catalogueScroll) * CATALOGUE_ROW_H;
            boolean hovered = mouseX >= rightX() + 6 && mouseX < catalogueScrollbarX()
                    && mouseY >= y && mouseY < y + CATALOGUE_ROW_H - 1;
            context.fill(rightX() + 6, y, catalogueScrollbarX(), y + CATALOGUE_ROW_H - 1,
                    value == preset ? 0xAA5A4820 : hovered ? 0x665A4820 : 0x44000000);
            context .drawString(font, ellipsize(presetText(value).getString(), rightW() - 36),
                    rightX() + 10, y + 7, value == preset ? 0xFFFFCC55 : ScreenStyle.TEXT);
        }
        context.disableScissor();
        RecipeStyleScrollBar.draw(context, catalogueScrollbarX(), listY(), catalogueBottom() - listY(),
                catalogueScroll, catalogueMaxScroll(), draggingCatalogueScrollbar);
    }

    private void renderFormLabels(GuiGraphics context) {
        switch (preset) {
            case RANDOM_CHANCE -> formLabel(context, 0, "customloottables.conditions.chance");
            case KILLED_BY_ENTITY -> formLabel(context, 0, "customloottables.conditions.killer_entity");
            case ENTITY_TYPE -> {
                formLabel(context, 0, "customloottables.conditions.entity_type");
                formLabel(context, 1, "customloottables.conditions.entity_role");
            }
            case DAMAGE_TAG -> formLabel(context, 0, "customloottables.conditions.damage_tag");
            case MATCH_TOOL -> formLabel(context, 0, "customloottables.conditions.tool_item");
            case TOOL_ENCHANTMENT -> {
                formLabel(context, 0, "customloottables.conditions.tool_enchantment");
                formLabel(context, 1, "customloottables.conditions.minimum_level");
            }
            case ATTACKER_ENCHANTMENT -> {
                formLabel(context, 0, "customloottables.conditions.attacker_enchantment");
                formLabel(context, 1, "customloottables.conditions.minimum_level");
            }
            case BLOCK_STATE -> {
                formLabel(context, 0, "customloottables.conditions.block_id");
                formLabel(context, 1, "customloottables.conditions.block_property");
                formLabel(context, 2, "customloottables.conditions.block_value");
            }
            case BIOME -> formLabel(context, 0, "customloottables.conditions.biome_id");
            case DIMENSION -> formLabel(context, 0, "customloottables.conditions.dimension_id");
            case STRUCTURE -> formLabel(context, 0, "customloottables.conditions.structure_id");
            case RAW_JSON -> formLabel(context, 0, "customloottables.conditions.raw_json");
            case ENCHANTED_CHANCE -> {
                formLabel(context, 0, "customloottables.conditions.enchantment_id");
                formLabel(context, 1, "customloottables.conditions.unenchanted_chance");
                formLabel(context, 2, "customloottables.conditions.enchanted_base_chance");
                formLabel(context, 3, "customloottables.conditions.per_level_chance");
            }
            case TABLE_BONUS -> {
                formLabel(context, 0, "customloottables.conditions.enchantment_id");
                formLabel(context, 1, "customloottables.conditions.level_chances");
            }
            default -> { }
        }
    }

    private void formLabel(GuiGraphics context, int row, String key) {
        if (!formRowVisible(row)) return;
        ITextComponent label = new net.minecraft.util.text.TranslationTextComponent(key);
        context.drawString(font, ellipsize(label.getString(), rightW() - 14), rightX() + 7, formRowY(row), ScreenStyle.MUTED);
        if (backgroundMouseX >= rightX() + 6 && backgroundMouseX < rightX() + rightW() - 6
                && backgroundMouseY >= formRowY(row) && backgroundMouseY < formRowY(row) + 11)
            drawWrappedTooltip(context, Java8.list(label), backgroundMouseX, backgroundMouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        EditBox autocompleteField = focusedAutocompleteField();
        if (autocompleteField != null && autocompleteSuggestors.get(autocompleteField)
                .mouseClicked(mouseX, mouseY, button)) return true;
        if (button == 0 && RecipeStyleScrollBar.hit(mouseX, mouseY, catalogueScrollbarX(), listY(),
                catalogueBottom() - listY(), catalogueMaxScroll())) {
            draggingCatalogueScrollbar = true;
            catalogueScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listY(),
                    catalogueBottom() - listY(), catalogueMaxScroll());
            return true;
        }
        if (button == 0 && mouseX >= rightX() + 6 && mouseX < catalogueScrollbarX()
                && mouseY >= listY() && mouseY < catalogueBottom()) {
            int index = catalogueScroll + ((int) mouseY - listY()) / CATALOGUE_ROW_H;
            if (index >= 0 && index < Preset.values().length) {
                syncPresetValues();
                Preset chosen = Preset.values()[index];
                // Choosing Manual JSON from the catalogue starts a new condition.
                // Clicking a configured condition on the left is the explicit edit path.
                if (chosen == Preset.RAW_JSON && preset != Preset.RAW_JSON) selected = -1;
                preset = chosen;
                formPage = 0;
                error = "";
                rebuildWidgets();
                return true;
            }
        }
        if (button == 0 && mouseX >= leftX() + 4 && mouseX < leftX() + leftW() - 8
                && mouseY >= listY() && mouseY < conditionListBottom()) {
            int index = scroll + ((int) mouseY - listY()) / ROW_H;
            if (index >= 0 && index < conditions.size()) {
                if (mouseX < leftX() + 23) {
                    if (!logicalSelection.add(index)) logicalSelection.remove(index);
                    rebuildWidgets();
                    return true;
                }
                selected = index;
                preset = Preset.RAW_JSON;
                rawJson = conditions.get(index).toString();
                catalogueScroll = Math.max(0, Preset.values().length - catalogueVisibleRows());
                rebuildWidgets();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        EditBox field = focusedAutocompleteField();
        if (field != null && autocompleteSuggestors.get(field).keyPressed(keyCode, scanCode, modifiers)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingCatalogueScrollbar) {
            catalogueScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listY(),
                    catalogueBottom() - listY(), catalogueMaxScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingCatalogueScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        EditBox autocompleteField = focusedAutocompleteField();
        if (autocompleteField != null && autocompleteSuggestors.get(autocompleteField)
                .mouseScrolled(amount)) return true;
        if (mouseX >= rightX() && mouseX < rightX() + rightW()
                && mouseY >= listY() && mouseY < catalogueBottom() && catalogueMaxScroll() > 0) {
            catalogueScroll = Math.max(0, Math.min(catalogueMaxScroll(),
                    catalogueScroll - (int) Math.signum(amount)));
            return true;
        }
        if (mouseX >= leftX() && mouseX < leftX() + leftW()
                && mouseY >= listY() && mouseY < conditionListBottom() && maxScroll() > 0) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(amount)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public void onClose() { minecraft.setScreen(returnScreen); }

    private String ellipsize(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        String suffix = "…";
        return font.plainSubstrByWidth(value, Math.max(1, maxWidth - font.width(suffix))) + suffix;
    }

    static List<JsonObject> parse(String json) {
        List<JsonObject> result = new ArrayList<>();
        try {
            JsonElement root = new JsonParser().parse(json == null || json.trim().isEmpty() ? "[]" : json);
            if (root.isJsonArray()) for (JsonElement element : root.getAsJsonArray()) {
                if (element.isJsonObject()) result.add(Java8.jsonCopy(element.getAsJsonObject()));
            }
        } catch (RuntimeException ignored) { }
        return result;
    }

    static String serialize(List<JsonObject> conditions) {
        JsonArray result = new JsonArray();
        conditions.forEach(condition -> result.add(Java8.jsonCopy(condition)));
        return result.toString();
    }

    static JsonObject parseRawCondition(String json) {
        try {
            JsonElement parsed = new JsonParser().parse(json == null ? "" : json.trim());
            if (!parsed.isJsonObject()) return null;
            JsonObject object = parsed.getAsJsonObject();
            return object.has("condition") && object.get("condition").isJsonPrimitive()
                    && object.get("condition").getAsJsonPrimitive().isString()
                    ? Java8.jsonCopy(object) : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}

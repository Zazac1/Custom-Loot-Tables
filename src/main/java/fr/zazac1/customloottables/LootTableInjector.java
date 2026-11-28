package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Gson;
import fr.zazac1.customloottables.mixin.LootTableBuilderAccessor;
import net.fabricmc.fabric.api.loot.v2.LootTableEvents;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.Deserializers;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.functions.SetNbtFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.LootItemBlockStatePropertyCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class LootTableInjector {
    private static final Gson LOOT_GSON = Deserializers.createLootTableSerializer().create();
    private static volatile List<String> loadedTableIds = List.of();

    public static void initialize() {
        LootTableEvents.REPLACE.register((resourceManager, lootManager, id, original, source) -> {
            LootTableDefinition definition = findReplacement(id);
            if (definition == null) return null;
            LootTable.Builder builder = LootTable.lootTable().setParamSet(contextType(definition.type));
            if (!"empty".equals(definition.mode)) addPools(builder, definition, id);
            return builder.build();
        });

        LootTableEvents.MODIFY.register((resourceManager, lootManager, id, builder, source) -> {
            LootTableDefinition definition = find(id, "append");
            if (definition != null) addPools(builder, definition, id);
        });

        LootTableEvents.ALL_LOADED.register((resourceManager, lootManager) -> {
            LootTablePreviewService.refresh(resourceManager, lootManager);
            List<String> ids = lootManager.getKeys(LootDataType.TABLE).stream()
                    .map(ResourceLocation::toString)
                    .sorted(Comparator.naturalOrder())
                    .toList();
            loadedTableIds = List.copyOf(ids);
            CustomLootTablesMod.LOGGER.info("[Custom Loot Tables] Indexed {} loaded loot tables.", ids.size());
        });
    }

    public static List<String> loadedTableIds() {
        return new ArrayList<>(loadedTableIds);
    }

    private static LootTableDefinition find(ResourceLocation id, String mode) {
        for (LootTableDefinition definition : ConfigLoader.effectiveTables(
                ConfigLoader.get(), WorldLootTableAssignments.activeWorldId())) {
            if (definition.enabled && mode.equals(definition.mode) && id.toString().equals(definition.id)) {
                return definition;
            }
        }
        return null;
    }

    private static LootTableDefinition findReplacement(ResourceLocation id) {
        for (LootTableDefinition definition : ConfigLoader.effectiveTables(
                ConfigLoader.get(), WorldLootTableAssignments.activeWorldId())) {
            if (definition.enabled && ("replace".equals(definition.mode) || "empty".equals(definition.mode))
                    && id.toString().equals(definition.id)) return definition;
        }
        return null;
    }

    static JsonObject materializePoolJson(LootPoolDefinition definition) {
        JsonObject pool;
        try {
            pool = definition.raw_json == null || definition.raw_json.isBlank()
                    ? new JsonObject() : JsonParser.parseString(definition.raw_json).getAsJsonObject().deepCopy();
        } catch (RuntimeException ignored) { pool = new JsonObject(); }
        if (definition.rolls_provider_modified) pool.add("rolls", parseJson(definition.rolls_json, definition.rolls));
        else if (definition.rolls_modified) pool.addProperty("rolls", definition.rolls);
        else if (!pool.has("rolls")) pool.add("rolls", parseJson(definition.rolls_json, definition.rolls));
        if (definition.bonus_rolls_provider_modified) {
            pool.add("bonus_rolls", parseJson(definition.bonus_rolls_json, definition.bonus_rolls));
        } else if (definition.bonus_rolls_modified) pool.addProperty("bonus_rolls", definition.bonus_rolls);
        else if (!pool.has("bonus_rolls")) {
            pool.add("bonus_rolls", parseJson(definition.bonus_rolls_json, definition.bonus_rolls));
        }
        JsonArray entries = new JsonArray();
        for (LootEntryDefinition entry : definition.entries) if (entry.enabled) entries.add(materializeEntryJson(entry));
        pool.add("entries", entries);
        if (definition.conditions_modified) replaceArray(pool, "conditions", definition.conditions_json);
        return pool;
    }

    private static JsonElement parseJson(String json, Number fallback) {
        try { return JsonParser.parseString(json); }
        catch (RuntimeException ignored) { return new com.google.gson.JsonPrimitive(fallback); }
    }

    static JsonObject materializeEntryJson(LootEntryDefinition definition) {
        JsonObject entry;
        try {
            entry = definition.raw_json == null || definition.raw_json.isBlank()
                    ? new JsonObject() : JsonParser.parseString(definition.raw_json).getAsJsonObject().deepCopy();
        } catch (RuntimeException ignored) { entry = new JsonObject(); }
        if ("empty".equals(definition.entry_type)) {
            entry.addProperty("type", "minecraft:empty");
            entry.addProperty("weight", definition.weight);
            entry.remove("name");
        } else if ("item".equals(definition.entry_type) || entry.size() == 0) {
            entry.addProperty("type", "minecraft:item");
            entry.addProperty("name", definition.item_id);
            entry.addProperty("weight", definition.weight);
            applyCustomStackData(entry, definition);
            updateCountFunction(entry, definition.min_count, definition.max_count);
            updateWeightedEnchantmentsFunction(entry, definition.enchantments,
                    definition.disable_vanilla_enchantments);
            updateExplorationMapFunction(entry, definition.map_generation);
        }
        entry.addProperty("weight", definition.weight);
        if (definition.conditions_modified) replaceArray(entry, "conditions", definition.conditions_json);
        return entry;
    }

    private static void applyCustomStackData(JsonObject entry, LootEntryDefinition definition) {
        if (definition.stack_data == null || definition.stack_data.trim().isEmpty()) return;
        net.minecraft.world.item.ItemStack stack = decodeStack(definition);
        if (stack.isEmpty() || !stack.hasTag()) return;
        JsonObject nbt = new JsonObject();
        nbt.addProperty("function", "minecraft:set_nbt");
        nbt.addProperty("tag", stack.getTag().toString());
        JsonArray functions = new JsonArray(); functions.add(nbt);
        if (entry.has("functions") && entry.get("functions").isJsonArray())
            for (JsonElement function : entry.getAsJsonArray("functions")) functions.add(function);
        entry.add("functions", functions);
    }

    private static void replaceArray(JsonObject target, String key, String json) {
        try {
            JsonElement parsed = JsonParser.parseString(json == null || json.isBlank() ? "[]" : json);
            if (!parsed.isJsonArray() || parsed.getAsJsonArray().isEmpty()) target.remove(key);
            else {
                JsonArray upgraded = new JsonArray();
                for (JsonElement element : parsed.getAsJsonArray()) {
                    upgraded.add("conditions".equals(key) ? upgradeLegacyLocationCondition(element) : element.deepCopy());
                }
                target.add(key, upgraded);
            }
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Ignoring invalid preserved {} JSON: {}", key, json);
        }
    }

    private static void updateCountFunction(JsonObject entry, int min, int max) {
        JsonArray functions = entry.has("functions") && entry.get("functions").isJsonArray()
                ? entry.getAsJsonArray("functions").deepCopy() : new JsonArray();
        int[] current = countRange(functions);
        if (current[0] == min && current[1] == max) return;
        JsonArray updated = new JsonArray();
        for (JsonElement element : functions) if (!isFunction(element, "minecraft:set_count")) updated.add(element);
        if (min != 1 || max != 1) {
            JsonObject function = new JsonObject();
            function.addProperty("function", "minecraft:set_count");
            if (min == max) function.addProperty("count", min);
            else {
                JsonObject count = new JsonObject();
                count.addProperty("type", "minecraft:uniform");
                count.addProperty("min", min);
                count.addProperty("max", max);
                function.add("count", count);
            }
            updated.add(function);
        }
        if (updated.isEmpty()) entry.remove("functions"); else entry.add("functions", updated);
    }

    private static int[] countRange(JsonArray functions) {
        int[] result = {1, 1};
        for (JsonElement element : functions) {
            if (!isFunction(element, "minecraft:set_count")) continue;
            JsonElement count = element.getAsJsonObject().get("count");
            try {
                if (count != null && count.isJsonPrimitive()) result[0] = result[1] = Math.max(0, count.getAsInt());
                else if (count != null && count.isJsonObject()) {
                    JsonObject range = count.getAsJsonObject();
                    result[0] = Math.max(0, range.has("min") ? range.get("min").getAsInt() : 1);
                    result[1] = Math.max(result[0], range.has("max") ? range.get("max").getAsInt() : result[0]);
                }
            } catch (RuntimeException ignored) { }
        }
        return result;
    }

    static void updateWeightedEnchantmentsFunction(JsonObject entry,
                                                    List<EnchantmentDefinition> enchantments,
                                                    boolean disableVanilla) {
        JsonArray functions = entry.has("functions") && entry.get("functions").isJsonArray()
                ? entry.getAsJsonArray("functions").deepCopy() : new JsonArray();
        JsonArray updated = new JsonArray();
        for (JsonElement element : functions) {
            if (!isFunction(element, "customloottables:weighted_enchantments")
                    && !(disableVanilla && isVanillaEnchantmentFunction(element))) updated.add(element);
        }
        if (enchantments != null && !enchantments.isEmpty()) {
            JsonObject function = new JsonObject();
            function.addProperty("function", "customloottables:weighted_enchantments");
            JsonArray options = new JsonArray();
            for (EnchantmentDefinition enchantment : enchantments) {
                JsonObject option = new JsonObject();
                option.addProperty("enchantment", enchantment.enchantment_id);
                option.addProperty("chance", enchantment.chance);
                JsonArray weights = new JsonArray();
                enchantment.level_weights.forEach(weights::add);
                option.add("level_weights", weights);
                options.add(option);
            }
            function.add("options", options);
            updated.add(function);
        }
        if (updated.isEmpty()) entry.remove("functions"); else entry.add("functions", updated);
    }

    static void updateExplorationMapFunction(JsonObject entry, MapGenerationDefinition map) {
        if (map == null || !map.modified) return;
        JsonArray functions = entry.has("functions") && entry.get("functions").isJsonArray()
                ? entry.getAsJsonArray("functions").deepCopy() : new JsonArray();
        JsonArray updated = new JsonArray();
        boolean inserted = false;
        for (JsonElement element : functions) {
            if (!isFunction(element, "minecraft:exploration_map")) { updated.add(element); continue; }
            if (map.enabled && !inserted) { updated.add(materializeExplorationMapFunction(map)); inserted = true; }
        }
        if (map.enabled && !inserted) updated.add(materializeExplorationMapFunction(map));
        if (updated.isEmpty()) entry.remove("functions"); else entry.add("functions", updated);
    }

    private static JsonObject materializeExplorationMapFunction(MapGenerationDefinition map) {
        JsonObject function;
        try {
            function = map.raw_json == null || map.raw_json.isBlank()
                    ? new JsonObject() : JsonParser.parseString(map.raw_json).getAsJsonObject().deepCopy();
        } catch (RuntimeException ignored) { function = new JsonObject(); }
        function.addProperty("function", "minecraft:exploration_map");
        function.addProperty("destination", map.destination);
        function.addProperty("decoration", map.decoration);
        function.addProperty("zoom", Math.max(0, Math.min(4, map.zoom)));
        function.addProperty("search_radius", Math.max(1, Math.min(256, map.search_radius)));
        function.addProperty("skip_existing_chunks", map.skip_existing_chunks);
        return function;
    }

    private static boolean isFunction(JsonElement element, String id) {
        if (!element.isJsonObject()) return false;
        JsonElement function = element.getAsJsonObject().get("function");
        return function != null && function.isJsonPrimitive() && id.equals(function.getAsString());
    }

    private static boolean isVanillaEnchantmentFunction(JsonElement element) {
        if (!element.isJsonObject()) return false;
        JsonElement function = element.getAsJsonObject().get("function");
        if (function == null || !function.isJsonPrimitive()) return false;
        return switch (function.getAsString()) {
            case "minecraft:enchant_randomly", "minecraft:enchant_with_levels", "minecraft:set_enchantments" -> true;
            default -> false;
        };
    }

    /** Upgrades the exact biome/structure location presets written before 1.2.3. */
    static JsonElement upgradeLegacyLocationCondition(JsonElement element) {
        if (element == null || !element.isJsonObject()) return element;
        JsonObject condition = element.getAsJsonObject();
        if (!"minecraft:location_check".equals(condition.has("condition")
                ? condition.get("condition").getAsString() : "")) return element;
        JsonElement predicateElement = condition.get("predicate");
        if (predicateElement == null || !predicateElement.isJsonObject()) return element;
        JsonObject predicate = predicateElement.getAsJsonObject();
        if (predicate.size() != 1) return element;
        JsonObject upgraded = new JsonObject();
        if (predicate.has("structures")) {
            upgraded.addProperty("condition", "customloottables:structure_area");
            upgraded.add("structures", predicate.get("structures").deepCopy());
            return upgraded;
        }
        if (predicate.has("biomes")) {
            upgraded.addProperty("condition", "customloottables:biome_location");
            upgraded.add("biomes", predicate.get("biomes").deepCopy());
            return upgraded;
        }
        return element;
    }

    private static void addPools(LootTable.Builder table, LootTableDefinition definition, ResourceLocation tableId) {
        for (LootPoolDefinition poolDefinition : definition.effectivePools()) {
            JsonObject json = materializePoolJson(poolDefinition);
            addMultiBlockCondition(json, definition, tableId);
            try {
                LootPool decoded = LOOT_GSON.fromJson(json, LootPool.class);
                if (decoded != null) {
                    ((LootTableBuilderAccessor) table).customLootTables$getPools().add(decoded);
                    continue;
                }
            } catch (RuntimeException error) {
                CustomLootTablesMod.LOGGER.warn(
                        "Could not decode preserved pool for {}; using the simple fallback.", tableId, error);
            }
            addSimplePool(table, poolDefinition, definition, tableId);
        }
    }

    private static void addSimplePool(LootTable.Builder table, LootPoolDefinition poolDefinition,
                                      LootTableDefinition definition, ResourceLocation tableId) {
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(ConstantValue.exactly(poolDefinition.rolls))
                .setBonusRolls(ConstantValue.exactly((float) poolDefinition.bonus_rolls));
        addMultiBlockCondition(pool, definition, tableId);
        for (LootEntryDefinition entry : poolDefinition.entries) {
            if (!entry.enabled || !"item".equals(entry.entry_type)) continue;
            ResourceLocation id = ResourceLocation.tryParse(entry.item_id);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) continue;
            Item item = BuiltInRegistries.ITEM.get(id);
            LootPoolSingletonContainer.Builder<?> itemBuilder = LootItem.lootTableItem(item).setWeight(entry.weight);
            ItemStack decoded = decodeStack(entry);
            if (!decoded.isEmpty() && decoded.hasTag()) {
                itemBuilder.apply(SetNbtFunction.setTag(decoded.getTag().copy()));
            }
            if (entry.min_count != 1 || entry.max_count != 1) {
                itemBuilder.apply(SetItemCountFunction.setCount(
                        UniformGenerator.between(entry.min_count, entry.max_count)));
            }
            pool.add(itemBuilder);
        }
        table.withPool(pool);
    }

    private static void addMultiBlockCondition(JsonObject pool, LootTableDefinition definition,
                                               ResourceLocation tableId) {
        if (!"block".equals(definition.type)) return;
        Block block = blockForLootTable(tableId);
        if (block == null) return;
        String property;
        String value;
        switch (multiBlockGuard(tableId)) {
            case LOWER_HALF -> { property = "half"; value = "lower"; }
            case BED_HEAD -> { property = "part"; value = "head"; }
            default -> { return; }
        }
        JsonArray conditions = pool.has("conditions") && pool.get("conditions").isJsonArray()
                ? pool.getAsJsonArray("conditions") : new JsonArray();
        JsonObject guard = new JsonObject();
        guard.addProperty("condition", "minecraft:block_state_property");
        guard.addProperty("block", BuiltInRegistries.BLOCK.getKey(block).toString());
        JsonObject properties = new JsonObject();
        properties.addProperty(property, value);
        guard.add("properties", properties);
        conditions.add(guard);
        pool.add("conditions", conditions);
    }

    private static ItemStack decodeStack(LootEntryDefinition entry) {
        if (entry.stack_data == null || entry.stack_data.isBlank()) return ItemStack.EMPTY;
        try {
            return ItemStack.of(TagParser.parseTag(entry.stack_data));
        } catch (Exception ignored) {
            return ItemStack.EMPTY;
        }
    }

    /**
     * Vanilla only produces block loot from one half of a two-block structure. Custom pools need the
     * same guard, otherwise breaking a door, bed or tall block evaluates the custom pool once for
     * each half and duplicates every configured drop.
     */
    private static void addMultiBlockCondition(LootPool.Builder pool, LootTableDefinition definition,
                                               ResourceLocation tableId) {
        if (!"block".equals(definition.type)) return;

        Block block = blockForLootTable(tableId);
        if (block == null) return;

        switch (multiBlockGuard(tableId)) {
            case LOWER_HALF -> pool.when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(block).setProperties(
                    StatePropertiesPredicate.Builder.properties()
                            .hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)));
            case BED_HEAD -> pool.when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(block).setProperties(
                    StatePropertiesPredicate.Builder.properties()
                            .hasProperty(BlockStateProperties.BED_PART, BedPart.HEAD)));
            case NONE -> { }
        }
    }

    /** Package-private so the porting regression suite can protect the double-drop fix. */
    static MultiBlockGuard multiBlockGuard(ResourceLocation tableId) {
        Block block = blockForLootTable(tableId);
        if (block == null) return MultiBlockGuard.NONE;
        if (block.defaultBlockState().hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return MultiBlockGuard.LOWER_HALF;
        if (block.defaultBlockState().hasProperty(BlockStateProperties.BED_PART)) return MultiBlockGuard.BED_HEAD;
        return MultiBlockGuard.NONE;
    }

    private static Block blockForLootTable(ResourceLocation tableId) {
        String path = tableId.getPath();
        if (!path.startsWith("blocks/") || path.length() == "blocks/".length()) return null;

        ResourceLocation blockId = new ResourceLocation(tableId.getNamespace(), path.substring("blocks/".length()));
        return BuiltInRegistries.BLOCK.containsKey(blockId) ? BuiltInRegistries.BLOCK.get(blockId) : null;
    }

    private static LootContextParamSet contextType(String type) {
        return switch (type) {
            case "chest" -> LootContextParamSets.CHEST;
            case "block" -> LootContextParamSets.BLOCK;
            case "entity" -> LootContextParamSets.ENTITY;
            case "fishing" -> LootContextParamSets.FISHING;
            case "gift" -> LootContextParamSets.GIFT;
            default -> LootContextParamSets.ALL_PARAMS;
        };
    }

    enum MultiBlockGuard { NONE, LOWER_HALF, BED_HEAD }

    private LootTableInjector() {}
}

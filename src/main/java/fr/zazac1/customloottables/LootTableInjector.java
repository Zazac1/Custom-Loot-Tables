package fr.zazac1.customloottables;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.advancements.criterion.StatePropertiesPredicate;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.block.Block;
import net.minecraft.state.properties.BedPart;
import net.minecraft.state.properties.BlockStateProperties;
import net.minecraft.state.properties.DoubleBlockHalf;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.LootSerializers;
import net.minecraft.loot.ItemLootEntry;
import net.minecraft.loot.StandaloneLootEntry;
import net.minecraft.loot.functions.SetCount;
import net.minecraft.loot.functions.SetNBT;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.LootParameterSet;
import net.minecraft.loot.LootParameterSets;
import net.minecraft.loot.conditions.BlockStateProperty;
import net.minecraft.loot.ConstantRange;
import net.minecraft.loot.RandomValueRange;
import net.minecraft.resources.IResourceManager;
import net.minecraft.resources.IResourceManagerReloadListener;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.LootTableLoadEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Set;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public final class LootTableInjector {
    private static final Gson LOOT_GSON = LootSerializers.createLootTableSerializer().create();
    private static final Set<String> LOADED_TABLE_IDS = ConcurrentHashMap.newKeySet();

    public static void initialize() {
        MinecraftForge.EVENT_BUS.addListener(LootTableInjector::onReloadListeners);
        MinecraftForge.EVENT_BUS.addListener(LootTableInjector::onLootTableLoad);
    }

    private static void onReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new IResourceManagerReloadListener() {
            @Override
            public void onResourceManagerReload(IResourceManager resourceManager) {
                rebuildIndex(resourceManager);
                LootTablePreviewService.refresh(resourceManager);
            }
        });
    }

    private static void onLootTableLoad(LootTableLoadEvent event) {
        ResourceLocation id = event.getName();
        LOADED_TABLE_IDS.add(id.toString());
        LootTableDefinition replacement = findReplacement(id);
        if (replacement != null) {
            event.setTable("empty".equals(replacement.mode) ? LootTable.lootTable()
                    .setParamSet(contextType(replacement.type)).build() : decodeTable(replacement, id));
        } else {
            LootTableDefinition appended = find(id, "append");
            if (appended != null) {
                for (LootPoolDefinition pool : appended.effectivePools()) {
                    LootPool decoded = decodePool(pool, appended, id);
                    event.getTable().addPool(decoded == null ? buildPool(pool, appended, id).build() : decoded);
                }
            }
        }
        RuntimeLootObservationService.registerLoadedTable(id, event.getTable());
        LootTablePreviewService.registerEffective(id, event.getTable());
    }

    public static List<String> loadedTableIds() {
        return LOADED_TABLE_IDS.stream().sorted(Comparator.naturalOrder()).collect(java.util.stream.Collectors.toList());
    }

    private static void rebuildIndex(IResourceManager resources) {
        LOADED_TABLE_IDS.clear();
        for (ResourceLocation resourceId : resources.listResources("loot_tables", name -> name.endsWith(".json"))) {
            String id = tableIdFromResource(resourceId);
            if (id != null) LOADED_TABLE_IDS.add(id);
        }
    }

    static String tableIdFromResource(ResourceLocation resourceId) {
        String path = resourceId.getPath();
        return path.startsWith("loot_tables/") && path.endsWith(".json")
                ? resourceId.getNamespace() + ":" + path.substring(12, path.length() - 5) : null;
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
        JsonObject pool = parseObject(definition.raw_json);
        if (pool == null) pool = new JsonObject();
        if (definition.rolls_provider_modified) pool.add("rolls", parseJson(definition.rolls_json, definition.rolls));
        else if (definition.rolls_modified) pool.addProperty("rolls", definition.rolls);
        else if (!pool.has("rolls")) pool.add("rolls", parseJson(definition.rolls_json, definition.rolls));
        if (definition.bonus_rolls_provider_modified) pool.add("bonus_rolls", parseJson(definition.bonus_rolls_json, definition.bonus_rolls));
        else if (definition.bonus_rolls_modified) pool.addProperty("bonus_rolls", definition.bonus_rolls);
        else if (!pool.has("bonus_rolls")) pool.add("bonus_rolls", parseJson(definition.bonus_rolls_json, definition.bonus_rolls));
        JsonArray entries = new JsonArray();
        for (LootEntryDefinition entry : definition.entries) if (entry.enabled) entries.add(materializeEntryJson(entry));
        pool.add("entries", entries);
        if (definition.conditions_modified) replaceArray(pool, "conditions", definition.conditions_json);
        return pool;
    }

    private static LootTable decodeTable(LootTableDefinition definition, ResourceLocation id) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:" + ("generic".equals(definition.type) ? "empty" : definition.type));
        JsonArray pools = new JsonArray();
        for (LootPoolDefinition pool : definition.effectivePools()) {
            JsonObject materialized = materializePoolJson(pool);
            addMultiBlockCondition(materialized, definition, id);
            pools.add(materialized);
        }
        json.add("pools", pools);
        try { return LOOT_GSON.fromJson(json, LootTable.class); }
        catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Could not decode preserved loot table {}; using simple pools", id, error);
            LootTable.Builder builder = LootTable.lootTable().setParamSet(contextType(definition.type));
            for (LootPoolDefinition pool : definition.effectivePools()) builder.withPool(buildPool(pool, definition, id));
            return builder.build();
        }
    }

    private static LootPool decodePool(LootPoolDefinition pool, LootTableDefinition table, ResourceLocation id) {
        JsonObject json = materializePoolJson(pool);
        addMultiBlockCondition(json, table, id);
        try { return LOOT_GSON.fromJson(json, LootPool.class); }
        catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Could not decode preserved pool for {}; using simple fallback", id, error);
            return null;
        }
    }

    private static JsonElement parseJson(String json, Number fallback) {
        try { return new JsonParser().parse(json); }
        catch (RuntimeException ignored) { return new com.google.gson.JsonPrimitive(fallback); }
    }

    static JsonObject materializeEntryJson(LootEntryDefinition definition) {
        JsonObject entry;
        try {
            entry = definition.raw_json == null || definition.raw_json.trim().isEmpty()
                    ? new JsonObject() : new JsonParser().parse(definition.raw_json).getAsJsonObject();
        } catch (RuntimeException ignored) { entry = new JsonObject(); }
        if ("empty".equals(definition.entry_type)) {
            entry.addProperty("type", "minecraft:empty");
            entry.addProperty("weight", definition.weight);
            entry.remove("name");
        } else if ("item".equals(definition.entry_type) || entry.size() == 0) {
            entry.addProperty("type", "minecraft:item");
            entry.addProperty("name", definition.item_id);
            entry.addProperty("weight", definition.weight);
            updateCountFunction(entry, definition.min_count, definition.max_count);
            updateWeightedEnchantmentsFunction(entry, definition.enchantments,
                    definition.disable_vanilla_enchantments);
            updateExplorationMapFunction(entry, definition.map_generation);
        }
        entry.addProperty("weight", definition.weight);
        if (definition.conditions_modified) replaceArray(entry, "conditions", definition.conditions_json);
        return entry;
    }

    private static void replaceArray(JsonObject target, String key, String json) {
        try {
            JsonElement parsed = new JsonParser().parse(json == null || json.trim().isEmpty() ? "[]" : json);
            if (!parsed.isJsonArray() || parsed.getAsJsonArray().size() == 0) target.remove(key);
            else target.add(key, parsed.getAsJsonArray());
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Ignoring invalid preserved {} JSON: {}", key, json);
        }
    }

    private static void updateCountFunction(JsonObject entry, int min, int max) {
        JsonArray functions = entry.has("functions") && entry.get("functions").isJsonArray()
                ? entry.getAsJsonArray("functions") : new JsonArray();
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
                count.addProperty("min", min);
                count.addProperty("max", max);
                function.add("count", count);
            }
            updated.add(function);
        }
        if (updated.size() == 0) entry.remove("functions"); else entry.add("functions", updated);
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
                ? entry.getAsJsonArray("functions") : new JsonArray();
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
        if (updated.size() == 0) entry.remove("functions"); else entry.add("functions", updated);
    }

    static void updateExplorationMapFunction(JsonObject entry, MapGenerationDefinition map) {
        if (map == null || !map.modified) return;
        JsonArray functions = entry.has("functions") && entry.get("functions").isJsonArray()
                ? entry.getAsJsonArray("functions") : new JsonArray();
        JsonArray updated = new JsonArray();
        boolean inserted = false;
        for (JsonElement element : functions) {
            if (!isFunction(element, "minecraft:exploration_map")) { updated.add(element); continue; }
            if (map.enabled && !inserted) { updated.add(materializeExplorationMapFunction(map)); inserted = true; }
        }
        if (map.enabled && !inserted) updated.add(materializeExplorationMapFunction(map));
        if (updated.size() == 0) entry.remove("functions"); else entry.add("functions", updated);
    }

    private static JsonObject materializeExplorationMapFunction(MapGenerationDefinition map) {
        JsonObject function;
        try {
            function = map.raw_json == null || map.raw_json.trim().isEmpty()
                    ? new JsonObject() : new JsonParser().parse(map.raw_json).getAsJsonObject();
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

    private static JsonObject parseObject(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try { return new JsonParser().parse(json).getAsJsonObject(); }
        catch (RuntimeException ignored) { return null; }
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
        guard.addProperty("block", Registry.BLOCK.getKey(block).toString());
        JsonObject properties = new JsonObject();
        properties.addProperty(property, value);
        guard.add("properties", properties);
        conditions.add(guard);
        pool.add("conditions", conditions);
    }


    private static LootPool.Builder buildPool(LootPoolDefinition poolDefinition, LootTableDefinition definition,
                                              ResourceLocation tableId) {
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(ConstantRange.exactly(poolDefinition.rolls));
        addMultiBlockCondition(pool, definition, tableId);
        for (LootEntryDefinition entry : poolDefinition.entries) {
            if (!entry.enabled || !"item".equals(entry.entry_type)) continue;
            ItemStack stack = CustomRecipeItemBridge.stackFor(entry);
            if (stack.isEmpty()) continue;
            Item item = stack.getItem();
            StandaloneLootEntry.Builder<?> itemBuilder = ItemLootEntry.lootTableItem(item).setWeight(entry.weight);
            if (stack.hasTag()) itemBuilder.apply(SetNBT.setTag(stack.getTag().copy()));
            if (entry.min_count != 1 || entry.max_count != 1) {
                itemBuilder.apply(SetCount.setCount(
                        RandomValueRange.between(entry.min_count, entry.max_count)));
            }
            pool.add(itemBuilder);
        }
        return pool;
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
            case LOWER_HALF -> pool.when(BlockStateProperty.hasBlockStateProperties(block).setProperties(
                    StatePropertiesPredicate.Builder.properties()
                            .hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)));
            case BED_HEAD -> pool.when(BlockStateProperty.hasBlockStateProperties(block).setProperties(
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
        return Registry.BLOCK.containsKey(blockId) ? Registry.BLOCK.get(blockId) : null;
    }

    private static LootParameterSet contextType(String type) {
        return switch (type) {
            case "chest" -> LootParameterSets.CHEST;
            case "block" -> LootParameterSets.BLOCK;
            case "entity" -> LootParameterSets.ENTITY;
            case "fishing" -> LootParameterSets.FISHING;
            case "gift" -> LootParameterSets.GIFT;
            default -> LootParameterSets.ALL_PARAMS;
        };
    }

    enum MultiBlockGuard { NONE, LOWER_HALF, BED_HEAD }

    private LootTableInjector() {}
}

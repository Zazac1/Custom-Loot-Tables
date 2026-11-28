package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Gson;
import fr.zazac1.customloottables.mixin.LootTableAccessor;
import fr.zazac1.customloottables.mixin.LootTableBuilderAccessor;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.Deserializers;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Set;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public final class LootTableInjector {
    private static final ThreadLocal<Boolean> DECODING_POOL = ThreadLocal.withInitial(() -> false);
    private static final Set<String> LOADED_TABLE_IDS = ConcurrentHashMap.newKeySet();

    private static final class LootGsonHolder {
        private static final Gson INSTANCE = Deserializers.createLootTableSerializer().create();
    }

    public static void initialize() {
        MinecraftForge.EVENT_BUS.addListener(LootTableInjector::onReloadListeners);
    }

    private static void onReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new ResourceManagerReloadListener() {
            @Override
            public void onResourceManagerReload(ResourceManager resourceManager) {
                rebuildIndex(resourceManager);
                LootTablePreviewService.refresh(resourceManager);
            }
        });
    }

    /** Applies once after Forge and other mods decode either a built-in or user datapack table. */
    public static LootTable applyOverrides(ResourceLocation id, LootTable original) {
        if (original == null || DECODING_POOL.get()) return original;
        try {
            LootTable result = original;
            LOADED_TABLE_IDS.add(id.toString());
            LootTableDefinition replacement = findReplacement(id);
            if (replacement != null) {
                LootTable.Builder builder = LootTable.lootTable().setParamSet(contextType(replacement.type));
                if (!"empty".equals(replacement.mode)) addPools(builder, replacement, id);
                result = builder.build();
            } else {
                LootTableDefinition appended = find(id, "append");
                if (appended != null) {
                    LootTable.Builder additions = LootTable.lootTable().setParamSet(contextType(appended.type));
                    addPools(additions, appended, id);
                    List<LootPool> addedPools = ((LootTableBuilderAccessor) additions).customLootTables$getPools();
                    LootTableAccessor accessor = (LootTableAccessor) (Object) original;
                    List<LootPool> pools = new ArrayList<>(accessor.customloottables$getPools());
                    pools.addAll(addedPools);
                    result = LootTableAccessor.customloottables$create(original.getParamSet(), pools.toArray(new LootPool[0]),
                            accessor.customloottables$getFunctions());
                }
            }
            if (result != original) {
                result.setLootTableId(id);
                result.freeze();
            }
            RuntimeLootObservationService.registerLoadedTable(id, result);
            LootTablePreviewService.registerEffective(id, result);
            return result;
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.error("Could not apply loot configuration {}; preserving the original table", id, error);
            RuntimeLootObservationService.registerLoadedTable(id, original);
            LootTablePreviewService.registerEffective(id, original);
            return original;
        }
    }

    public static List<String> loadedTableIds() {
        return LOADED_TABLE_IDS.stream().sorted(Comparator.naturalOrder()).toList();
    }

    private static void rebuildIndex(ResourceManager resources) {
        LOADED_TABLE_IDS.clear();
        resources.listResources("loot_tables", id -> id.getPath().endsWith(".json")).keySet().forEach(resourceId -> {
            String id = tableIdFromResource(resourceId);
            if (id != null) LOADED_TABLE_IDS.add(id);
        });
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
        net.minecraft.world.item.ItemStack stack = CustomRecipeItemBridge.stackFor(definition);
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
            else target.add(key, parsed.getAsJsonArray().deepCopy());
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

    private static void addPools(LootTable.Builder table, LootTableDefinition definition, ResourceLocation tableId) {
        for (LootPoolDefinition poolDefinition : definition.effectivePools()) {
            JsonObject json = materializePoolJson(poolDefinition);
            addMultiBlockCondition(json, definition, tableId);
            JsonObject wrapper = new JsonObject();
            wrapper.addProperty("type", "minecraft:" + definition.type);
            JsonArray pools = new JsonArray();
            pools.add(json);
            wrapper.add("pools", pools);
            boolean previous = DECODING_POOL.get();
            try {
                DECODING_POOL.set(true);
                LootTable decoded = net.minecraftforge.common.ForgeHooks.loadLootTable(
                        LootGsonHolder.INSTANCE, tableId, wrapper, true, null);
                List<LootPool> decodedPools = ((LootTableAccessor) (Object) decoded).customloottables$getPools();
                if (decodedPools.size() != 1) throw new IllegalStateException("Expected one preserved loot pool");
                ((LootTableBuilderAccessor) table).customLootTables$getPools().add(decodedPools.get(0));
            } finally {
                DECODING_POOL.set(previous);
            }
        }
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

    /** Package-private so the porting regression suite can protect the double-drop fix. */
    static MultiBlockGuard multiBlockGuard(ResourceLocation tableId) {
        return multiBlockGuard(tableId, id -> {
            Block block = blockForLootTable(id);
            if (block == null) return BlockShape.NONE;
            return new BlockShape(
                    block.defaultBlockState().hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF),
                    block.defaultBlockState().hasProperty(BlockStateProperties.BED_PART));
        });
    }

    static MultiBlockGuard multiBlockGuard(ResourceLocation tableId, BlockShapeLookup lookup) {
        BlockShape shape = lookup.shape(tableId);
        if (shape == null) return MultiBlockGuard.NONE;
        if (shape.doubleHalf()) return MultiBlockGuard.LOWER_HALF;
        if (shape.bedPart()) return MultiBlockGuard.BED_HEAD;
        return MultiBlockGuard.NONE;
    }

    private static Block blockForLootTable(ResourceLocation tableId) {
        String path = tableId.getPath();
        if (!path.startsWith("blocks/") || path.length() == "blocks/".length()) return null;

        ResourceLocation blockId = new ResourceLocation(tableId.getNamespace(), path.substring("blocks/".length()));
        return Registry.BLOCK.containsKey(blockId) ? Registry.BLOCK.get(blockId) : null;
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
    record BlockShape(boolean doubleHalf, boolean bedPart) {
        static final BlockShape NONE = new BlockShape(false, false);
    }
    interface BlockShapeLookup { BlockShape shape(ResourceLocation tableId); }

    private LootTableInjector() {}
}



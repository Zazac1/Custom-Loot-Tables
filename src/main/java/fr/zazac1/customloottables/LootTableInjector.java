package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.zazac1.customloottables.mixin.LootTableAccessor;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.block.Block;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.component.Component;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.condition.BlockStatePropertyLootCondition;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.loot.entry.EmptyEntry;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.entry.LeafEntry;
import net.minecraft.loot.function.SetComponentsLootFunction;
import net.minecraft.loot.function.SetCountLootFunction;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.loot.provider.number.LootNumberProvider;
import net.minecraft.loot.provider.number.LootNumberProviderTypes;
import net.minecraft.loot.provider.number.UniformLootNumberProvider;
import net.minecraft.predicate.StatePredicate;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryOps;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Applies CLT as a final overlay after every normal Fabric loot-table modifier has run. */
public final class LootTableInjector {
    private static volatile List<String> loadedTableIds = List.of();
    private static final Map<String, String> tableSources = new ConcurrentHashMap<>();

    public static void initialize() {
        // Observe only here. Applying in MODIFY would make snapshots contain CLT's own pools and
        // would duplicate them on a later reload.
        LootTableEvents.REPLACE.register((key, original, source, registries) -> {
            rememberLoadedTable(key.getValue(), source.name());
            return null;
        });
        LootTableEvents.MODIFY.register((key, builder, source, registries) ->
                rememberLoadedTable(key.getValue(), source.name()));

        LootTableEvents.ALL_LOADED.register((resourceManager, registry) -> {
            // The bootstrap reload precedes SERVER_STARTING and exposes registry owners that are
            // unsuitable for encoding. SERVER_STARTED immediately triggers the authoritative
            // world reload, at which point the server registry manager is available.
            RegistryWrapper.WrapperLookup registries = WorldLootTableAssignments.activeRegistries() == null
                    ? null : RegistryLookupSupport.full(WorldLootTableAssignments.activeRegistries());
            LootTablePreviewService.refresh(resourceManager, registry, registries, tableSources);
            if (registries != null) applyConfiguredOverlays(registry, registries);

            List<String> ids = registry.getKeys().stream().map(key -> key.getValue().toString())
                    .sorted(Comparator.naturalOrder()).toList();
            loadedTableIds = List.copyOf(ids);
            tableSources.keySet().retainAll(ids);
            CustomLootTablesMod.LOGGER.info("[Custom Loot Tables] Indexed {} effective loot tables.", ids.size());
        });
    }

    private static void rememberLoadedTable(Identifier id, String source) {
        tableSources.put(id.toString(), source == null ? "unknown" : source.toLowerCase(Locale.ROOT));
    }

    public static List<String> loadedTableIds() {
        return new ArrayList<>(loadedTableIds);
    }

    private static void applyConfiguredOverlays(Registry<LootTable> registry,
                                                RegistryWrapper.WrapperLookup registries) {
        for (LootTableDefinition definition : ConfigLoader.effectiveTables(
                ConfigLoader.get(), WorldLootTableAssignments.activeWorldId())) {
            if (!definition.enabled) continue;
            Identifier id = Identifier.tryParse(definition.id);
            if (id == null || !registry.containsId(id)) {
                CustomLootTablesMod.LOGGER.warn("Cannot apply configured loot table {} because it is not loaded.",
                        definition.id);
                continue;
            }
            LootTableAccessor accessor = (LootTableAccessor) registry.get(id);
            List<LootPool> pools = new ArrayList<>();
            if ("append".equals(definition.mode)) pools.addAll(accessor.customLootTables$getPools());
            if (!"empty".equals(definition.mode)) {
                for (LootPoolDefinition pool : definition.effectivePools()) {
                    LootPool built = buildPool(pool, definition, id, registries);
                    if (built != null) pools.add(built);
                }
            }
            accessor.customLootTables$setPools(List.copyOf(pools));
        }
    }

    private static LootPool buildPool(LootPoolDefinition poolDefinition, LootTableDefinition tableDefinition,
                                      Identifier tableId, RegistryWrapper.WrapperLookup registries) {
        if (poolDefinition.raw_json != null && !poolDefinition.raw_json.isBlank()) {
            try {
                JsonObject json = materializePoolJson(poolDefinition);
                return LootPool.CODEC.parse(RegistryOps.of(JsonOps.INSTANCE, registries), json)
                        .resultOrPartial(message -> CustomLootTablesMod.LOGGER.warn(
                                "Could not decode preserved pool for {}: {}", tableId, message))
                        .orElse(null);
            } catch (RuntimeException error) {
                CustomLootTablesMod.LOGGER.warn("Could not restore preserved pool for {}.", tableId, error);
            }
        }

        String rollsJson = poolDefinition.rolls_provider_modified
                ? poolDefinition.rolls_json
                : poolDefinition.rolls_modified ? Integer.toString(poolDefinition.rolls)
                : poolDefinition.rolls_json;
        String bonusRollsJson = poolDefinition.bonus_rolls_provider_modified
                ? poolDefinition.bonus_rolls_json
                : poolDefinition.bonus_rolls_modified ? Double.toString(poolDefinition.bonus_rolls)
                : poolDefinition.bonus_rolls_json;
        LootPool.Builder pool = LootPool.builder()
                .rolls(decodeNumberProvider(rollsJson, poolDefinition.rolls, registries))
                .bonusRolls(decodeNumberProvider(bonusRollsJson,
                        (float) poolDefinition.bonus_rolls, registries));
        addMultiBlockCondition(pool, tableDefinition, tableId);
        for (LootCondition condition : decodeConditions(poolDefinition.conditions_json, registries)) {
            pool.conditionally(() -> condition);
        }
        for (LootEntryDefinition entry : poolDefinition.entries) addSimpleEntry(pool, entry, registries);
        return pool.build();
    }

    static JsonObject materializePoolJson(LootPoolDefinition definition) {
        JsonObject pool = JsonParser.parseString(definition.raw_json).getAsJsonObject().deepCopy();
        if (definition.rolls_provider_modified) {
            pool.add("rolls", parseJson(definition.rolls_json, definition.rolls));
        } else if (definition.rolls_modified) pool.addProperty("rolls", definition.rolls);
        else if (!pool.has("rolls")) pool.add("rolls", parseJson(definition.rolls_json, definition.rolls));
        if (definition.bonus_rolls_provider_modified) {
            pool.add("bonus_rolls", parseJson(definition.bonus_rolls_json, definition.bonus_rolls));
        } else if (definition.bonus_rolls_modified) pool.addProperty("bonus_rolls", definition.bonus_rolls);
        else if (!pool.has("bonus_rolls")) {
            pool.add("bonus_rolls", parseJson(definition.bonus_rolls_json, definition.bonus_rolls));
        }

        JsonArray entries = new JsonArray();
        for (LootEntryDefinition entry : definition.entries) if (entry.enabled) {
            entries.add(materializeEntryJson(entry));
        }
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
        } catch (RuntimeException ignored) {
            entry = new JsonObject();
        }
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
        // Weight is valid for every loot-pool entry, including tags, nested tables and groups.
        entry.addProperty("weight", definition.weight);
        if (definition.conditions_modified) replaceArray(entry, "conditions", definition.conditions_json);
        return entry;
    }

    private static void applyCustomStackData(JsonObject entry, LootEntryDefinition definition) {
        if (definition.stack_data == null || definition.stack_data.isBlank()) return;
        JsonObject stack = JsonParser.parseString(definition.stack_data).getAsJsonObject();
        if (!stack.has("components")) return;
        JsonObject components = stack.getAsJsonObject("components");
        if (components.size() == 0) return;
        JsonObject custom = new JsonObject();
        custom.addProperty("function", "minecraft:set_components");
        custom.add("components", components.deepCopy());
        JsonArray functions = new JsonArray();
        functions.add(custom);
        if (entry.has("functions") && entry.get("functions").isJsonArray()) {
            for (JsonElement function : entry.getAsJsonArray("functions")) functions.add(function);
        }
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
        for (JsonElement element : functions) if (!isFunction(element, "minecraft:set_count")) {
            updated.add(element);
        }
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
                if (count != null && count.isJsonPrimitive()) {
                    result[0] = result[1] = Math.max(0, count.getAsInt());
                } else if (count != null && count.isJsonObject()) {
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
            if (!isFunction(element, "minecraft:exploration_map")) {
                updated.add(element);
                continue;
            }
            if (map.enabled && !inserted) {
                updated.add(materializeExplorationMapFunction(map));
                inserted = true;
            }
        }
        if (map.enabled && !inserted) updated.add(materializeExplorationMapFunction(map));
        if (updated.isEmpty()) entry.remove("functions"); else entry.add("functions", updated);
    }

    private static JsonObject materializeExplorationMapFunction(MapGenerationDefinition map) {
        JsonObject function;
        try {
            function = map.raw_json == null || map.raw_json.isBlank()
                    ? new JsonObject() : JsonParser.parseString(map.raw_json).getAsJsonObject().deepCopy();
        } catch (RuntimeException ignored) {
            function = new JsonObject();
        }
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
            case "minecraft:enchant_randomly", "minecraft:enchant_with_levels",
                 "minecraft:set_enchantments" -> true;
            default -> false;
        };
    }

    private static void addSimpleEntry(LootPool.Builder pool, LootEntryDefinition entry,
                                       RegistryWrapper.WrapperLookup registries) {
        if (!entry.enabled) return;
        if ("empty".equals(entry.entry_type)) {
            var emptyBuilder = EmptyEntry.builder().weight(entry.weight);
            for (LootCondition condition : decodeConditions(entry.conditions_json, registries)) {
                emptyBuilder.conditionally(() -> condition);
            }
            pool.with(emptyBuilder);
            return;
        }
        if (!"item".equals(entry.entry_type)) return;
        Identifier id = Identifier.tryParse(entry.item_id);
        if (id == null || !Registries.ITEM.containsId(id)) return;
        Item item = Registries.ITEM.get(id);
        LeafEntry.Builder<?> itemBuilder = ItemEntry.builder(item).weight(entry.weight);
        for (LootCondition condition : decodeConditions(entry.conditions_json, registries)) {
            itemBuilder.conditionally(() -> condition);
        }
        ItemStack decoded = decodeStack(entry, registries);
        if (!decoded.isEmpty()) for (Component<?> component : decoded.getComponents()) {
            applyComponent(itemBuilder, component);
        }
        if (entry.min_count != 1 || entry.max_count != 1) {
            itemBuilder.apply(SetCountLootFunction.builder(
                    UniformLootNumberProvider.create(entry.min_count, entry.max_count)));
        }
        List<WeightedEnchantmentsLootFunction.Option> options = resolveEnchantments(entry, registries);
        if (!options.isEmpty()) itemBuilder.apply(() -> new WeightedEnchantmentsLootFunction(options));
        pool.with(itemBuilder);
    }

    private static List<LootCondition> decodeConditions(String json,
                                                        RegistryWrapper.WrapperLookup registries) {
        if (json == null || json.isBlank() || "[]".equals(json.strip())) return List.of();
        List<LootCondition> result = new ArrayList<>();
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonArray()) return List.of();
            for (JsonElement element : root.getAsJsonArray()) {
                LootCondition.CODEC.parse(RegistryOps.of(JsonOps.INSTANCE, registries),
                                upgradeLegacyLocationCondition(element))
                        .resultOrPartial(message -> CustomLootTablesMod.LOGGER.warn(
                                "Could not decode loot condition: {}", message))
                        .ifPresent(result::add);
            }
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Could not decode loot conditions {}.", json, error);
        }
        return result;
    }

    /**
     * Location presets saved before 1.2.3 used vanilla's guarded location test. Upgrade the exact
     * shapes emitted by the biome and structure presets so existing configurations gain the
     * editor's direct biome check and whole-structure check.
     */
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

    private static LootNumberProvider decodeNumberProvider(String json, float fallback,
                                                           RegistryWrapper.WrapperLookup registries) {
        try {
            JsonElement element = JsonParser.parseString(json == null || json.isBlank()
                    ? Float.toString(fallback) : json);
            return LootNumberProviderTypes.CODEC.parse(RegistryOps.of(JsonOps.INSTANCE, registries), element)
                    .resultOrPartial(message -> CustomLootTablesMod.LOGGER.warn(
                            "Could not decode loot number provider: {}", message))
                    .orElseGet(() -> ConstantLootNumberProvider.create(fallback));
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Could not decode loot number provider {}.", json, error);
            return ConstantLootNumberProvider.create(fallback);
        }
    }

    private static List<WeightedEnchantmentsLootFunction.Option> resolveEnchantments(
            LootEntryDefinition entry, RegistryWrapper.WrapperLookup registries) {
        RegistryWrapper.Impl<Enchantment> wrapper = registries.getWrapperOrThrow(RegistryKeys.ENCHANTMENT);
        List<WeightedEnchantmentsLootFunction.Option> result = new ArrayList<>();
        for (EnchantmentDefinition definition : entry.enchantments) {
            Identifier id = Identifier.tryParse(definition.enchantment_id);
            if (id == null) continue;
            RegistryEntry.Reference<Enchantment> enchantment = wrapper.getOptional(
                    RegistryKey.of(RegistryKeys.ENCHANTMENT, id)).orElse(null);
            if (enchantment != null && definition.enabledLevelCount() > 0) {
                result.add(new WeightedEnchantmentsLootFunction.Option(enchantment,
                        (float) definition.chance, definition.level_weights));
            }
        }
        return result;
    }

    private static ItemStack decodeStack(LootEntryDefinition entry, RegistryWrapper.WrapperLookup registries) {
        if (entry.stack_data == null || entry.stack_data.isBlank()) return ItemStack.EMPTY;
        try {
            return ItemStack.CODEC.parse(RegistryOps.of(JsonOps.INSTANCE, registries),
                    JsonParser.parseString(entry.stack_data)).result().orElse(ItemStack.EMPTY);
        } catch (RuntimeException ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static <T> void applyComponent(LeafEntry.Builder<?> builder, Component<T> component) {
        builder.apply(SetComponentsLootFunction.builder(component.type(), component.value()));
    }

    private static void addMultiBlockCondition(LootPool.Builder pool, LootTableDefinition definition,
                                               Identifier tableId) {
        if (!"block".equals(definition.type)) return;
        Block block = blockForLootTable(tableId);
        if (block == null) return;
        switch (multiBlockGuard(tableId)) {
            case LOWER_HALF -> pool.conditionally(BlockStatePropertyLootCondition.builder(block).properties(
                    StatePredicate.Builder.create().exactMatch(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)));
            case BED_HEAD -> pool.conditionally(BlockStatePropertyLootCondition.builder(block).properties(
                    StatePredicate.Builder.create().exactMatch(Properties.BED_PART, BedPart.HEAD)));
            case NONE -> { }
        }
    }

    static MultiBlockGuard multiBlockGuard(Identifier tableId) {
        Block block = blockForLootTable(tableId);
        if (block == null) return MultiBlockGuard.NONE;
        if (block.getDefaultState().contains(Properties.DOUBLE_BLOCK_HALF)) return MultiBlockGuard.LOWER_HALF;
        if (block.getDefaultState().contains(Properties.BED_PART)) return MultiBlockGuard.BED_HEAD;
        return MultiBlockGuard.NONE;
    }

    private static Block blockForLootTable(Identifier tableId) {
        String path = tableId.getPath();
        if (!path.startsWith("blocks/") || path.length() == "blocks/".length()) return null;
        Identifier blockId = Identifier.of(tableId.getNamespace(), path.substring("blocks/".length()));
        return Registries.BLOCK.containsId(blockId) ? Registries.BLOCK.get(blockId) : null;
    }

    enum MultiBlockGuard { NONE, LOWER_HALF, BED_HEAD }

    private LootTableInjector() { }
}

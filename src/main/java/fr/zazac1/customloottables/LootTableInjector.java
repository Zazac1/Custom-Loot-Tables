package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.zazac1.customloottables.mixin.LootTableAccessor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.MatchBlock;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.UniformContainerBase;
import net.minecraft.world.level.storage.loot.functions.SetComponentsFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProvider;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.ints.UniformGenerator;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProvider;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Applies CLT as a final overlay after every normal Fabric loot-table modifier has run. */
public final class LootTableInjector {
    private static final java.util.Set<String> LOADED_TABLE_IDS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static void initialize() {
        NeoForge.EVENT_BUS.addListener(LootTableInjector::onReloadListeners);
        NeoForge.EVENT_BUS.addListener(LootTableInjector::onLootTableLoad);
    }

    private static void onReloadListeners(AddServerReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(CustomLootTablesMod.MOD_ID, "loot_preview_index"),
                new ResourceManagerReloadListener() {
                    @Override
                    public void onResourceManagerReload(ResourceManager resourceManager) {
                        rebuildLoadedTableIds(resourceManager);
                        LootTablePreviewService.refresh(resourceManager);
                    }
                });
    }

    private static void rebuildLoadedTableIds(ResourceManager resources) {
        java.util.Set<String> discovered = java.util.concurrent.ConcurrentHashMap.newKeySet();
        resources.listResources("loot_table", id -> id.getPath().endsWith(".json")).keySet().forEach(resource -> {
            String path = resource.getPath();
            String value = path.substring("loot_table/".length(), path.length() - ".json".length());
            discovered.add(Identifier.fromNamespaceAndPath(resource.getNamespace(), value).toString());
        });
        LOADED_TABLE_IDS.clear();
        LOADED_TABLE_IDS.addAll(discovered);
    }

    private static void onLootTableLoad(LootTableLoadEvent event) {
        Identifier id = event.getName();
        LOADED_TABLE_IDS.add(id.toString());
        var server = ServerLifecycleHooks.getCurrentServer();
        HolderGetter.Provider registries = server == null ? null
                : reloadRegistries(event.getRegistries(), RegistryLookupSupport.full(server.registryAccess()));
        LootTableDefinition replacement = find(id, "replace", "empty");
        if (replacement != null) {
            LootTable.Builder builder = LootTable.lootTable().setParamSet(contextType(replacement.type));
            List<LootPool> replacementPools = new ArrayList<>();
            if (!"empty".equals(replacement.mode) && registries != null) {
                for (LootPoolDefinition pool : replacement.effectivePools()) {
                    LootPool built = buildPool(pool, replacement, id, registries);
                    if (built != null) replacementPools.add(built);
                }
            }
            LootTable table = builder.build();
            ((LootTableAccessor) (Object) table).customloottables$setPools(List.copyOf(replacementPools));
            event.setTable(table);
            return;
        }
        LootTableDefinition appended = find(id, "append");
        if (appended == null || registries == null) return;
        LootTableAccessor accessor = (LootTableAccessor) (Object) event.getTable();
        List<LootPool> pools = new ArrayList<>(accessor.customloottables$getPools());
        for (LootPoolDefinition pool : appended.effectivePools()) {
            LootPool built = buildPool(pool, appended, id, registries);
            if (built != null) pools.add(built);
        }
        accessor.customloottables$setPools(List.copyOf(pools));
    }

    // Use the current reload's forward references, including loot tables. The running
    // server still exposes the previous reload while these events are dispatched.
    private static HolderGetter.Provider reloadRegistries(HolderGetter.Provider current, HolderLookup.Provider fallback) {
        return new HolderGetter.Provider() {
            @Override
            public <T> java.util.Optional<? extends HolderGetter<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                var result = current.lookup(key);
                return result.isPresent() ? result : fallback.lookup(key);
            }
        };
    }

    private static RegistryOps<JsonElement> registryOps(HolderGetter.Provider registries) {
        return RegistryOps.create(JsonOps.INSTANCE, new RegistryOps.RegistryInfoLookup() {
            @Override
            public <T> java.util.Optional<HolderGetter<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                return registries.lookup(key).map(value -> value);
            }
        });
    }

    private static LootTableDefinition find(Identifier id, String... modes) {
        for (LootTableDefinition definition : ConfigLoader.effectiveTables(
                ConfigLoader.get(), WorldLootTableAssignments.activeWorldId())) {
            if (!definition.enabled || !id.toString().equals(definition.id)) continue;
            for (String mode : modes) if (mode.equals(definition.mode)) return definition;
        }
        return null;
    }

    private static ContextKeySet contextType(String type) {
        return switch (type) {
            case "chest" -> LootContextParamSets.CHEST;
            case "block" -> LootContextParamSets.BLOCK;
            case "entity" -> LootContextParamSets.ENTITY;
            case "fishing" -> LootContextParamSets.FISHING;
            case "gift" -> LootContextParamSets.GIFT;
            default -> LootContextParamSets.ALL_PARAMS;
        };
    }

    public static List<String> loadedTableIds() {
        return LOADED_TABLE_IDS.stream().sorted(Comparator.naturalOrder()).toList();
    }

    private static LootPool buildPool(LootPoolDefinition poolDefinition, LootTableDefinition tableDefinition,
                                      Identifier tableId, HolderGetter.Provider registries) {
        if (poolDefinition.raw_json != null && !poolDefinition.raw_json.isBlank()) {
            try {
                JsonObject json = materializePoolJson(poolDefinition);
                return LootPool.CODEC.parse(registryOps(registries), LootJsonCompatibility.runtime(json))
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
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(decodeIntProvider(rollsJson, poolDefinition.rolls, registries))
                .setBonusRolls(decodeFloatProvider(bonusRollsJson,
                        (float) poolDefinition.bonus_rolls, registries));
        addMultiBlockCondition(pool, tableDefinition, tableId);
        for (LootItemCondition condition : decodeConditions(poolDefinition.conditions_json, registries)) {
            pool.when(Holder.direct(condition));
        }
        for (LootEntryDefinition entry : poolDefinition.entries) addSimpleEntry(pool, entry, registries);
        return pool.build();
    }

    static JsonObject materializePoolJson(LootPoolDefinition definition) {
        JsonObject pool = LootJsonCompatibility.editor(JsonParser.parseString(definition.raw_json)).getAsJsonObject();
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
                    ? new JsonObject() : LootJsonCompatibility.editor(JsonParser.parseString(definition.raw_json)).getAsJsonObject();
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
                                       HolderGetter.Provider registries) {
        if (!entry.enabled) return;
        if ("empty".equals(entry.entry_type)) {
            var emptyBuilder = EmptyLootItem.emptyItem().setWeight(entry.weight);
            for (LootItemCondition condition : decodeConditions(entry.conditions_json, registries)) {
                emptyBuilder.when(Holder.direct(condition));
            }
            pool.add(emptyBuilder);
            return;
        }
        if (!"item".equals(entry.entry_type)) return;
        Identifier id = Identifier.tryParse(entry.item_id);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return;
        Item item = BuiltInRegistries.ITEM.getValue(id);
        UniformContainerBase.Builder<?> itemBuilder = LootItem.lootTableItem(item).setWeight(entry.weight);
        for (LootItemCondition condition : decodeConditions(entry.conditions_json, registries)) {
            itemBuilder.when(Holder.direct(condition));
        }
        ItemStack decoded = decodeStack(entry, registries);
        if (!decoded.isEmpty()) for (TypedDataComponent<?> component : decoded.getComponents()) {
            applyComponent(itemBuilder, component);
        }
        if (entry.min_count != 1 || entry.max_count != 1) {
            UniformGenerator count = new UniformGenerator(
                    Holder.direct(new ConstantValue(entry.min_count)),
                    Holder.direct(new ConstantValue(entry.max_count)));
            itemBuilder.apply(Holder.direct(SetItemCountFunction.setCount(Holder.direct(count)).build()));
        }
        List<WeightedEnchantmentsLootFunction.Option> options = resolveEnchantments(entry, registries);
        if (!options.isEmpty()) itemBuilder.apply(Holder.direct(new WeightedEnchantmentsLootFunction(options)));
        pool.add(itemBuilder);
    }

    private static List<LootItemCondition> decodeConditions(String json,
                                                        HolderGetter.Provider registries) {
        if (json == null || json.isBlank() || "[]".equals(json.strip())) return List.of();
        List<LootItemCondition> result = new ArrayList<>();
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonArray()) return List.of();
            for (JsonElement element : root.getAsJsonArray()) {
                LootItemCondition.DIRECT_CODEC.parse(registryOps(registries),
                                LootJsonCompatibility.condition(upgradeLegacyLocationCondition(element)))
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

    private static Holder<ContextIntProvider> decodeIntProvider(String json, int fallback,
                                                                HolderGetter.Provider registries) {
        try {
            JsonElement element = JsonParser.parseString(json == null || json.isBlank()
                    ? Integer.toString(fallback) : json);
            return ContextIntProviders.CODEC.parse(registryOps(registries), element)
                    .resultOrPartial(message -> CustomLootTablesMod.LOGGER.warn(
                            "Could not decode integer loot number provider: {}", message))
                    .orElseGet(() -> ContextIntProviders.exactly(fallback));
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Could not decode integer loot number provider {}.", json, error);
            return ContextIntProviders.exactly(fallback);
        }
    }

    private static Holder<ContextFloatProvider> decodeFloatProvider(String json, float fallback,
                                                                    HolderGetter.Provider registries) {
        try {
            JsonElement element = JsonParser.parseString(json == null || json.isBlank()
                    ? Float.toString(fallback) : json);
            return ContextFloatProviders.CODEC.parse(registryOps(registries), element)
                    .resultOrPartial(message -> CustomLootTablesMod.LOGGER.warn(
                            "Could not decode floating loot number provider: {}", message))
                    .orElseGet(() -> ContextFloatProviders.exactly(fallback));
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Could not decode floating loot number provider {}.", json, error);
            return ContextFloatProviders.exactly(fallback);
        }
    }

    private static List<WeightedEnchantmentsLootFunction.Option> resolveEnchantments(
            LootEntryDefinition entry, HolderGetter.Provider registries) {
        HolderGetter<Enchantment> wrapper = registries.lookupOrThrow(Registries.ENCHANTMENT);
        List<WeightedEnchantmentsLootFunction.Option> result = new ArrayList<>();
        for (EnchantmentDefinition definition : entry.enchantments) {
            Identifier id = Identifier.tryParse(definition.enchantment_id);
            if (id == null) continue;
            Holder.Reference<Enchantment> enchantment = wrapper.get(
                    ResourceKey.create(Registries.ENCHANTMENT, id)).orElse(null);
            if (enchantment != null && definition.enabledLevelCount() > 0) {
                result.add(new WeightedEnchantmentsLootFunction.Option(enchantment,
                        (float) definition.chance, definition.level_weights));
            }
        }
        return result;
    }

    private static ItemStack decodeStack(LootEntryDefinition entry, HolderGetter.Provider registries) {
        if (entry.stack_data == null || entry.stack_data.isBlank()) return ItemStack.EMPTY;
        try {
            return ItemStack.CODEC.parse(registryOps(registries),
                    JsonParser.parseString(entry.stack_data)).result().orElse(ItemStack.EMPTY);
        } catch (RuntimeException ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static <T> void applyComponent(UniformContainerBase.Builder<?> builder,
                                           TypedDataComponent<T> component) {
        builder.apply(Holder.direct(SetComponentsFunction.setComponent(component.type(), component.value()).build()));
    }

    private static void addMultiBlockCondition(LootPool.Builder pool, LootTableDefinition definition,
                                               Identifier tableId) {
        if (!"block".equals(definition.type)) return;
        Block block = blockForLootTable(tableId);
        if (block == null) return;
        switch (multiBlockGuard(tableId)) {
            case LOWER_HALF -> pool.when(Holder.direct(MatchBlock.blockMatches(
                    BuiltInRegistries.BLOCK, block, StatePropertiesPredicate.Builder.properties()
                            .hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)).build()));
            case BED_HEAD -> pool.when(Holder.direct(MatchBlock.blockMatches(
                    BuiltInRegistries.BLOCK, block, StatePropertiesPredicate.Builder.properties()
                            .hasProperty(BlockStateProperties.BED_PART, BedPart.HEAD)).build()));
            case NONE -> { }
        }
    }

    static MultiBlockGuard multiBlockGuard(Identifier tableId) {
        Block block = blockForLootTable(tableId);
        if (block == null) return MultiBlockGuard.NONE;
        if (block.defaultBlockState().hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return MultiBlockGuard.LOWER_HALF;
        if (block.defaultBlockState().hasProperty(BlockStateProperties.BED_PART)) return MultiBlockGuard.BED_HEAD;
        return MultiBlockGuard.NONE;
    }

    /** Runtime companion to the pool predicate, required by Minecraft 26.3's two-state removal. */
    static boolean shouldSuppressMultiBlockDrops(BlockState state) {
        if (state == null) return false;
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER;
        }
        if (state.hasProperty(BlockStateProperties.BED_PART)) {
            return state.getValue(BlockStateProperties.BED_PART) != BedPart.HEAD;
        }
        return false;
    }

    private static Block blockForLootTable(Identifier tableId) {
        String path = tableId.getPath();
        if (!path.startsWith("blocks/") || path.length() == "blocks/".length()) return null;
        Identifier blockId = Identifier.fromNamespaceAndPath(
                tableId.getNamespace(), path.substring("blocks/".length()));
        return BuiltInRegistries.BLOCK.containsKey(blockId) ? BuiltInRegistries.BLOCK.getValue(blockId) : null;
    }

    enum MultiBlockGuard { NONE, LOWER_HALF, BED_HEAD }

    private LootTableInjector() { }
}

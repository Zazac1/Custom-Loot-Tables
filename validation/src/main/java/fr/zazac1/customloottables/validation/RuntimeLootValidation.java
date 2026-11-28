package fr.zazac1.customloottables.validation;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.EnchantmentDefinition;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.ModConfig;
import fr.zazac1.customloottables.WorldLootTableAssignments;

import net.minecraft.util.registry.Registry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.ResourceLocation;

import net.minecraft.server.MinecraftServer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.loot.LootContext;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.LootParameterSets;
import net.minecraft.loot.LootParameters;
import net.minecraft.util.math.vector.Vector3d;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/** End-to-end checks that exercise the live resource reload and loot runtime. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = "customloottables")
public final class RuntimeLootValidation {
    private static final String NAMESPACE = "customloottables_test";

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void started(net.minecraftforge.fml.event.server.FMLServerStartedEvent event) {
        if (!Boolean.getBoolean("customloottables.runtimeValidation")) return;
        MinecraftServer server = event.getServer();
        server.execute(() -> {
            try {
                seedRuntimeConfiguration();
                reload(server).whenCompleteAsync((unused, error) -> {
                    try {
                        if (error != null) throw new AssertionError("Configured reload failed", error);
                        assertConfiguredLoot(server, server);
                        assertPortablePredicates(server);
                        assertExplorationMapAndProviders(server);
                        assertMultiBlockGuards(server);
                        saveConfiguration(new ModConfig());
                        reload(server).whenCompleteAsync((ignored, restoreError) -> {
                            try {
                                if (restoreError != null) throw new AssertionError("Restoration reload failed", restoreError);
                                assertOriginalLootRestored(server, server);
                                System.out.println("CLT_RUNTIME_VALIDATION_PASS: 13 configured tables and restoration");
                            } catch (Throwable failure) { failure.printStackTrace(); }
                            finally { server.halt(false); }
                        }, server);
                    } catch (Throwable failure) { failure.printStackTrace(); server.halt(false); }
                }, server);
            } catch (Throwable failure) { failure.printStackTrace(); server.halt(false); }
        });
    }

    private static void seedRuntimeConfiguration() {
        ModConfig config = new ModConfig();
        var world = config.getOrCreateWorldConfig(
                WorldLootTableAssignments.activeWorldId(), WorldLootTableAssignments.activeWorldName());

        LootTableDefinition append = table("append_target", "append", true);
        append.pools.add(pool(entry(Items.DIAMOND, 2, "[]")));
        append.pools.add(pool(entry(Items.GOLD_INGOT, 1,
                "[{\"condition\":\"customloottables:biome_location\",\"biomes\":\"minecraft:plains\"}]")));
        append.pools.add(pool(entry(Items.EMERALD, 1,
                "[{\"condition\":\"minecraft:random_chance\",\"chance\":0.0}]")));
        append.pools.add(pool(entry(Items.IRON_INGOT, 1,
                "[{\"condition\":\"minecraft:location_check\",\"predicate\":{\"dimension\":\"minecraft:the_nether\"}}]")));
        append.pools.add(pool(entry(Items.REDSTONE, 1,
                "[{\"condition\":\"customloottables:structure_area\",\"structures\":\"#minecraft:village\"}]")));
        world.loot_tables.add(append);

        LootTableDefinition replace = table("replace_target", "replace", true);
        replace.pools.add(pool(entry(Items.EMERALD, 3, "[]")));
        world.loot_tables.add(replace);

        world.loot_tables.add(table("empty_target", "empty", true));

        LootTableDefinition disabled = table("disabled_target", "replace", false);
        disabled.pools.add(pool(entry(Items.DIAMOND, 1, "[]")));
        world.loot_tables.add(disabled);

        LootTableDefinition range = table("range_target", "replace", true);
        LootEntryDefinition rangedIron = entry(Items.IRON_INGOT, 1, "[]");
        rangedIron.min_count = 2;
        rangedIron.max_count = 4;
        range.pools.add(pool(rangedIron));
        world.loot_tables.add(range);

        LootTableDefinition disabledEntry = table("disabled_entry_target", "replace", true);
        LootEntryDefinition ignoredDiamond = entry(Items.DIAMOND, 64, "[]");
        ignoredDiamond.enabled = false;
        LootPoolDefinition enabledOnlyPool = pool(ignoredDiamond);
        enabledOnlyPool.entries.add(entry(Items.EMERALD, 2, "[]"));
        disabledEntry.pools.add(enabledOnlyPool);
        world.loot_tables.add(disabledEntry);

        LootTableDefinition emptyEntry = table("empty_entry_target", "replace", true);
        LootEntryDefinition empty = entry(Items.AIR, 1, "[]");
        empty.entry_type = "empty";
        empty.item_id = "minecraft:empty";
        emptyEntry.pools.add(pool(empty));
        world.loot_tables.add(emptyEntry);

        LootTableDefinition poolCondition = table("pool_condition_target", "replace", true);
        LootPoolDefinition rejectedPool = pool(entry(Items.LAPIS_LAZULI, 3, "[]"));
        rejectedPool.conditions_json = "[{\"condition\":\"minecraft:random_chance\",\"chance\":0.0}]";
        rejectedPool.conditions_modified = true;
        poolCondition.pools.add(rejectedPool);
        world.loot_tables.add(poolCondition);

        LootTableDefinition poolFunction = table("pool_function_target", "replace", true);
        LootPoolDefinition countedPool = pool(entry(Items.REDSTONE, 1, "[]"));
        countedPool.raw_json = "{\"rolls\":1,\"entries\":[],\"functions\":["
                + "{\"function\":\"minecraft:set_count\",\"count\":4}]}";
        poolFunction.pools.add(countedPool);
        world.loot_tables.add(poolFunction);

        LootTableDefinition enchanted = table("enchantment_target", "replace", true);
        LootEntryDefinition sword = entry(Items.DIAMOND_SWORD, 1, "[]");
        EnchantmentDefinition sharpness = new EnchantmentDefinition();
        sharpness.enchantment_id = "minecraft:sharpness";
        sharpness.chance = 100.0D;
        sharpness.level_weights = Java8.list(0, 0, 1);
        sword.enchantments.add(sharpness);
        enchanted.pools.add(pool(sword));
        world.loot_tables.add(enchanted);

        LootTableDefinition nested = table("nested_target", "replace", true);
        LootEntryDefinition nestedReference = entry(Items.AIR, 1, "[]");
        nestedReference.entry_type = "loot_table";
        nestedReference.item_id = "";
        nestedReference.raw_json = "{\"type\":\"minecraft:loot_table\","
                + "\"name\":\"customloottables_test:nested_source\"}";
        LootPoolDefinition nestedPool = pool(nestedReference);
        nestedPool.raw_json = "{\"rolls\":1,\"entries\":[]}";
        nested.pools.add(nestedPool);
        world.loot_tables.add(nested);

        LootTableDefinition customStack = table("custom_stack_target", "replace", true);
        LootEntryDefinition customSword = entry(Items.DIAMOND_SWORD, 1, "[]");
        customSword.stack_data = "{id:\"minecraft:diamond_sword\",Count:1b,tag:{Damage:7,display:{Name:'{\"text\":\"Custom Sword\"}'},Enchantments:[{id:\"minecraft:unbreaking\",lvl:2s}],CustomLootTest:{marker:9}}}";
        EnchantmentDefinition customSharpness = new EnchantmentDefinition(); customSharpness.enchantment_id = "minecraft:sharpness";
        customSharpness.chance = 100.0; customSharpness.level_weights = new java.util.ArrayList<>(java.util.Arrays.asList(0,0,1));
        customSword.enchantments.add(customSharpness); customStack.pools.add(pool(customSword)); world.loot_tables.add(customStack);
        LootTableDefinition vanilla = table("vanilla", "append", true);
        vanilla.id = "minecraft:chests/spawn_bonus_chest";
        vanilla.pools.add(pool(entry(Items.DIAMOND, 2, "[]"))); world.loot_tables.add(vanilla);
        saveConfiguration(config);
    }

    private static void saveConfiguration(ModConfig config) {
        ConfigLoader.PreparedSave prepared = ConfigLoader.prepareForSave(config);
        if (!ConfigLoader.savePrepared(prepared)) {
            throw new AssertionError("Could not save the isolated GameTest configuration: "
                    + String.join("; ", prepared.problems()));
        }
    }

    private static LootTableDefinition table(String path, String mode, boolean enabled) {
        LootTableDefinition table = new LootTableDefinition();
        table.id = NAMESPACE + ":" + path;
        table.mode = mode;
        table.type = "chest";
        table.enabled = enabled;
        return table;
    }

    private static LootPoolDefinition pool(LootEntryDefinition entry) {
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.name = "GameTest pool";
        pool.rolls = 1;
        pool.rolls_json = "1";
        pool.entries.add(entry);
        return pool;
    }

    private static LootEntryDefinition entry(Item item, int count, String conditions) {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = Registry.ITEM.getKey(item).toString();
        entry.min_count = count;
        entry.max_count = count;
        entry.conditions_json = conditions;
        entry.conditions_modified = true;
        return entry;
    }

    private static CompletableFuture<Void> reload(MinecraftServer server) {
        return server.reloadResources(server.getPackRepository().getSelectedIds());
    }

    private static void assertConfiguredLoot(MinecraftServer helper, MinecraftServer server) {
        BlockPos origin = new BlockPos(0, 64, 0);
        assertLoot(helper, count(generate(server, "minecraft:chests/spawn_bonus_chest", origin), Items.DIAMOND) == 2,
                "Vanilla tables must receive the same final append as user datapacks");
        List<ItemStack> append = generate(server, "append_target", origin);
        assertLoot(helper, count(append, Items.DIRT) == 1, "Append must preserve the original pool");
        assertLoot(helper, count(append, Items.DIAMOND) == 2, "Append must add the configured count");
        assertLoot(helper, count(append, Items.GOLD_INGOT) == 1,
                "The custom biome condition must pass in the GameTest plains biome");
        assertLoot(helper, count(append, Items.EMERALD) == 0, "A zero random chance must reject the entry");
        assertLoot(helper, count(append, Items.IRON_INGOT) == 0,
                "A Nether dimension condition must reject an Overworld origin");
        assertLoot(helper, count(append, Items.REDSTONE) == 0,
                "The structure-area condition must reject an origin outside a village");

        ItemStack customSword = generate(server, "custom_stack_target", origin).get(0);
        assertLoot(helper, customSword.getItem() == Items.DIAMOND_SWORD && customSword.getDamageValue() == 7
                && "Custom Sword".equals(customSword.getHoverName().getString())
                && customSword.getTag().getCompound("CustomLootTest").getInt("marker") == 9
                && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.UNBREAKING, customSword) == 2
                && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SHARPNESS, customSword) == 3,
                "Custom stack NBT, original enchantments and configured enchantments must all survive materialization");
        List<ItemStack> replace = generate(server, "replace_target", origin);
        assertLoot(helper, count(replace, Items.DIRT) == 0, "Replace must remove the original pool");
        assertLoot(helper, count(replace, Items.EMERALD) == 3, "Replace must produce the configured entry");

        assertLoot(helper, generate(server, "empty_target", origin).isEmpty(), "Empty mode must produce no loot");

        List<ItemStack> disabled = generate(server, "disabled_target", origin);
        assertLoot(helper, count(disabled, Items.DIRT) == 1, "A disabled override must leave the table untouched");
        assertLoot(helper, count(disabled, Items.DIAMOND) == 0, "A disabled override must never be applied");

        Set<Integer> observedCounts = new HashSet<>();
        for (int sample = 0; sample < 64; sample++) {
            int amount = count(generate(server, "range_target", origin, sample + 1), Items.IRON_INGOT);
            assertLoot(helper, amount >= 2 && amount <= 4,
                    "A configured count range must always stay between its minimum and maximum");
            observedCounts.add(amount);
        }
        assertLoot(helper, observedCounts.size() >= 2,
                "A count range must not silently collapse to a constant value");

        List<ItemStack> disabledEntry = generate(server, "disabled_entry_target", origin);
        assertLoot(helper, count(disabledEntry, Items.DIAMOND) == 0,
                "A disabled entry must not be present in generated loot");
        assertLoot(helper, count(disabledEntry, Items.EMERALD) == 2,
                "Other enabled entries in the same pool must still work");
        assertLoot(helper, generate(server, "empty_entry_target", origin).isEmpty(),
                "A real empty entry must produce no fake item");
        assertLoot(helper, generate(server, "pool_condition_target", origin).isEmpty(),
                "A false pool condition must reject the whole pool");
        assertLoot(helper, count(generate(server, "pool_function_target", origin), Items.REDSTONE) == 4,
                "Preserved pool functions must still modify generated stacks");

        ItemStack sword = generate(server, "enchantment_target", origin).stream()
                .filter(stack -> stack.getItem() == Items.DIAMOND_SWORD).findFirst().orElseThrow(IllegalStateException::new);
        var sharpness = Enchantments.SHARPNESS;
        assertLoot(helper, EnchantmentHelper.getItemEnchantmentLevel(sharpness, sword) == 3,
                "A 100% weighted enchantment must apply the selected level");

        assertLoot(helper, count(generate(server, "nested_target", origin), Items.APPLE) == 2,
                "Preserved nested loot-table entries must execute their referenced table");
    }

    private static void assertOriginalLootRestored(MinecraftServer helper, MinecraftServer server) {
        BlockPos origin = new BlockPos(0, 64, 0);
        assertLoot(helper, count(generate(server, "minecraft:chests/spawn_bonus_chest", origin), Items.DIAMOND) == 0, "Vanilla restoration retained custom pools");
        for (String path : Java8.list("append_target", "replace_target", "empty_target", "disabled_target",
                "range_target", "disabled_entry_target", "empty_entry_target", "pool_condition_target",
                "pool_function_target", "enchantment_target", "nested_target", "custom_stack_target")) {
            List<ItemStack> loot = generate(server, path, origin);
            assertLoot(helper, count(loot, Items.DIRT) == 1,
                    "Clearing the configuration and reloading must restore " + path);
            assertLoot(helper, loot.size() == 1, "The restored table must not retain custom pools: " + path);
        }
    }

    private static List<ItemStack> generate(MinecraftServer server, String path, BlockPos origin) {
        return generate(server, path, origin, 1);
    }

    private static List<ItemStack> generate(MinecraftServer server, String path, BlockPos origin, long seed) {
        LootTable table = server.getLootTables().get(new ResourceLocation(path.contains(":") ? path : NAMESPACE + ":" + path));
        LootContext context = new LootContext.Builder(server.overworld())
                .withParameter(LootParameters.ORIGIN, new Vector3d(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5))
                .withRandom(new java.util.Random(seed)).create(LootParameterSets.CHEST);
        return table.getRandomItems(context);
    }

    private static void assertPortablePredicates(MinecraftServer server) throws Exception {
        net.minecraft.world.server.ServerWorld world = server.overworld();
        net.minecraft.entity.monster.ZombieEntity attacker = new net.minecraft.entity.monster.ZombieEntity(world);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(Enchantments.SHARPNESS, 3);
        attacker.setItemSlot(net.minecraft.inventory.EquipmentSlotType.MAINHAND, sword);
        LootContext context = new LootContext.Builder(world)
                .withParameter(LootParameters.ORIGIN, new Vector3d(0, 64, 0))
                .withParameter(LootParameters.TOOL, sword)
                .withParameter(LootParameters.THIS_ENTITY, attacker)
                .withParameter(LootParameters.KILLER_ENTITY, attacker)
                .withParameter(LootParameters.DIRECT_KILLER_ENTITY, attacker)
                .withParameter(LootParameters.DAMAGE_SOURCE, net.minecraft.util.DamageSource.LAVA)
                .withRandom(new java.util.Random(1)).create(new net.minecraft.loot.LootParameterSet.Builder().required(LootParameters.ORIGIN).required(LootParameters.TOOL).required(LootParameters.THIS_ENTITY).required(LootParameters.KILLER_ENTITY).required(LootParameters.DIRECT_KILLER_ENTITY).required(LootParameters.DAMAGE_SOURCE).build());
        assertCondition(context, "{\"condition\":\"minecraft:match_tool\",\"predicate\":{\"items\":[\"minecraft:apple\",\"minecraft:diamond_sword\"]}}", true);
        assertCondition(context, "{\"condition\":\"minecraft:match_tool\",\"predicate\":{\"items\":\"minecraft:apple\"}}", false);
        String enchanted = "{\"predicates\":{\"minecraft:enchantments\":[{\"enchantments\":\"minecraft:sharpness\",\"levels\":{\"min\":3}}]}}";
        assertCondition(context, "{\"condition\":\"minecraft:match_tool\",\"predicate\":" + enchanted + "}", true);
        assertCondition(context, "{\"condition\":\"minecraft:entity_properties\",\"entity\":\"direct_attacker\",\"predicate\":{\"equipment\":{\"mainhand\":" + enchanted + "}}}", true);
        assertCondition(context, "{\"condition\":\"minecraft:damage_source_properties\",\"predicate\":{\"tags\":[{\"id\":\"minecraft:is_fire\",\"expected\":true}]}}", true);
        assertCondition(context, "{\"condition\":\"minecraft:damage_source_properties\",\"predicate\":{\"tags\":[{\"id\":\"minecraft:is_fire\",\"expected\":false}]}}", false);
        assertCondition(context, "{\"condition\":\"minecraft:random_chance_with_enchanted_bonus\",\"enchantment\":\"minecraft:sharpness\",\"unenchanted_chance\":0,\"enchanted_chance\":{\"type\":\"minecraft:linear\",\"base\":0,\"per_level_above_first\":0.5}}", true);
        assertCondition(context, "{\"condition\":\"minecraft:all_of\",\"terms\":[{\"condition\":\"minecraft:any_of\",\"terms\":[{\"condition\":\"minecraft:random_chance\",\"chance\":0},{\"condition\":\"minecraft:random_chance\",\"chance\":1}]},{\"condition\":\"minecraft:inverted\",\"term\":{\"condition\":\"minecraft:random_chance\",\"chance\":0}}]}", true);
        assertCondition(context, "{\"condition\":\"customloottables:biome_location\",\"biomes\":[\"minecraft:the_void\",\"minecraft:plains\"]}", true);
        assertCondition(context, "{\"condition\":\"customloottables:biome_location\",\"biomes\":\"#example:is_overworld\"}", false);
        assertCondition(context, "{\"condition\":\"customloottables:biome_location\",\"biomes\":\"#minecraft:is_overworld\"}", true);
        assertCondition(context, "{\"condition\":\"minecraft:damage_source_properties\",\"predicate\":{\"tags\":[{\"id\":\"customloottables_test:hot\",\"expected\":true}]}}", true);
        assertCondition(context, "{\"condition\":\"minecraft:match_tool\",\"predicate\":{\"predicates\":{\"minecraft:enchantments\":[{\"enchantments\":\"#customloottables_test:sharp\",\"levels\":{\"min\":3}}]}}}", true);
        System.out.println("CLT_PORTABLE_PREDICATES_PASS: item lists, enchantment levels, attacker equipment, damage flags, enchanted chance, nested logic, biome lists and tags");
    }
    private static void assertCondition(LootContext context, String text, boolean expected) throws Exception {
        com.google.gson.JsonObject json = new com.google.gson.JsonParser().parse(text).getAsJsonObject();
        java.lang.reflect.Method adapt = fr.zazac1.customloottables.LegacyPortableLootCondition.class.getDeclaredMethod("adapt", com.google.gson.JsonElement.class);
        adapt.setAccessible(true); adapt.invoke(null, json);
        net.minecraft.loot.conditions.ILootCondition condition = net.minecraft.loot.LootSerializers.createLootTableSerializer().create().fromJson(json, net.minecraft.loot.conditions.ILootCondition.class);
        if (condition.test(context) != expected) throw new AssertionError("Wrong predicate result: " + text);
    }

    private static void assertExplorationMapAndProviders(MinecraftServer server) throws Exception {
        net.minecraft.world.server.ServerWorld world = server.overworld();
        net.minecraft.world.gen.feature.structure.Structure<?> feature = net.minecraft.world.gen.feature.structure.Structure.VILLAGE;
        net.minecraft.world.gen.settings.StructureSeparationSettings placement = world.getChunkSource().getGenerator().getSettings().getConfig(feature);
        if (placement == null) throw new AssertionError("Flat fixture must expose native village placement");
        net.minecraft.util.math.ChunkPos position = feature.getPotentialFeatureChunk(placement, world.getSeed(), new net.minecraft.util.SharedSeedRandom(), 0, 0);
        BlockPos location = new BlockPos((position.x << 4) + 9, 64, (position.z << 4) + 9);
        net.minecraft.world.chunk.IChunk chunk = world.getChunk(position.x, position.z, net.minecraft.world.chunk.ChunkStatus.STRUCTURE_REFERENCES);
        net.minecraft.world.gen.feature.structure.StructureStart<?> start = createFixtureStart(feature, position, location, world.getSeed());
        world.structureFeatureManager().setStartForFeature(net.minecraft.util.math.SectionPos.of(position, 0), feature, start, chunk);
        world.structureFeatureManager().addReferenceForFeature(net.minecraft.util.math.SectionPos.of(position, 0), feature, position.toLong(), chunk);
        LootContext context = new LootContext.Builder(world).withParameter(LootParameters.ORIGIN, new Vector3d(location.getX(), location.getY(), location.getZ()))
                .withRandom(new java.util.Random(1)).create(LootParameterSets.CHEST);
        assertCondition(context, "{\"condition\":\"customloottables:structure_area\",\"structures\":[\"minecraft:monument\",\"minecraft:village\"]}", true);
        assertCondition(context, "{\"condition\":\"customloottables:structure_area\",\"structures\":\"#minecraft:village\"}", true);
        String json = "{\"type\":\"minecraft:chest\",\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:map\",\"functions\":[{\"function\":\"minecraft:exploration_map\",\"destination\":\"#minecraft:village\",\"decoration\":\"minecraft:red_x\",\"zoom\":1,\"search_radius\":1,\"skip_existing_chunks\":false}]}]}]}";
        List<ItemStack> generated = decodeRuntimeTable(json).getRandomItems(context);
        if (generated.size() != 1 || generated.get(0).getItem() != Items.FILLED_MAP) throw new AssertionError("A structure tag must generate a real filled map");
        ItemStack map = generated.get(0);
        net.minecraft.world.storage.MapData data = net.minecraft.item.FilledMapItem.getSavedData(map, world);
        if (data == null || data.scale != 1) throw new AssertionError("Map zoom was not applied");
        net.minecraft.nbt.CompoundNBT decoration = map.getTag().getList("Decorations", 10).getCompound(0);
        if (decoration.getByte("type") != net.minecraft.world.storage.MapDecoration.Type.RED_X.getIcon()) throw new AssertionError("Map decoration was silently replaced");
        json = "{\"type\":\"minecraft:chest\",\"pools\":[{\"rolls\":{\"type\":\"minecraft:constant\",\"value\":3},\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond\",\"functions\":[{\"function\":\"minecraft:set_count\",\"count\":{\"type\":\"minecraft:constant\",\"value\":5}}]}]}]}";
        if (count(decodeRuntimeTable(json).getRandomItems(context), Items.DIAMOND) != 15) throw new AssertionError("Modern constant rolls and counts changed their value");
        System.out.println("CLT_MAP_AND_PROVIDER_PASS: real structure-tag map, decoration, zoom, structure area, constant rolls/counts");
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static net.minecraft.world.gen.feature.structure.StructureStart<?> createFixtureStart(net.minecraft.world.gen.feature.structure.Structure feature, net.minecraft.util.math.ChunkPos chunk, BlockPos location, long seed) {
        net.minecraft.world.gen.feature.structure.StructureStart<?> start = feature.getStartFactory().create(feature, chunk.x, chunk.z,
                new net.minecraft.util.math.MutableBoundingBox(location.getX() - 3, 60, location.getZ() - 3, location.getX() + 3, 70, location.getZ() + 3), 0, seed);
        start.getPieces().add(new net.minecraft.world.gen.feature.structure.BuriedTreasure.Piece(location));
        return start;
    }
    private static LootTable decodeRuntimeTable(String text) throws Exception {
        com.google.gson.JsonObject json = new com.google.gson.JsonParser().parse(text).getAsJsonObject();
        for (Class<?> adapter : new Class<?>[]{fr.zazac1.customloottables.LegacyPortableLootCondition.class, fr.zazac1.customloottables.LegacyExplorationMapLootFunction.class}) {
            java.lang.reflect.Method method = adapter.getDeclaredMethod("adapt", com.google.gson.JsonElement.class); method.setAccessible(true); method.invoke(null, json);
        }
        return net.minecraftforge.common.ForgeHooks.loadLootTable(net.minecraft.loot.LootSerializers.createLootTableSerializer().create(), new ResourceLocation("customloottables_test:runtime_decode"), json, true, null);
    }

    private static void assertMultiBlockGuards(MinecraftServer server) throws Exception {
        net.minecraft.block.Block[] blocks = {net.minecraft.block.Blocks.OAK_DOOR, net.minecraft.block.Blocks.RED_BED, net.minecraft.block.Blocks.SUNFLOWER};
        String[] ids = {"minecraft:blocks/oak_door", "minecraft:blocks/red_bed", "minecraft:blocks/sunflower"};
        for (int i = 0; i < blocks.length; i++) {
            LootTableDefinition definition = new LootTableDefinition(); definition.id = ids[i]; definition.type = "block";
            com.google.gson.JsonObject pool = new com.google.gson.JsonParser().parse("{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond\"}]}").getAsJsonObject();
            java.lang.reflect.Method addGuard = fr.zazac1.customloottables.LootTableInjector.class.getDeclaredMethod("addMultiBlockCondition", com.google.gson.JsonObject.class, LootTableDefinition.class, ResourceLocation.class);
            addGuard.setAccessible(true); addGuard.invoke(null, pool, definition, new ResourceLocation(ids[i]));
            LootTable table = decodeRuntimeTable("{\"type\":\"minecraft:block\",\"pools\":[" + pool + "]}");
            int total = 0;
            for (int half = 0; half < 2; half++) {
                net.minecraft.block.BlockState state = blocks[i].defaultBlockState();
                if (i == 1) state = state.setValue(net.minecraft.state.properties.BlockStateProperties.BED_PART,
                        half == 0 ? net.minecraft.state.properties.BedPart.HEAD : net.minecraft.state.properties.BedPart.FOOT);
                else state = state.setValue(net.minecraft.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF,
                        half == 0 ? net.minecraft.state.properties.DoubleBlockHalf.LOWER : net.minecraft.state.properties.DoubleBlockHalf.UPPER);
                LootContext context = new LootContext.Builder(server.overworld()).withParameter(LootParameters.ORIGIN, new Vector3d(0,64,0))
                        .withParameter(LootParameters.BLOCK_STATE, state).withParameter(LootParameters.TOOL, new ItemStack(Items.DIAMOND_AXE))
                        .withRandom(new java.util.Random(1)).create(LootParameterSets.BLOCK);
                total += count(table.getRandomItems(context), Items.DIAMOND);
            }
            if (total != 1) throw new AssertionError("Expected one drop across both halves: " + ids[i] + ", got " + total);
        }
        System.out.println("CLT_MULTIBLOCK_PASS: door, bed, tall plant each drop once across both halves");
    }

    private static int count(List<ItemStack> stacks, Item item) {
        return stacks.stream().filter(stack -> stack.getItem() == item).mapToInt(ItemStack::getCount).sum();
    }

    private static void assertLoot(MinecraftServer helper, boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}

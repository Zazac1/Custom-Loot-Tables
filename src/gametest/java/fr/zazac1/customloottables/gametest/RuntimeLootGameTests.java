package fr.zazac1.customloottables.gametest;

import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.EnchantmentDefinition;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.ModConfig;
import fr.zazac1.customloottables.WorldLootTableAssignments;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/** End-to-end checks that exercise the live resource reload and loot runtime. */
public final class RuntimeLootGameTests {
    private static final String NAMESPACE = "customloottables_test";

    @GameTest(maxTicks = 600)
    public void modesConditionsCountsAndRestore(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();

        AtomicReference<CompletableFuture<Void>> reload = new AtomicReference<>();
        helper.startSequence()
                .thenExecute(() -> {
                    preparePlainsFixture(helper);
                    seedRuntimeConfiguration();
                    reload.set(reload(server));
                })
                .thenWaitUntil(() -> {
                    assertReloadCompleted(helper, reload.get());
                    assertConfiguredLoot(helper, server);
                })
                .thenExecute(() -> {
                    saveConfiguration(new ModConfig());
                    reload.set(reload(server));
                })
                .thenWaitUntil(() -> {
                    assertReloadCompleted(helper, reload.get());
                    assertOriginalLootRestored(helper, server);
                })
                .thenSucceed();
    }

    private static void preparePlainsFixture(GameTestHelper helper) {
        // Biome lookup samples neighboring quart cells. Fill a bounded region around the
        // loot origin independently of the template size and randomized test placement.
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos low = origin.offset(-8, -8, -8);
        BlockPos high = origin.offset(8, 8, 8);
        for (int x = Math.floorDiv(low.getX(), 16); x <= Math.floorDiv(high.getX(), 16); x++) {
            for (int z = Math.floorDiv(low.getZ(), 16); z <= Math.floorDiv(high.getZ(), 16); z++) {
                helper.getLevel().getChunkAt(new BlockPos(x * 16, origin.getY(), z * 16));
            }
        }
        var result = net.minecraft.server.commands.FillBiomeCommand.fill(helper.getLevel(), low, high,
                helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME)
                        .getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS));
        assertLoot(helper, result.right().isEmpty(), "Could not prepare the plains fixture: " + result.right());
    }

    private static void assertReloadCompleted(GameTestHelper helper, CompletableFuture<Void> reload) {
        assertLoot(helper, reload != null, "The fixture must be prepared before starting the loot reload");
        assertLoot(helper, reload.isDone(), "Waiting for loot resources to finish reloading");
        reload.join();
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
        sword.stack_data = "{\"id\":\"minecraft:diamond_sword\",\"count\":1,\"components\":{\"minecraft:damage\":7,\"minecraft:custom_name\":\"Custom Sword\",\"minecraft:custom_data\":{\"marker\":9},\"minecraft:enchantments\":{\"minecraft:unbreaking\":2}}}";
        sword.raw_json = "{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond_sword\",\"functions\":[{\"function\":\"minecraft:set_custom_data\",\"tag\":\"{PreservedFunction:5}\"}]}";
        EnchantmentDefinition sharpness = new EnchantmentDefinition();
        sharpness.enchantment_id = "minecraft:sharpness";
        sharpness.chance = 100.0D;
        sharpness.level_weights = List.of(0, 0, 1);
        sword.enchantments.add(sharpness);
        LootPoolDefinition preservedEnchantmentPool = pool(sword);
        preservedEnchantmentPool.raw_json = "{\"rolls\":1,\"entries\":[]}";
        enchanted.pools.add(preservedEnchantmentPool);
        world.loot_tables.add(enchanted);

        LootTableDefinition nested = table("nested_target", "replace", true);
        LootEntryDefinition nestedReference = entry(Items.AIR, 1, "[]");
        nestedReference.entry_type = "loot_table";
        nestedReference.item_id = "";
        nestedReference.raw_json = "{\"type\":\"minecraft:loot_table\","
                + "\"value\":\"customloottables_test:nested_source\"}";
        LootPoolDefinition nestedPool = pool(nestedReference);
        nestedPool.raw_json = "{\"rolls\":1,\"entries\":[]}";
        nested.pools.add(nestedPool);
        world.loot_tables.add(nested);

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
        entry.item_id = item.builtInRegistryHolder().key().identifier().toString();
        entry.min_count = count;
        entry.max_count = count;
        entry.conditions_json = conditions;
        entry.conditions_modified = true;
        return entry;
    }

    private static CompletableFuture<Void> reload(MinecraftServer server) {
        return server.reloadResources(server.getPackRepository().getSelectedIds());
    }

    private static void assertConfiguredLoot(GameTestHelper helper, MinecraftServer server) {
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        assertLoot(helper, helper.getLevel().getBiome(origin).is(net.minecraft.world.level.biome.Biomes.PLAINS),
                "The biome fixture must contain plains at the loot origin");
        List<ItemStack> append = generate(server, "append_target", origin);
        assertLoot(helper, count(append, Items.DIRT) == 1, "Append must preserve the original pool");
        assertLoot(helper, count(append, Items.DIAMOND) == 2, "Append must add the configured count");
        assertLoot(helper, count(append, Items.GOLD_INGOT) == 1,
                "The custom biome condition must pass in the GameTest plains biome");
        for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
            BlockPos sample = origin.offset(x, 0, z);
            assertLoot(helper, helper.getLevel().getBiome(sample).is(net.minecraft.world.level.biome.Biomes.PLAINS),
                    "The plains fixture must cover every quart-cell alignment");
            assertLoot(helper, count(generate(server, "append_target", sample), Items.GOLD_INGOT) == 1,
                    "The biome condition must work at every quart-cell alignment");
        }
        assertLoot(helper, count(append, Items.EMERALD) == 0, "A zero random chance must reject the entry");
        assertLoot(helper, count(append, Items.IRON_INGOT) == 0,
                "A Nether dimension condition must reject an Overworld origin");
        assertLoot(helper, count(append, Items.REDSTONE) == 0,
                "The structure-area condition must reject an origin outside a village");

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
                .filter(stack -> stack.is(Items.DIAMOND_SWORD)).findFirst().orElseThrow();
        var sharpness = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SHARPNESS);
        assertLoot(helper, EnchantmentHelper.getItemEnchantmentLevel(sharpness, sword) == 3,
                "A 100% weighted enchantment must apply the selected level");
        var unbreaking = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.UNBREAKING);
        var customData = sword.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();
        assertLoot(helper, sword.getDamageValue() == 7 && "Custom Sword".equals(sword.getHoverName().getString())
                && customData.getIntOr("marker", -1) == 9 && customData.getIntOr("PreservedFunction", -1) == 5
                && EnchantmentHelper.getItemEnchantmentLevel(unbreaking, sword) == 2,
                "Custom stack data, source functions and original enchantments must survive preserved-pool editing");

        assertLoot(helper, count(generate(server, "nested_target", origin), Items.APPLE) == 2,
                "Preserved nested loot-table entries must execute their referenced table");
    }

    private static void assertOriginalLootRestored(GameTestHelper helper, MinecraftServer server) {
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        for (String path : List.of("append_target", "replace_target", "empty_target", "disabled_target",
                "range_target", "disabled_entry_target", "empty_entry_target", "pool_condition_target",
                "pool_function_target", "enchantment_target", "nested_target")) {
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
        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE,
                Identifier.fromNamespaceAndPath(NAMESPACE, path));
        LootTable table = server.reloadableRegistries().getLootTable(key);
        LootParams params = new LootParams.Builder(server.overworld())
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
                .create(LootContextParamSets.CHEST);
        return table.getRandomItems(params, seed);
    }

    private static int count(List<ItemStack> stacks, Item item) {
        return stacks.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static void assertLoot(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }
}

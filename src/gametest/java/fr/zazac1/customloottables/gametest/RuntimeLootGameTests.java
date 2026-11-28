package fr.zazac1.customloottables.gametest;

import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.EnchantmentDefinition;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.ModConfig;
import fr.zazac1.customloottables.WorldLootTableAssignments;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** End-to-end checks that exercise resource reload and the live loot runtime. */
public final class RuntimeLootGameTests implements FabricGameTest {
    private static final String NAMESPACE = "customloottables_test";

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = 600)
    public void modesConditionsCountsAndRestore(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        seedRuntimeConfiguration();
        reload(server).whenComplete((ignored, failure) -> server.execute(() -> {
            if (failure != null) {
                context.throwGameTestException("Initial resource reload failed: " + failure.getMessage());
                return;
            }
            try {
                assertConfiguredLoot(context, server);
                ConfigLoader.saveAndInvalidate(new ModConfig());
                reload(server).whenComplete((restored, restoreFailure) -> server.execute(() -> {
                    if (restoreFailure != null) {
                        context.throwGameTestException("Restore reload failed: " + restoreFailure.getMessage());
                        return;
                    }
                    assertOriginalLootRestored(context, server);
                    context.complete();
                }));
            } catch (RuntimeException | AssertionError error) {
                context.throwGameTestException(error.getMessage());
            }
        }));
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
        sword.stack_data = "{\"id\":\"minecraft:diamond_sword\",\"count\":1,\"components\":{\"minecraft:damage\":7,\"minecraft:custom_name\":\"{\\\"text\\\":\\\"Custom Sword\\\"}\",\"minecraft:custom_data\":{\"marker\":9},\"minecraft:enchantments\":{\"levels\":{\"minecraft:unbreaking\":2}}}}";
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

        ConfigLoader.PreparedSave prepared = ConfigLoader.prepareForSave(config);
        if (!ConfigLoader.saveAndInvalidate(config)) {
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
        entry.item_id = Registries.ITEM.getId(item).toString();
        entry.min_count = count;
        entry.max_count = count;
        entry.conditions_json = conditions;
        entry.conditions_modified = true;
        return entry;
    }

    private static CompletableFuture<Void> reload(MinecraftServer server) {
        return server.reloadResources(server.getDataPackManager().getEnabledIds());
    }

    private static void assertConfiguredLoot(TestContext context, MinecraftServer server) {
        BlockPos origin = context.getAbsolutePos(new BlockPos(0, 1, 0));
        List<ItemStack> append = generate(server, "append_target", origin);
        context.assertTrue(count(append, Items.DIRT) == 1, "Append must preserve the original pool");
        context.assertTrue(count(append, Items.DIAMOND) == 2, "Append must add the configured count");
        context.assertTrue(count(append, Items.GOLD_INGOT) == 1,
                "The custom biome condition must pass in the GameTest plains biome");
        context.assertTrue(count(append, Items.EMERALD) == 0, "A zero random chance must reject the entry");
        context.assertTrue(count(append, Items.IRON_INGOT) == 0,
                "A Nether dimension condition must reject an Overworld origin");
        context.assertTrue(count(append, Items.REDSTONE) == 0,
                "The structure-area condition must reject an origin outside a village");

        List<ItemStack> replace = generate(server, "replace_target", origin);
        context.assertTrue(count(replace, Items.DIRT) == 0, "Replace must remove the original pool");
        context.assertTrue(count(replace, Items.EMERALD) == 3, "Replace must produce the configured entry");
        context.assertTrue(generate(server, "empty_target", origin).isEmpty(), "Empty mode must produce no loot");

        List<ItemStack> disabled = generate(server, "disabled_target", origin);
        context.assertTrue(count(disabled, Items.DIRT) == 1, "A disabled override must leave the table untouched");
        context.assertTrue(count(disabled, Items.DIAMOND) == 0, "A disabled override must never be applied");

        Set<Integer> observedCounts = new HashSet<>();
        for (int sample = 0; sample < 64; sample++) {
            int amount = count(generate(server, "range_target", origin), Items.IRON_INGOT);
            context.assertTrue(amount >= 2 && amount <= 4,
                    "A configured count range must always stay between its minimum and maximum");
            observedCounts.add(amount);
        }
        context.assertTrue(observedCounts.size() >= 2,
                "A count range must not silently collapse to a constant value");

        List<ItemStack> disabledEntry = generate(server, "disabled_entry_target", origin);
        context.assertTrue(count(disabledEntry, Items.DIAMOND) == 0,
                "A disabled entry must not be present in generated loot");
        context.assertTrue(count(disabledEntry, Items.EMERALD) == 2,
                "Other enabled entries in the same pool must still work");
        context.assertTrue(generate(server, "empty_entry_target", origin).isEmpty(),
                "A real empty entry must produce no fake item");
        context.assertTrue(generate(server, "pool_condition_target", origin).isEmpty(),
                "A false pool condition must reject the whole pool");
        context.assertTrue(count(generate(server, "pool_function_target", origin), Items.REDSTONE) == 4,
                "Preserved pool functions must still modify generated stacks");

        ItemStack sword = generate(server, "enchantment_target", origin).stream()
                .filter(stack -> stack.isOf(Items.DIAMOND_SWORD)).findFirst().orElseThrow();
        var sharpness = server.getRegistryManager().get(RegistryKeys.ENCHANTMENT)
                .getEntry(Enchantments.SHARPNESS).orElseThrow();
        context.assertTrue(EnchantmentHelper.getLevel(sharpness, sword) == 3,
                "A 100% weighted enchantment must apply the selected level");
        var unbreaking = server.getRegistryManager().get(RegistryKeys.ENCHANTMENT)
                .getEntry(Enchantments.UNBREAKING).orElseThrow();
        var customData = sword.get(net.minecraft.component.DataComponentTypes.CUSTOM_DATA).copyNbt();
        context.assertTrue(sword.getDamage() == 7 && "Custom Sword".equals(sword.getName().getString())
                && customData.getInt("marker") == 9 && customData.getInt("PreservedFunction") == 5
                && EnchantmentHelper.getLevel(unbreaking, sword) == 2,
                "Custom stack data, source functions and original enchantments must survive preserved-pool editing");

        context.assertTrue(count(generate(server, "nested_target", origin), Items.APPLE) == 2,
                "Preserved nested loot-table entries must execute their referenced table");
    }

    private static void assertOriginalLootRestored(TestContext context, MinecraftServer server) {
        BlockPos origin = context.getAbsolutePos(new BlockPos(0, 1, 0));
        for (String path : List.of("append_target", "replace_target", "empty_target", "disabled_target",
                "range_target", "disabled_entry_target", "empty_entry_target", "pool_condition_target",
                "pool_function_target", "enchantment_target", "nested_target")) {
            List<ItemStack> loot = generate(server, path, origin);
            context.assertTrue(count(loot, Items.DIRT) == 1,
                    "Clearing the configuration and reloading must restore " + path);
            context.assertTrue(loot.size() == 1, "The restored table must not retain custom pools: " + path);
        }
    }

    private static List<ItemStack> generate(MinecraftServer server, String path, BlockPos origin) {
        RegistryKey<LootTable> key = RegistryKey.of(RegistryKeys.LOOT_TABLE, Identifier.of(NAMESPACE, path));
        LootTable table = server.getReloadableRegistries().getLootTable(key);
        LootContextParameterSet params = new LootContextParameterSet.Builder(server.getOverworld())
                .add(LootContextParameters.ORIGIN, Vec3d.ofCenter(origin))
                .build(LootContextTypes.CHEST);
        return table.generateLoot(params);
    }

    private static int count(List<ItemStack> stacks, Item item) {
        return stacks.stream().filter(stack -> stack.isOf(item)).mapToInt(ItemStack::getCount).sum();
    }
}

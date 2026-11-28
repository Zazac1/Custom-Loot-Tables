package fr.zazac1.customloottables;

import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class RuntimeLootObservationServiceTest {
    @BeforeAll
    static void initializeMinecraftRegistries() {
        MinecraftTestBootstrap.initialize();
    }

    @AfterEach
    void clearObservations() {
        RuntimeLootObservationService.clear();
    }

    @Test
    void unregisteredTablesAreIgnored() {
        LootTable table = LootTable.lootTable().build();
        Inventory inventory = inventory(new ItemStack(Items.DIAMOND, 2));

        assertNull(RuntimeLootObservationService.claimSample(table));
        RuntimeLootObservationService.observe(table, inventory);

        assertEquals(Java8.list(), RuntimeLootObservationService.observations("test:unknown"));
    }

    @Test
    void samplingStopsAtTheHotPathLimit() {
        LootTable table = LootTable.lootTable().build();
        ResourceLocation id = new ResourceLocation("test", "limited");
        RuntimeLootObservationService.registerLoadedTable(id, table);

        for (int number = 1; number <= 32; number++) {
            RuntimeLootObservationService.Sample sample = RuntimeLootObservationService.claimSample(table);
            assertEquals(number, sample.number());
            assertEquals(id, sample.tableId());
        }
        assertNull(RuntimeLootObservationService.claimSample(table));
    }

    @Test
    void observationsAggregateSlotsSamplesAndMaximumCounts() {
        ResourceLocation id = new ResourceLocation("test", "observed");

        RuntimeLootObservationService.observe(id, inventory(
                new ItemStack(Items.DIAMOND, 2),
                new ItemStack(Items.DIAMOND, 3),
                new ItemStack(Items.APPLE, 1)));
        RuntimeLootObservationService.observe(id, inventory(
                new ItemStack(Items.DIAMOND, 4),
                new ItemStack(Items.EMERALD, 7)));

        assertEquals(Java8.list(
                new RuntimeLootObservationService.ObservedItem("minecraft:apple", 1, 1),
                new RuntimeLootObservationService.ObservedItem("minecraft:diamond", 2, 5),
                new RuntimeLootObservationService.ObservedItem("minecraft:emerald", 1, 7)
        ), RuntimeLootObservationService.observations(id.toString()));
    }

    @Test
    void emptyInventoriesDoNotInventItems() {
        ResourceLocation id = new ResourceLocation("test", "empty");
        RuntimeLootObservationService.observe(id, new Inventory(9));
        assertEquals(Java8.list(), RuntimeLootObservationService.observations(id.toString()));
    }

    @Test
    void sampleObjectsCanRecordTheFinalInventory() {
        LootTable table = LootTable.lootTable().build();
        ResourceLocation id = new ResourceLocation("test", "sample");
        RuntimeLootObservationService.registerLoadedTable(id, table);

        RuntimeLootObservationService.observe(RuntimeLootObservationService.claimSample(table),
                inventory(new ItemStack(Items.GOLD_INGOT, 6)));

        assertEquals(Java8.list(new RuntimeLootObservationService.ObservedItem(
                "minecraft:gold_ingot", 1, 6)), RuntimeLootObservationService.observations(id.toString()));
    }

    @Test
    void clearDropsRegistrationsCountersAndRecordedItems() {
        LootTable table = LootTable.lootTable().build();
        ResourceLocation id = new ResourceLocation("test", "cleared");
        RuntimeLootObservationService.registerLoadedTable(id, table);
        RuntimeLootObservationService.observe(RuntimeLootObservationService.claimSample(table),
                inventory(new ItemStack(Items.REDSTONE, 2)));

        RuntimeLootObservationService.clear();

        assertNull(RuntimeLootObservationService.claimSample(table));
        assertEquals(Java8.list(), RuntimeLootObservationService.observations(id.toString()));
    }

    private static Inventory inventory(ItemStack... stacks) {
        Inventory inventory = new Inventory(Math.max(1, stacks.length));
        for (int slot = 0; slot < stacks.length; slot++) inventory.setItem(slot, stacks[slot]);
        return inventory;
    }
}

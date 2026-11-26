package fr.zazac1.customloottables;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.resources.Identifier;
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
        SimpleContainer inventory = inventory(new ItemStack(Items.DIAMOND, 2));

        assertNull(RuntimeLootObservationService.claimSample(table));
        RuntimeLootObservationService.observe(table, inventory);

        assertEquals(List.of(), RuntimeLootObservationService.observations("test:unknown"));
    }

    @Test
    void samplingStopsAtTheHotPathLimit() {
        LootTable table = LootTable.lootTable().build();
        Identifier id = Identifier.fromNamespaceAndPath("test", "limited");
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
        Identifier id = Identifier.fromNamespaceAndPath("test", "observed");

        RuntimeLootObservationService.observe(id, inventory(
                new ItemStack(Items.DIAMOND, 2),
                new ItemStack(Items.DIAMOND, 3),
                new ItemStack(Items.APPLE, 1)));
        RuntimeLootObservationService.observe(id, inventory(
                new ItemStack(Items.DIAMOND, 4),
                new ItemStack(Items.EMERALD, 7)));

        assertEquals(List.of(
                new RuntimeLootObservationService.ObservedItem("minecraft:apple", 1, 1),
                new RuntimeLootObservationService.ObservedItem("minecraft:diamond", 2, 5),
                new RuntimeLootObservationService.ObservedItem("minecraft:emerald", 1, 7)
        ), RuntimeLootObservationService.observations(id.toString()));
    }

    @Test
    void emptyInventoriesDoNotInventItems() {
        Identifier id = Identifier.fromNamespaceAndPath("test", "empty");
        RuntimeLootObservationService.observe(id, new SimpleContainer(9));
        assertEquals(List.of(), RuntimeLootObservationService.observations(id.toString()));
    }

    @Test
    void sampleObjectsCanRecordTheFinalInventory() {
        LootTable table = LootTable.lootTable().build();
        Identifier id = Identifier.fromNamespaceAndPath("test", "sample");
        RuntimeLootObservationService.registerLoadedTable(id, table);

        RuntimeLootObservationService.observe(RuntimeLootObservationService.claimSample(table),
                inventory(new ItemStack(Items.GOLD_INGOT, 6)));

        assertEquals(List.of(new RuntimeLootObservationService.ObservedItem(
                "minecraft:gold_ingot", 1, 6)), RuntimeLootObservationService.observations(id.toString()));
    }

    @Test
    void clearDropsRegistrationsCountersAndRecordedItems() {
        LootTable table = LootTable.lootTable().build();
        Identifier id = Identifier.fromNamespaceAndPath("test", "cleared");
        RuntimeLootObservationService.registerLoadedTable(id, table);
        RuntimeLootObservationService.observe(RuntimeLootObservationService.claimSample(table),
                inventory(new ItemStack(Items.REDSTONE, 2)));

        RuntimeLootObservationService.clear();

        assertNull(RuntimeLootObservationService.claimSample(table));
        assertEquals(List.of(), RuntimeLootObservationService.observations(id.toString()));
    }

    private static SimpleContainer inventory(ItemStack... stacks) {
        SimpleContainer inventory = new SimpleContainer(Math.max(1, stacks.length));
        for (int slot = 0; slot < stacks.length; slot++) inventory.setItem(slot, stacks[slot]);
        return inventory;
    }
}

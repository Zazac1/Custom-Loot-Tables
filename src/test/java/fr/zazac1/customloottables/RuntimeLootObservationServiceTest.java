package fr.zazac1.customloottables;

import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.util.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class RuntimeLootObservationServiceTest {
    @BeforeAll
    static void initializeMinecraftRegistries() {
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
    }

    @AfterEach
    void clearObservations() {
        RuntimeLootObservationService.clear();
    }

    @Test
    void unregisteredTablesAreIgnored() {
        LootTable table = LootTable.builder().build();
        SimpleInventory inventory = inventory(new ItemStack(Items.DIAMOND, 2));

        assertNull(RuntimeLootObservationService.claimSample(table));
        RuntimeLootObservationService.observe(table, inventory);

        assertEquals(List.of(), RuntimeLootObservationService.observations("test:unknown"));
    }

    @Test
    void samplingStopsAtTheHotPathLimit() {
        LootTable table = LootTable.builder().build();
        Identifier id = Identifier.of("test", "limited");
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
        Identifier id = Identifier.of("test", "observed");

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
        Identifier id = Identifier.of("test", "empty");
        RuntimeLootObservationService.observe(id, new SimpleInventory(9));
        assertEquals(List.of(), RuntimeLootObservationService.observations(id.toString()));
    }

    @Test
    void sampleObjectsCanRecordTheFinalInventory() {
        LootTable table = LootTable.builder().build();
        Identifier id = Identifier.of("test", "sample");
        RuntimeLootObservationService.registerLoadedTable(id, table);

        RuntimeLootObservationService.observe(RuntimeLootObservationService.claimSample(table),
                inventory(new ItemStack(Items.GOLD_INGOT, 6)));

        assertEquals(List.of(new RuntimeLootObservationService.ObservedItem(
                "minecraft:gold_ingot", 1, 6)), RuntimeLootObservationService.observations(id.toString()));
    }

    @Test
    void clearDropsRegistrationsCountersAndRecordedItems() {
        LootTable table = LootTable.builder().build();
        Identifier id = Identifier.of("test", "cleared");
        RuntimeLootObservationService.registerLoadedTable(id, table);
        RuntimeLootObservationService.observe(RuntimeLootObservationService.claimSample(table),
                inventory(new ItemStack(Items.REDSTONE, 2)));

        RuntimeLootObservationService.clear();

        assertNull(RuntimeLootObservationService.claimSample(table));
        assertEquals(List.of(), RuntimeLootObservationService.observations(id.toString()));
    }

    private static SimpleInventory inventory(ItemStack... stacks) {
        SimpleInventory inventory = new SimpleInventory(Math.max(1, stacks.length));
        for (int slot = 0; slot < stacks.length; slot++) inventory.setStack(slot, stacks[slot]);
        return inventory;
    }
}

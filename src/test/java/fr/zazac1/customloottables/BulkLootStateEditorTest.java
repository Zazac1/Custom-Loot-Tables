package fr.zazac1.customloottables;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

final class BulkLootStateEditorTest {
    @Test void excludedItemSurvivesRoundTripAndCanBeRestored() {
        ModConfig config = new ModConfig();
        LootTargetConfig target = config.getOrCreateWorldConfig("world", "World");
        LootTableDefinition effective = table("example:treasure", "minecraft:diamond", "minecraft:emerald");
        BulkLootStateEditor.setExcluded(target, effective.id, BulkLootStateEditor.ITEM, "minecraft:diamond", true, effective, List.of());
        assertFalse(target.loot_tables.get(0).allEntries().stream().anyMatch(entry -> "minecraft:diamond".equals(entry.item_id)));
        ModConfig restored = ConfigLoader.fromJson(ConfigLoader.toJson(config));
        assertNotNull(restored);
        LootTargetConfig restoredTarget = restored.findWorldConfig("world");
        assertTrue(BulkLootStateEditor.excludedTableIds(restoredTarget, BulkLootStateEditor.ITEM, "minecraft:diamond").contains(effective.id));
        BulkLootStateEditor.setExcluded(restoredTarget, effective.id, BulkLootStateEditor.ITEM, "minecraft:diamond", false, null, List.of());
        assertTrue(restoredTarget.loot_tables.isEmpty());
        assertTrue(restoredTarget.bulk_table_states.isEmpty());
    }

    @Test void restoringOneItemKeepsOtherExclusions() {
        LootTargetConfig target = new LootTargetConfig();
        LootTableDefinition effective = table("example:treasure", "minecraft:diamond", "minecraft:emerald");
        BulkLootStateEditor.setExcluded(target, effective.id, BulkLootStateEditor.ITEM, "minecraft:diamond", true, effective, List.of());
        BulkLootStateEditor.setExcluded(target, effective.id, BulkLootStateEditor.ITEM, "minecraft:emerald", true, effective, List.of());
        BulkLootStateEditor.setExcluded(target, effective.id, BulkLootStateEditor.ITEM, "minecraft:diamond", false, null, List.of());
        LootTableDefinition generated = target.loot_tables.get(0);
        assertTrue(generated.allEntries().stream().anyMatch(entry -> "minecraft:diamond".equals(entry.item_id)));
        assertFalse(generated.allEntries().stream().anyMatch(entry -> "minecraft:emerald".equals(entry.item_id)));
    }

    @Test void finalRestoreReturnsPreviousConfiguration() {
        LootTargetConfig target = new LootTargetConfig();
        LootTableDefinition configured = table("example:treasure", "minecraft:gold_ingot");
        configured.mode = "append"; target.loot_tables.add(configured);
        LootTableDefinition effective = table(configured.id, "minecraft:diamond", "minecraft:gold_ingot");
        BulkLootStateEditor.setExcluded(target, effective.id, BulkLootStateEditor.ITEM, "minecraft:diamond", true, effective, List.of());
        BulkLootStateEditor.setExcluded(target, effective.id, BulkLootStateEditor.ITEM, "minecraft:diamond", false, null, List.of());
        assertEquals("append", target.loot_tables.get(0).mode);
        assertEquals("minecraft:gold_ingot", target.loot_tables.get(0).allEntries().get(0).item_id);
    }

    private static LootTableDefinition table(String id, String... itemIds) {
        LootTableDefinition table = new LootTableDefinition(); table.id = id; table.mode = "replace";
        LootPoolDefinition pool = new LootPoolDefinition();
        for (String itemId : itemIds) { LootEntryDefinition entry = new LootEntryDefinition(); entry.item_id = itemId; pool.entries.add(entry); }
        table.pools.add(pool); return table;
    }
}

package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.LootTargetConfig;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootEntryDefinition;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class RestoreOriginalParityTest {
    @Test void restoringAnAutomaticWorldCopyKeepsOnlyADisabledSourceMarker() {
        LootTargetConfig target = new LootTargetConfig();
        LootTableDefinition table = new LootTableDefinition();
        table.id = "minecraft:chests/test";
        table.global_library_source_id = "source";
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:diamond";
        table.entries.add(entry);
        target.loot_tables.add(table);
        ConfigScreen.restoreOriginal(target, false, table.id);
        assertEquals(1, target.loot_tables.size());
        LootTableDefinition restored = target.loot_tables.get(0);
        assertFalse(restored.enabled);
        assertEquals("source", restored.global_library_source_id);
        assertTrue(restored.entries.isEmpty());
        assertTrue(restored.pools.isEmpty());
        assertTrue(table.enabled);
    }
    @Test void restoringAGlobalCustomizationRemovesTheOverride() {
        LootTargetConfig target = new LootTargetConfig();
        LootTableDefinition table = new LootTableDefinition();
        table.id = "minecraft:chests/test";
        target.loot_tables.add(table);
        ConfigScreen.restoreOriginal(target, true, table.id);
        assertTrue(target.loot_tables.isEmpty());
    }
}

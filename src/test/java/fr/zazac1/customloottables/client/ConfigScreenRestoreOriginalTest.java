package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTargetConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigScreenRestoreOriginalTest {
    @Test
    void worldManagedCopyIsDisabledWhileIndependentCustomizationIsRemoved() {
        LootTargetConfig target = new LootTargetConfig();
        LootTableDefinition managed = table("minecraft:chests/simple_dungeon");
        managed.global_library_source_id = managed.id;
        LootTableDefinition independent = table("minecraft:chests/shipwreck_treasure");
        target.loot_tables.add(managed);
        target.loot_tables.add(independent);

        ConfigScreen.restoreOriginal(target, false, managed.id);
        ConfigScreen.restoreOriginal(target, false, independent.id);

        assertTrue(target.loot_tables.contains(managed));
        assertFalse(managed.enabled);
        assertFalse(target.loot_tables.contains(independent));
    }

    @Test
    void globalCustomizationIsRemovedEvenWhenItHasAllWorldsMetadata() {
        LootTargetConfig target = new LootTargetConfig();
        LootTableDefinition global = table("minecraft:chests/simple_dungeon");
        global.global_library_source_id = global.id;
        target.loot_tables.add(global);

        ConfigScreen.restoreOriginal(target, true, global.id);

        assertTrue(target.loot_tables.isEmpty());
    }

    private static LootTableDefinition table(String id) {
        LootTableDefinition table = new LootTableDefinition();
        table.id = id;
        return table;
    }
}

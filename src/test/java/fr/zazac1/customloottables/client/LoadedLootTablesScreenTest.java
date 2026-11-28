package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LoadedLootTablesScreenTest {
    @Test
    void newEditDraftCopiesPreviewWithoutInstallingAConfigurationEntry() {
        LootTablePreview preview = new LootTablePreview(
                "minecraft:blocks/acacia_door", "block", List.of("1"),
                List.of(new LootTablePreview.Entry(
                        "minecraft:acacia_door", 2, 1, 3, 0, true,
                        "{\"id\":\"minecraft:acacia_door\"}", "Custom Door",
                        "customrecipe:custom_item/custom_door")),
                true, false, true);

        LootTableDefinition draft = LoadedLootTablesScreen.draftFromPreview(
                preview.tableId(), preview.type(), preview);

        assertEquals("minecraft:blocks/acacia_door", draft.id);
        assertEquals("block", draft.type);
        assertEquals("replace", draft.mode);
        assertEquals(1, draft.pools.size());
        assertEquals(1, draft.pools.getFirst().rolls);
        assertEquals(1, draft.pools.getFirst().entries.size());
        var entry = draft.pools.getFirst().entries.getFirst();
        assertEquals("minecraft:acacia_door", entry.item_id);
        assertEquals("{\"id\":\"minecraft:acacia_door\"}", entry.stack_data);
        assertEquals("Custom Door", entry.custom_item_name);
        assertEquals("customrecipe:custom_item/custom_door", entry.source_reference);
        assertEquals(2, entry.weight);
        assertEquals(1, entry.min_count);
        assertEquals(3, entry.max_count);
        assertTrue(preview.conditional());
    }

    @Test
    void loadedWeightedEnchantmentsRemainEditable() {
        LootTablePreview.Entry entry = new LootTablePreview.Entry(
                "minecraft:book", 1, 1, 1, 0, false, "", "", "", "item", "",
                "[]", "[{\"function\":\"customloottables:weighted_enchantments\",\"options\":[{"
                + "\"enchantment\":\"minecraft:mending\",\"chance\":40,\"level_weights\":[3]}]}]",
                "resource", List.of());
        LootTablePreview preview = new LootTablePreview("minecraft:chests/simple_dungeon", "chest",
                List.of("1"), List.of(entry), false, false, true);

        LootTableDefinition draft = LoadedLootTablesScreen.draftFromPreview(
                preview.tableId(), preview.type(), preview);

        assertEquals(1, draft.allEntries().getFirst().enchantments.size());
        assertEquals("minecraft:mending",
                draft.allEntries().getFirst().enchantments.getFirst().enchantment_id);
        assertEquals(40.0D, draft.allEntries().getFirst().enchantments.getFirst().chance);
        assertEquals(List.of(3), draft.allEntries().getFirst().enchantments.getFirst().level_weights);
    }

    @Test
    void originalPreviewWinsOverStaleEffectivePreviewAfterRestore() {
        LootTablePreview original = new LootTablePreview("minecraft:blocks/stone", "block", List.of("1"),
                List.of(new LootTablePreview.Entry("minecraft:cobblestone", 1, 1, 1, 0, true)),
                true, false, true);
        LootTablePreview staleEffective = new LootTablePreview("minecraft:blocks/stone", "block", List.of("1"),
                List.of(new LootTablePreview.Entry("minecraft:diamond_block", 1, 1, 1, 0, true)),
                true, false, true);

        assertSame(original, LoadedLootTablesScreen.originalOrEffective(original, staleEffective));
        assertSame(staleEffective, LoadedLootTablesScreen.originalOrEffective(
                LootTablePreview.unavailable("minecraft:blocks/stone"), staleEffective));
    }
}





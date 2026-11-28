package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LootPreviewScreenTest {
    @Test
    void replacePreviewUsesAnIndependentSnapshotWithAllMetadata() {
        LootTableDefinition draft = table("customloottables:new_table", "replace");
        draft.rolls = 3;
        LootEntryDefinition custom = new LootEntryDefinition();
        custom.item_id = "minecraft:diamond_axe";
        custom.weight = 7;
        custom.min_count = 2;
        custom.max_count = 5;
        custom.stack_data = "{\"id\":\"minecraft:diamond_axe\"}";
        custom.custom_item_name = "Mending Axe";
        custom.source_reference = "customrecipe:custom_item/mending_axe";
        draft.entries.add(custom);

        LootTableDefinition tableSnapshot = LootPreviewScreen.previewSnapshot(draft);
        LootPreviewScreen.PreviewPlan plan = LootPreviewScreen.PreviewPlan.from(tableSnapshot);

        assertFalse(plan.includeOriginal());
        assertNotSame(draft, tableSnapshot);
        assertEquals("customloottables:new_table", tableSnapshot.id);
        assertEquals(1, plan.customEntries().size());
        LootEntryDefinition snapshot = plan.customEntries().get(0);
        assertNotSame(custom, snapshot);
        assertEquals(7, snapshot.weight);
        assertEquals(2, snapshot.min_count);
        assertEquals(5, snapshot.max_count);
        assertEquals(custom.stack_data, snapshot.stack_data);
        assertEquals(custom.custom_item_name, snapshot.custom_item_name);
        assertEquals(custom.source_reference, snapshot.source_reference);

        draft.rolls = 1;
        custom.weight = 1;
        custom.stack_data = "";
        assertEquals(3, tableSnapshot.rolls);
        assertEquals(7, tableSnapshot.entries.get(0).weight);
        assertEquals(7, snapshot.weight);
        assertEquals("{\"id\":\"minecraft:diamond_axe\"}", snapshot.stack_data);
    }

    @Test
    void appendCombinesOriginalAndDraftWhileEmptyShowsNeither() {
        LootTableDefinition append = table("minecraft:chests/simple_dungeon", "append");
        append.entries.add(new LootEntryDefinition());
        LootPreviewScreen.PreviewPlan appendPlan = LootPreviewScreen.PreviewPlan.from(append);
        assertTrue(appendPlan.includeOriginal());
        assertEquals(1, appendPlan.customEntries().size());

        LootTableDefinition empty = table("minecraft:chests/simple_dungeon", "empty");
        empty.entries.add(new LootEntryDefinition());
        LootPreviewScreen.PreviewPlan emptyPlan = LootPreviewScreen.PreviewPlan.from(empty);
        assertFalse(emptyPlan.includeOriginal());
        assertTrue(emptyPlan.customEntries().isEmpty());
    }

    private static LootTableDefinition table(String id, String mode) {
        LootTableDefinition table = new LootTableDefinition();
        table.id = id;
        table.mode = mode;
        table.type = "chest";
        return table;
    }
}

package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LootPreviewScreenTest {
    @Test
    void previewSnapshotKeepsExactDraftIdAndDeepCopiesEntries() {
        LootTableDefinition draft = draft("modid:new_table", "replace");

        LootTableDefinition snapshot = LootPreviewScreen.snapshotDraft(draft);
        draft.id = "modid:changed_after_open";
        draft.entries.get(0).stack_data = "changed";

        assertEquals("modid:new_table", snapshot.id);
        assertEquals("custom-stack", snapshot.entries.get(0).stack_data);
        assertNotSame(draft.entries.get(0), snapshot.entries.get(0));
    }

    @Test
    void appendCombinesOriginalAndDraftWithCompleteMetadata() {
        LootTableDefinition draft = draft("minecraft:chests/simple_dungeon", "append");

        List<LootEntryDefinition> entries = LootPreviewScreen.snapshotEntries(draft, originalPreview());

        assertEquals(2, entries.size());
        assertEquals("minecraft:apple", entries.get(0).item_id);
        assertEquals("original-stack", entries.get(0).stack_data);
        assertEquals(2, entries.get(0).weight);
        assertEquals(1, entries.get(0).min_count);
        assertEquals(3, entries.get(0).max_count);
        assertEquals("minecraft:diamond_axe", entries.get(1).item_id);
        assertEquals("custom-stack", entries.get(1).stack_data);
        assertEquals("Mending Axe", entries.get(1).custom_item_name);
        assertEquals("customrecipe:custom_item/mending_axe", entries.get(1).source_reference);
        assertEquals(5, entries.get(1).weight);
        assertEquals(2, entries.get(1).min_count);
        assertEquals(4, entries.get(1).max_count);
    }

    @Test
    void replaceUsesOnlyDraftAndEmptyUsesNoFallback() {
        LootTableDefinition replace = draft("minecraft:chests/simple_dungeon", "replace");
        LootTableDefinition empty = draft("minecraft:chests/simple_dungeon", "empty");

        assertEquals(List.of("minecraft:diamond_axe"), LootPreviewScreen.snapshotEntries(replace, originalPreview())
                .stream().map(entry -> entry.item_id).toList());
        assertTrue(LootPreviewScreen.snapshotEntries(empty, originalPreview()).isEmpty());
    }

    private static LootTableDefinition draft(String id, String mode) {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:diamond_axe";
        entry.stack_data = "custom-stack";
        entry.custom_item_name = "Mending Axe";
        entry.source_reference = "customrecipe:custom_item/mending_axe";
        entry.weight = 5;
        entry.min_count = 2;
        entry.max_count = 4;
        LootTableDefinition draft = new LootTableDefinition();
        draft.id = id;
        draft.mode = mode;
        draft.rolls = 3;
        draft.entries.add(entry);
        return draft;
    }

    private static LootTablePreview originalPreview() {
        return new LootTablePreview("minecraft:chests/simple_dungeon", "chest", List.of("1"),
                List.of(new LootTablePreview.Entry("minecraft:apple", 2, 1, 3, 0, false,
                        "original-stack", "", "")), false, false, true);
    }
}

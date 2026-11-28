package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LootPreviewSnapshotTest {
    @Test
    void newIdentifierUsesOnlyTheUnsavedDraftWithoutFallback() {
        LootTableDefinition draft = draft("customloottables:new_table", "append");
        LootPreviewSnapshot snapshot = LootPreviewSnapshot.of(draft, null, null);

        assertEquals("customloottables:new_table", snapshot.table().id);
        assertFalse(snapshot.includesOriginal());
        assertEquals(List.of("minecraft:diamond"), itemIds(snapshot.possibleEntries()));
    }

    @Test
    void appendReplaceAndEmptyComposeTheExpectedSnapshot() {
        LootTablePreview.Entry original = new LootTablePreview.Entry("minecraft:apple", 3, 2, 4,
                1, true, "{\"source\":\"vanilla\"}", "Named apple",
                "customrecipe:custom_item/apple");
        LootTablePreview source = preview("minecraft:chests/simple_dungeon",
                new ArrayList<>(List.of(original)));

        LootPreviewSnapshot append = LootPreviewSnapshot.of(draft(source.tableId(), "append"), source, source);
        assertTrue(append.includesOriginal());
        assertEquals(List.of("minecraft:apple", "minecraft:diamond"), itemIds(append.possibleEntries()));
        assertEquals("customrecipe:custom_item/apple", append.possibleEntries().get(0).sourceReference());
        assertEquals("draft data", append.possibleEntries().get(1).stackData());
        assertEquals("Draft diamond", append.possibleEntries().get(1).customItemName());
        assertEquals("customrecipe:custom_item/diamond", append.possibleEntries().get(1).sourceReference());

        LootPreviewSnapshot replace = LootPreviewSnapshot.of(draft(source.tableId(), "replace"), source, source);
        assertFalse(replace.includesOriginal());
        assertEquals(List.of("minecraft:diamond"), itemIds(replace.possibleEntries()));

        LootPreviewSnapshot empty = LootPreviewSnapshot.of(draft(source.tableId(), "empty"), source, source);
        assertFalse(empty.includesOriginal());
        assertFalse(empty.includesDraft());
        assertTrue(empty.possibleEntries().isEmpty());
    }

    @Test
    void captureIsDeepAndKeepsTableAndEntryMetadata() {
        LootTableDefinition draft = draft("modid:exact/id", "append");
        List<LootTablePreview.Entry> originalEntries = new ArrayList<>(List.of(
                new LootTablePreview.Entry("minecraft:apple", 1, 1, 1, 0, false)));
        LootTablePreview source = preview(draft.id, originalEntries);
        LootPreviewSnapshot snapshot = LootPreviewSnapshot.of(draft, source, source);

        draft.id = "minecraft:chests/simple_dungeon";
        draft.entries.get(0).item_id = "minecraft:emerald";
        originalEntries.clear();

        LootTableDefinition captured = snapshot.table();
        assertEquals("modid:exact/id", captured.id);
        assertEquals("append", captured.mode);
        assertEquals("chest", captured.type);
        assertEquals(4, captured.rolls);
        assertEquals(Boolean.TRUE, captured.global_auto_add);
        assertEquals("library:source", captured.global_library_source_id);
        assertEquals(List.of("minecraft:apple", "minecraft:diamond"), itemIds(snapshot.possibleEntries()));
    }

    private static LootTableDefinition draft(String id, String mode) {
        LootTableDefinition table = new LootTableDefinition();
        table.id = id;
        table.mode = mode;
        table.type = "chest";
        table.rolls = 4;
        table.global_auto_add = Boolean.TRUE;
        table.global_library_source_id = "library:source";
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:diamond";
        entry.weight = 7;
        entry.min_count = 2;
        entry.max_count = 5;
        entry.stack_data = "draft data";
        entry.custom_item_name = "Draft diamond";
        entry.source_reference = "customrecipe:custom_item/diamond";
        table.entries.add(entry);
        return table;
    }

    private static LootTablePreview preview(String id, List<LootTablePreview.Entry> entries) {
        return new LootTablePreview(id, "chest", new ArrayList<>(List.of("1–2")), entries,
                true, false, true);
    }

    private static List<String> itemIds(List<LootTablePreview.Entry> entries) {
        return entries.stream().map(LootTablePreview.Entry::itemId).toList();
    }
}

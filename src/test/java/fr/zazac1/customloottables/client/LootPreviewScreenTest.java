package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class LootPreviewScreenTest {
    @Test
    void previewUsesADeepSnapshotOfTheUnsavedDraft() {
        LootTableDefinition draft = new LootTableDefinition();
        draft.id = "customloottables:instant_preview";
        draft.mode = "replace";
        draft.rolls = 3;
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:paper";
        entry.weight = 7;
        entry.min_count = 2;
        entry.max_count = 5;
        entry.stack_data = "{\"id\":\"minecraft:paper\",\"count\":2}";
        entry.custom_item_name = "Recipe paper";
        entry.source_reference = "customrecipe:custom_item/recipe_paper";
        draft.entries.add(entry);

        LootTableDefinition snapshot = LootPreviewScreen.previewSnapshot(draft);
        draft.entries.getFirst().weight = 99;
        draft.entries.getFirst().stack_data = "changed";

        assertEquals("customloottables:instant_preview", snapshot.id);
        assertEquals(3, snapshot.rolls);
        assertEquals(7, snapshot.entries.getFirst().weight);
        assertEquals(2, snapshot.entries.getFirst().min_count);
        assertEquals(5, snapshot.entries.getFirst().max_count);
        assertEquals("{\"id\":\"minecraft:paper\",\"count\":2}",
                snapshot.entries.getFirst().stack_data);
        assertEquals("Recipe paper", snapshot.entries.getFirst().custom_item_name);
        assertEquals("customrecipe:custom_item/recipe_paper",
                snapshot.entries.getFirst().source_reference);
    }

    @Test
    void previewModeSelectsOnlyTheExactOriginalAndDraftSources() {
        LootTableDefinition draft = new LootTableDefinition();

        draft.mode = "append";
        assertEquals(new LootPreviewScreen.PreviewSources(false, true),
                LootPreviewScreen.previewSources(draft, false));
        assertEquals(new LootPreviewScreen.PreviewSources(true, true),
                LootPreviewScreen.previewSources(draft, true));

        draft.mode = "replace";
        assertEquals(new LootPreviewScreen.PreviewSources(false, true),
                LootPreviewScreen.previewSources(draft, true));

        draft.mode = "empty";
        assertEquals(new LootPreviewScreen.PreviewSources(false, false),
                LootPreviewScreen.previewSources(draft, true));
    }
}





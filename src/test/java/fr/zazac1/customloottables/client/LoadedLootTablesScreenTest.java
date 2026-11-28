package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

final class LoadedLootTablesScreenTest {
    @Test
    void editDraftIsASimplifiedUninstalledReplacement() {
        LootTablePreview.Entry source = new LootTablePreview.Entry(
                "minecraft:diamond_axe", 3, 0, 4, 0, true,
                "{\"id\":\"minecraft:diamond_axe\"}", "Mending Axe",
                "customrecipe:custom_item/mending_axe");
        LootTablePreview preview = new LootTablePreview(
                "minecraft:chests/simple_dungeon", "chest", Java8.list("1-3"),
                Java8.list(source), true, false, true);

        LootTableDefinition draft = LoadedLootTablesScreen.createEditDraft(
                preview.tableId(), preview.type(), preview);

        assertEquals("minecraft:chests/simple_dungeon", draft.id);
        assertEquals("chest", draft.type);
        assertEquals("replace", draft.mode);
        assertEquals(1, draft.rolls);
        assertEquals(1, draft.entries.size());
        assertEquals("minecraft:diamond_axe", draft.entries.get(0).item_id);
        assertEquals("{\"id\":\"minecraft:diamond_axe\"}", draft.entries.get(0).stack_data);
        assertEquals("Mending Axe", draft.entries.get(0).custom_item_name);
        assertEquals("customrecipe:custom_item/mending_axe", draft.entries.get(0).source_reference);
        assertEquals(3, draft.entries.get(0).weight);
        assertEquals(1, draft.entries.get(0).min_count);
        assertEquals(4, draft.entries.get(0).max_count);
        assertNotSame(source, draft.entries.get(0));
    }
}

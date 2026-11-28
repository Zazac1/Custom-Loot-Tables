package fr.zazac1.customloottables;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

final class BulkLootTableEditorTest {
    @Test void removalKeepsAffectedPoolVisibleButEmpty() {
        LootTableDefinition table = new LootTableDefinition(); table.mode = "replace";
        table.pools.add(pool("minecraft:leather")); table.pools.add(pool("minecraft:beef"));
        assertEquals(1, BulkLootTableEditor.removeItemPreservingEmptyPools(table, "minecraft:beef"));
        assertEquals(2, table.pools.size()); assertTrue(table.pools.get(1).entries.isEmpty());
    }

    @Test void removesDirectAndGroupedItemsWithoutExpandingTags() {
        LootTableDefinition table = new LootTableDefinition(); LootPoolDefinition pool = pool("minecraft:diamond");
        LootEntryDefinition group = new LootEntryDefinition(); group.entry_type = "alternatives"; group.item_id = "";
        group.raw_json = "{\"type\":\"minecraft:alternatives\",\"children\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond\"},{\"type\":\"minecraft:tag\",\"name\":\"c:gems\"}]}";
        pool.entries.add(group); table.pools.add(pool);
        assertEquals(2, BulkLootTableEditor.removeItem(table, "minecraft:diamond"));
        assertEquals("minecraft:tag", new JsonParser().parse(group.raw_json).getAsJsonObject().getAsJsonArray("children").get(0).getAsJsonObject().get("type").getAsString());
    }

    @Test void expandsAffectedTagWithoutRemovedMember() {
        LootTableDefinition table = new LootTableDefinition(); LootPoolDefinition pool = new LootPoolDefinition();
        LootEntryDefinition tag = new LootEntryDefinition(); tag.entry_type = "tag"; tag.item_id = ""; tag.weight = 4; tag.source_reference = "#c:gems";
        tag.raw_json = "{\"type\":\"minecraft:tag\",\"name\":\"c:gems\",\"weight\":4}"; pool.entries.add(tag); table.pools.add(pool);
        LootTablePreview preview = new LootTablePreview("test:gems", "generic", List.of("1"), List.of(
                new LootTablePreview.Entry("minecraft:diamond", 4, 1, 1, 0, false, "", "", "#c:gems"),
                new LootTablePreview.Entry("minecraft:emerald", 4, 1, 1, 0, false, "", "", "#c:gems")), false, false, true);
        assertEquals(1, BulkLootTableEditor.removeItem(table, "minecraft:diamond", preview));
        assertEquals("minecraft:emerald", pool.entries.get(0).item_id); assertEquals(4, pool.entries.get(0).weight);
    }

    private static LootPoolDefinition pool(String itemId) {
        LootPoolDefinition pool = new LootPoolDefinition(); LootEntryDefinition entry = new LootEntryDefinition(); entry.item_id = itemId; pool.entries.add(entry); return pool;
    }
}

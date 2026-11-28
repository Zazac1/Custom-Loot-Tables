package fr.zazac1.customloottables;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;

final class BulkLootTableEditorTest {
    @Test
    void previewRemovalCanKeepTheAffectedPoolVisibleButEmpty() {
        LootTableDefinition table = new LootTableDefinition();
        table.mode = "replace";
        LootPoolDefinition leather = new LootPoolDefinition();
        LootEntryDefinition leatherEntry = new LootEntryDefinition();
        leatherEntry.item_id = "minecraft:leather";
        leather.entries.add(leatherEntry);
        LootPoolDefinition beef = new LootPoolDefinition();
        LootEntryDefinition beefEntry = new LootEntryDefinition();
        beefEntry.item_id = "minecraft:beef";
        beef.entries.add(beefEntry);
        table.pools.add(leather);
        table.pools.add(beef);

        assertEquals(1, BulkLootTableEditor.removeItemPreservingEmptyPools(table, "minecraft:beef"));
        assertEquals(2, table.pools.size());
        assertEquals(1, table.pools.getFirst().entries.size());
        assertTrue(table.pools.get(1).entries.isEmpty());
    }

    @Test
    void removesDirectItemsAndItemsInsideGroupsWithoutExpandingTags() {
        LootTableDefinition table = new LootTableDefinition();
        table.mode = "replace";
        LootPoolDefinition pool = new LootPoolDefinition();
        LootEntryDefinition direct = new LootEntryDefinition();
        direct.item_id = "minecraft:diamond";
        LootEntryDefinition group = new LootEntryDefinition();
        group.entry_type = "alternatives";
        group.item_id = "";
        group.raw_json = """
                {"type":"minecraft:alternatives","children":[
                  {"type":"minecraft:item","name":"minecraft:diamond"},
                  {"type":"minecraft:tag","name":"c:gems"}
                ]}
                """;
        pool.entries.add(direct);
        pool.entries.add(group);
        table.pools.add(pool);

        assertEquals(2, BulkLootTableEditor.removeItem(table, "minecraft:diamond"));
        assertEquals(1, pool.entries.size());
        var children = JsonParser.parseString(group.raw_json).getAsJsonObject().getAsJsonArray("children");
        assertEquals(1, children.size());
        assertEquals("minecraft:tag", children.get(0).getAsJsonObject().get("type").getAsString());
    }

    @Test
    void removesExplicitEnchantmentsButKeepsUnrelatedRules() {
        LootTableDefinition table = new LootTableDefinition();
        LootEntryDefinition book = new LootEntryDefinition();
        book.item_id = "minecraft:book";
        book.raw_json = """
                {"type":"minecraft:item","name":"minecraft:book","functions":[
                  {"function":"minecraft:enchant_randomly","options":["minecraft:mending","minecraft:swift_sneak"]},
                  {"function":"minecraft:set_count","count":2}
                ]}
                """;
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.entries.add(book);
        table.pools.add(pool);

        assertEquals(1, BulkLootTableEditor.removeEnchantment(table, "minecraft:mending"));
        var functions = JsonParser.parseString(book.raw_json).getAsJsonObject().getAsJsonArray("functions");
        assertEquals(2, functions.size());
        assertEquals("minecraft:swift_sneak", functions.get(0).getAsJsonObject()
                .getAsJsonArray("options").get(0).getAsString());
        assertFalse(book.raw_json.contains("minecraft:mending"));
    }

    @Test
    void expandsAnAffectedItemTagWithoutTheRemovedMember() {
        LootTableDefinition table = new LootTableDefinition();
        LootPoolDefinition pool = new LootPoolDefinition();
        LootEntryDefinition tag = new LootEntryDefinition();
        tag.entry_type = "tag";
        tag.item_id = "";
        tag.weight = 4;
        tag.source_reference = "#c:gems";
        tag.raw_json = "{\"type\":\"minecraft:tag\",\"name\":\"c:gems\",\"weight\":4}";
        pool.entries.add(tag);
        table.pools.add(pool);
        LootTablePreview preview = new LootTablePreview("test:gems", "generic", List.of("1"), List.of(
                new LootTablePreview.Entry("minecraft:diamond", 4, 1, 1, 0, false,
                        "", "", "#c:gems"),
                new LootTablePreview.Entry("minecraft:emerald", 4, 1, 1, 0, false,
                        "", "", "#c:gems")), false, false, true);

        assertEquals(1, BulkLootTableEditor.removeItem(table, "minecraft:diamond", preview));
        assertEquals(1, pool.entries.size());
        assertEquals("minecraft:emerald", pool.entries.getFirst().item_id);
        assertEquals(4, pool.entries.getFirst().weight);
    }

    @Test
    void disablingAnEnchantmentRestrictsUnboundedRandomEnchanting() {
        LootTableDefinition table = new LootTableDefinition();
        LootEntryDefinition book = new LootEntryDefinition();
        book.item_id = "minecraft:book";
        book.raw_json = "{\"type\":\"minecraft:item\",\"name\":\"minecraft:book\","
                + "\"functions\":[{\"function\":\"minecraft:enchant_randomly\"}]}";
        book.detected_enchantment_functions.add("enchant_randomly · all registry enchantments · 2 possible");
        book.detected_enchantment_functions.add("minecraft:mending · minecraft:unbreaking");
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.entries.add(book);
        table.pools.add(pool);

        assertEquals(1, BulkLootTableEditor.removeEnchantment(table, "minecraft:mending",
                List.of("minecraft:mending", "minecraft:unbreaking")));
        var function = JsonParser.parseString(book.raw_json).getAsJsonObject()
                .getAsJsonArray("functions").get(0).getAsJsonObject();
        assertEquals(1, function.getAsJsonArray("options").size());
        assertEquals("minecraft:unbreaking", function.getAsJsonArray("options").get(0).getAsString());
    }
}





package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LootPreviewScreenTest {
    @Test
    void previewPlanDeepCopiesAllEntryMetadata() {
        LootTableDefinition table = table("replace");
        LootEntryDefinition source = table.entries.get(0);
        LootPreviewScreen.PreviewPlan plan = LootPreviewScreen.PreviewPlan.from(table, true);

        LootEntryDefinition snapshot = plan.customEntries().get(0);
        assertNotSame(source, snapshot);
        assertEquals("minecraft:diamond_axe", snapshot.item_id);
        assertEquals("{stack}", snapshot.stack_data);
        assertEquals("Mending Axe", snapshot.custom_item_name);
        assertEquals("customrecipe:custom_item/mending_axe", snapshot.source_reference);
        assertEquals(3, snapshot.weight);
        assertEquals(2, snapshot.min_count);
        assertEquals(5, snapshot.max_count);

        source.stack_data = "changed";
        source.custom_item_name = "changed";
        assertEquals("{stack}", snapshot.stack_data);
        assertEquals("Mending Axe", snapshot.custom_item_name);
    }

    @Test
    void appendCombinesOriginalAndDraft() {
        LootPreviewScreen.PreviewPlan plan = LootPreviewScreen.PreviewPlan.from(table("append"), true);
        assertTrue(plan.includeOriginal());
        assertEquals(1, plan.customEntries().size());
    }

    @Test
    void replaceAndNewTablesUseOnlyTheDraft() {
        LootPreviewScreen.PreviewPlan existing = LootPreviewScreen.PreviewPlan.from(table("replace"), true);
        LootPreviewScreen.PreviewPlan newTable = LootPreviewScreen.PreviewPlan.from(table("append"), false);
        assertFalse(existing.includeOriginal());
        assertEquals(1, existing.customEntries().size());
        assertFalse(newTable.includeOriginal());
        assertEquals(1, newTable.customEntries().size());
    }

    @Test
    void emptyModeProducesNoDrops() {
        LootPreviewScreen.PreviewPlan plan = LootPreviewScreen.PreviewPlan.from(table("empty"), true);
        assertFalse(plan.includeOriginal());
        assertTrue(plan.customEntries().isEmpty());
    }

    private static LootTableDefinition table(String mode) {
        LootTableDefinition table = new LootTableDefinition();
        table.id = "modid:test";
        table.mode = mode;
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:diamond_axe";
        entry.stack_data = "{stack}";
        entry.custom_item_name = "Mending Axe";
        entry.source_reference = "customrecipe:custom_item/mending_axe";
        entry.weight = 3;
        entry.min_count = 2;
        entry.max_count = 5;
        table.entries.add(entry);
        return table;
    }
}

package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.LootTableDefinition;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BulkLootPreviewIndexTest {
    @Test
    void extractsExplicitEnchantmentsFromPreviewDescriptions() {
        assertEquals(Java8.list("minecraft:on_random_loot", "minecraft:mending", "example:wisdom"),
                BulkLootPreviewIndex.identifiers(
                        "enchant_randomly · #minecraft:on_random_loot · minecraft:mending · example:wisdom"));
    }

    @Test
    void nestedDropsAreIndexedAgainstTheTableThatCanActuallyBeEdited() {
        assertEquals("betterenchanting:essence",
                BulkLootPreviewIndex.editableTableId("betterenchanting:enchantment_loot",
                        "betterenchanting:essence"));
        assertEquals("betterenchanting:enchantment_loot",
                BulkLootPreviewIndex.editableTableId("betterenchanting:enchantment_loot",
                        "#betterenchanting:essences"));
        assertEquals("betterenchanting:enchantment_loot",
                BulkLootPreviewIndex.editableTableId("betterenchanting:enchantment_loot", ""));
    }

    @Test
    void refreshedBulkResultsRespectConfiguredReplacementModes() {
        LootTableDefinition replacement = new LootTableDefinition();
        replacement.mode = "replace";
        replacement.enabled = true;
        assertFalse(BulkLootChangesScreen.includesOriginalPreview(replacement));

        replacement.mode = "empty";
        assertFalse(BulkLootChangesScreen.includesOriginalPreview(replacement));

        replacement.mode = "append";
        assertTrue(BulkLootChangesScreen.includesOriginalPreview(replacement));

        replacement.enabled = false;
        replacement.mode = "replace";
        assertTrue(BulkLootChangesScreen.includesOriginalPreview(replacement));
    }
}

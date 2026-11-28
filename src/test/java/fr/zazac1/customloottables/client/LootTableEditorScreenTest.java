package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LootTableEditorScreenTest {
    @Test
    void newDraftStartsWithoutARealTableIdentifier() {
        assertEquals("", new LootTableDefinition().id);
    }

    @Test
    void tableSuggestionsFilterDeduplicateAndPrioritizeMatches() {
        List<String> available = Java8.list(
                "minecraft:chests/simple_dungeon",
                "modded:chests/castle",
                "other:simple_cache",
                "minecraft:chests/simple_dungeon",
                "not a valid id");

        assertEquals(Java8.list("other:simple_cache", "minecraft:chests/simple_dungeon"),
                LootTableEditorScreen.tableIdSuggestions(available, "simple"));
        assertEquals(Java8.list("minecraft:chests/simple_dungeon"),
                LootTableEditorScreen.tableIdSuggestions(available, "minecraft:"));
    }

    @Test
    void previewRequiresTheIdentifierCurrentlyEntered() {
        assertFalse(LootTableEditorScreen.isValidTableId(""));
        assertFalse(LootTableEditorScreen.isValidTableId("not a valid id"));
        assertFalse(LootTableEditorScreen.isValidTableId("stone"));
        assertFalse(LootTableEditorScreen.isValidTableId("customloottables:"));
        assertFalse(LootTableEditorScreen.isValidTableId(":missing_namespace"));
        assertFalse(LootTableEditorScreen.isValidTableId("minecraft:Uppercase"));
        assertTrue(LootTableEditorScreen.isValidTableId("minecraft:chests/simple_dungeon"));
        assertTrue(LootTableEditorScreen.isValidTableId("modid:new_table"));
    }

    @Test
    void firstAddedItemPrefixesOnlyAnEmptyFirstIdentifier() {
        assertEquals("customloottables:", LootTableEditorScreen.idAfterAddingItem("", 0));
        assertEquals("customloottables:already_typed",
                LootTableEditorScreen.idAfterAddingItem("customloottables:already_typed", 0));
        assertEquals("", LootTableEditorScreen.idAfterAddingItem("", 1));
    }

    @Test
    void clearingItemSearchNeverChangesOrRefocusesTheTableIdentifier() {
        for (String tableId : Java8.list("", "customloottables:", "customloottables:valid", "minecraft:chests/simple_dungeon")) {
            LootTableEditorScreen.SearchClearState cleared = LootTableEditorScreen.searchClearState(tableId);
            assertEquals("", cleared.query());
            assertEquals(0, cleared.suggestionScroll());
            assertFalse(cleared.restoreSearchFocus());
            assertEquals(tableId, cleared.tableId());
        }
    }

    @Test
    void autocompleteOcclusionUsesStrictRectangleIntersection() {
        assertTrue(LootTableEditorScreen.rectanglesIntersect(10, 10, 20, 20, 20, 20, 30, 30));
        assertFalse(LootTableEditorScreen.rectanglesIntersect(10, 10, 10, 10, 20, 20, 30, 30));
        assertFalse(LootTableEditorScreen.rectanglesIntersect(50, 10, 10, 10, 20, 20, 30, 30));
    }

    @Test
    void idSuggestionsOnlyOpenForFocusedPartialMatches() {
        List<String> available = Java8.list(
                "minecraft:chests/simple_dungeon",
                "minecraft:chests/stronghold_corridor");

        assertFalse(LootTableEditorScreen.shouldShowIdSuggestions(available, "chest", false));
        assertFalse(LootTableEditorScreen.shouldShowIdSuggestions(available, "", true));
        assertFalse(LootTableEditorScreen.shouldShowIdSuggestions(available, "missing", true));
        assertFalse(LootTableEditorScreen.shouldShowIdSuggestions(
                available, "minecraft:chests/simple_dungeon", true));
        assertTrue(LootTableEditorScreen.shouldShowIdSuggestions(available, "simple", true));
    }

    @Test
    void resetOnlyTargetsAnAlreadySavedCustomization() {
        LootTableDefinition existing = new LootTableDefinition();
        existing.id = "minecraft:chests/simple_dungeon";

        assertEquals(existing.id, LootTableEditorScreen.restorationId(existing));
        assertNull(LootTableEditorScreen.restorationId(null));
        assertTrue(LootTableEditorScreen.shouldShowResetButton(existing, false));
        assertTrue(LootTableEditorScreen.shouldShowResetButton(null, true));
        assertFalse(LootTableEditorScreen.shouldShowResetButton(null, false));
    }

    @Test
    void paletteUsesRegistryIdForNormalItemsAndSourceReferenceForCustomRecipeItems() {
        LootEntryDefinition normal = new LootEntryDefinition();
        normal.item_id = "minecraft:diamond_boots";
        assertEquals("minecraft:diamond_boots", LootTableEditorScreen.paletteDisplayId(normal));

        LootEntryDefinition custom = new LootEntryDefinition();
        custom.item_id = "minecraft:diamond_boots";
        custom.source_reference = "customrecipe:custom_item/p4_boots";
        assertEquals("customrecipe:custom_item/p4_boots", LootTableEditorScreen.paletteDisplayId(custom));

        org.junit.jupiter.api.Assertions.assertTrue(LootTableEditorScreen.paletteMatches(
                "diamond_boots", custom, "Bottes P4", "Diamond Boots"));
        org.junit.jupiter.api.Assertions.assertTrue(LootTableEditorScreen.paletteMatches(
                "p4_boots", custom, "Bottes P4", "Diamond Boots"));
        org.junit.jupiter.api.Assertions.assertTrue(LootTableEditorScreen.paletteMatches(
                "bottes", custom, "Bottes P4", "Diamond Boots"));
        org.junit.jupiter.api.Assertions.assertTrue(LootTableEditorScreen.paletteMatches(
                "diamond boots", custom, "Bottes P4", "Diamond Boots"));
    }
}

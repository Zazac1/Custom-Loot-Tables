package fr.zazac1.customloottables.client;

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
        List<String> available = List.of(
                "minecraft:chests/simple_dungeon",
                "modded:chests/castle",
                "other:simple_cache",
                "minecraft:chests/simple_dungeon",
                "not a valid id");

        assertEquals(List.of("other:simple_cache", "minecraft:chests/simple_dungeon"),
                LootTableEditorScreen.tableIdSuggestions(available, "simple"));
        assertEquals(List.of("minecraft:chests/simple_dungeon"),
                LootTableEditorScreen.tableIdSuggestions(available, "minecraft:"));
    }

    @Test
    void previewRequiresTheIdentifierCurrentlyEntered() {
        assertFalse(LootTableEditorScreen.canPreview(""));
        assertFalse(LootTableEditorScreen.canPreview("not a valid id"));
        assertFalse(LootTableEditorScreen.canPreview("customloottables:"));
        assertFalse(LootTableEditorScreen.canPreview("namespace:"));
        assertFalse(LootTableEditorScreen.canPreview(":path"));
        assertFalse(LootTableEditorScreen.canPreview("simple_dungeon"));
        assertFalse(LootTableEditorScreen.canPreview("NameSpace:path"));
        assertFalse(LootTableEditorScreen.canPreview("namespace:bad path"));
        assertTrue(LootTableEditorScreen.canPreview("minecraft:chests/simple_dungeon"));
        assertTrue(LootTableEditorScreen.canPreview("modid:new_table"));
    }

    @Test
    void resetIsHiddenOnlyForManualCreation() {
        assertFalse(LootTableEditorScreen.shouldShowReset(false, false));
        assertTrue(LootTableEditorScreen.shouldShowReset(true, false));
        assertTrue(LootTableEditorScreen.shouldShowReset(false, true));
    }

    @Test
    void searchClearPreservesTableIdAndDoesNotRequestFocus() {
        LootTableEditorScreen.SearchClearState state =
                LootTableEditorScreen.searchClearState("customloottables:kept");

        assertEquals("", state.query());
        assertEquals(0, state.suggestionScroll());
        assertFalse(state.restoreSearchFocus());
        assertEquals("customloottables:kept", state.tableId());
    }

    @Test
    void firstAddedItemInitializesOnlyABlankNewIdentifier() {
        assertEquals("customloottables:", LootTableEditorScreen.idAfterAddingItem("", 0));
        assertEquals("customloottables:", LootTableEditorScreen.idAfterAddingItem("   ", 0));
        assertEquals("", LootTableEditorScreen.idAfterAddingItem("", 1));
        assertEquals("modid:chosen", LootTableEditorScreen.idAfterAddingItem("modid:chosen", 0));
    }

    @Test
    void idSuggestionsOnlyOpenForFocusedPartialMatches() {
        List<String> available = List.of(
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
    }

    @Test
    void paletteUsesRegistryIdentifierForNormalItems() {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "examplemod:polished_boots";

        assertEquals("examplemod:polished_boots", LootTableEditorScreen.paletteIdentifier(entry));
    }

    @Test
    void paletteUsesCustomRecipeReferenceForSavedItems() {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:diamond_boots";
        entry.custom_item_name = "Bottes P4";
        entry.source_reference = "customrecipe:custom_item/p4_boots";

        assertEquals("customrecipe:custom_item/p4_boots", LootTableEditorScreen.paletteIdentifier(entry));
    }
}

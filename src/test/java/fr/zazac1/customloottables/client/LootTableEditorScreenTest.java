package fr.zazac1.customloottables.client;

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
        assertFalse(LootTableEditorScreen.isValidTableId(""));
        assertFalse(LootTableEditorScreen.isValidTableId("customloottables:"));
        assertFalse(LootTableEditorScreen.isValidTableId("namespace:"));
        assertFalse(LootTableEditorScreen.isValidTableId(":path"));
        assertFalse(LootTableEditorScreen.isValidTableId("path_without_namespace"));
        assertFalse(LootTableEditorScreen.isValidTableId("namespace:path:extra"));
        assertFalse(LootTableEditorScreen.isValidTableId("NameSpace:path"));
        assertFalse(LootTableEditorScreen.isValidTableId("not a valid id"));
        assertTrue(LootTableEditorScreen.isValidTableId("minecraft:chests/simple_dungeon"));
        assertTrue(LootTableEditorScreen.isValidTableId("modid:new_table"));
    }

    @Test
    void previewButtonAndHandlerShareStrictIdentifierValidation() {
        assertFalse(LootTableEditorScreen.canPreview(""));
        assertFalse(LootTableEditorScreen.canPreview("customloottables:"));
        assertFalse(LootTableEditorScreen.canPreview("invalid"));
        assertTrue(LootTableEditorScreen.canPreview("customloottables:valid"));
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
    void overlayIntersectionOnlySuppressesActuallyCoveredContent() {
        assertTrue(LootTableEditorScreen.rectanglesIntersect(10, 10, 40, 20,
                20, 20, 40, 40));
        assertFalse(LootTableEditorScreen.rectanglesIntersect(10, 10, 40, 10,
                10, 20, 40, 10));
        assertFalse(LootTableEditorScreen.rectanglesIntersect(0, 0, 5, 5,
                6, 6, 5, 5));
    }

    @Test
    void resetOnlyTargetsAnAlreadySavedCustomization() {
        LootTableDefinition existing = new LootTableDefinition();
        existing.id = "minecraft:chests/simple_dungeon";

        assertEquals(existing.id, LootTableEditorScreen.restorationId(existing));
        assertNull(LootTableEditorScreen.restorationId(null));
    }

    @Test
    void resetActionOnlyExistsWhenThereIsSomethingToRestore() {
        assertFalse(LootTableEditorScreen.shouldShowReset(false, false),
                "manual creation must not add an invisible or focusable reset widget");
        assertTrue(LootTableEditorScreen.shouldShowReset(true, false),
                "an existing customization can be restored");
        assertTrue(LootTableEditorScreen.shouldShowReset(false, true),
                "loaded-table drafts can be abandoned in favor of their original table");
    }

    @Test
    void firstItemOnlyInitializesAnEmptyIdentifierWithTheModPrefix() {
        assertEquals("customloottables:", LootTableEditorScreen.idAfterAddingItem("", 0));
        assertEquals("customloottables:already_typed",
                LootTableEditorScreen.idAfterAddingItem("customloottables:already_typed", 0));
        assertEquals("", LootTableEditorScreen.idAfterAddingItem("", 1));
    }

    @Test
    void clearingItemSearchPreservesEveryTableIdentifierState() {
        for (String tableId : List.of("", "customloottables:", "customloottables:valid", "minecraft:chests/simple_dungeon")) {
            LootTableEditorScreen.SearchClearState cleared = LootTableEditorScreen.searchClearState(tableId);
            assertEquals("", cleared.query());
            assertEquals(0, cleared.suggestionScroll());
            assertFalse(cleared.restoreSearchFocus());
            assertEquals(tableId, cleared.tableId());
        }
    }

    @Test
    void emptyIdentifierStaysEmptyAcrossItemSearchClearsAndEditorReinitialization() {
        LootTableDefinition draft = new LootTableDefinition();

        LootTableEditorScreen.SearchClearState cleared = LootTableEditorScreen.searchClearState(draft.id);
        draft.id = cleared.tableId();

        assertEquals("", draft.id);
        assertEquals("", new LootTableDefinition().id);
        assertEquals("customloottables:", LootTableEditorScreen.idAfterAddingItem(draft.id, 0));
    }
}

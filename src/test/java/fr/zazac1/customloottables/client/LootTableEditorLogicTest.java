package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootTableDefinition;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LootTableEditorLogicTest {
    @Test
    void newDefinitionStartsWithoutARealIdentifier() {
        assertEquals("", new LootTableDefinition().id);
    }

    @Test
    void firstItemPrefixesOnlyAnEmptyNewTableIdentifier() {
        assertEquals("customloottables:", LootTableEditorScreen.idAfterAddingItem("", 0));
        assertEquals("minecraft:blocks/acacia_door",
                LootTableEditorScreen.idAfterAddingItem("minecraft:blocks/acacia_door", 0));
        assertEquals("", LootTableEditorScreen.idAfterAddingItem("", 1));
    }

    @Test
    void clearingSearchPreservesTheTableIdentifier() {
        LootTableEditorScreen.SearchClearState state =
                LootTableEditorScreen.searchClearState("customloottables:kept");
        assertEquals("", state.query());
        assertEquals(0, state.suggestionScroll());
        assertFalse(state.restoreSearchFocus());
        assertEquals("customloottables:kept", state.tableId());
    }

    @Test
    void suggestionsFilterDuplicatesAndRequireFocus() {
        List<String> available = Arrays.asList(
                "minecraft:chests/simple_dungeon",
                "minecraft:blocks/acacia_door",
                "minecraft:chests/simple_dungeon");
        assertEquals(Arrays.asList("minecraft:blocks/acacia_door"),
                LootTableEditorScreen.tableIdSuggestions(available, "acacia"));
        assertFalse(LootTableEditorScreen.shouldShowIdSuggestions(available, "acacia", false));
        assertTrue(LootTableEditorScreen.shouldShowIdSuggestions(available, "acacia", true));
    }

    @Test
    void previewRequiresACompleteNamespacedIdentifier() {
        assertFalse(LootTableEditorScreen.canPreview(""));
        assertFalse(LootTableEditorScreen.canPreview("customloottables:"));
        assertFalse(LootTableEditorScreen.canPreview("stone"));
        assertTrue(LootTableEditorScreen.canPreview("minecraft:chests/simple_dungeon"));
        assertTrue(LootTableEditorScreen.canPreview("modid:custom/table"));
    }
}

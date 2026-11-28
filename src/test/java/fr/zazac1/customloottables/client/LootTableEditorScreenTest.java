package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LootTableEditorScreenTest {
    @Test
    void createDraftStartsWithAnEmptyIdentifier() {
        assertEquals("", LootTableEditorScreen.initialDraft(null).id);

        LootTableDefinition existing = new LootTableDefinition();
        existing.id = "modid:existing";
        LootTableDefinition copy = LootTableEditorScreen.initialDraft(existing);
        assertEquals("modid:existing", copy.id);
        assertNotSame(existing, copy);
    }

    @Test
    void identifierSuggestionsFilterDeduplicateAndPrioritizePrefixes() {
        List<String> suggestions = LootTableEditorScreen.tableIdSuggestions(List.of(
                "minecraft:chests/simple_dungeon",
                "chests:bonus",
                "other:chests/rare",
                "minecraft:blocks/stone",
                "chests:bonus",
                "not a valid id"), "chests");

        assertEquals(List.of(
                "chests:bonus",
                "minecraft:chests/simple_dungeon",
                "other:chests/rare"), suggestions);
    }

    @Test
    void previewRequiresTheCurrentNonBlankValidIdentifier() {
        assertFalse(LootTableEditorScreen.isValidTableId(""));
        assertFalse(LootTableEditorScreen.isValidTableId("not a valid id"));
        assertFalse(LootTableEditorScreen.isValidTableId("customloottables:"));
        assertFalse(LootTableEditorScreen.isValidTableId("namespace:"));
        assertFalse(LootTableEditorScreen.isValidTableId(":path"));
        assertFalse(LootTableEditorScreen.isValidTableId("simple_dungeon"));
        assertFalse(LootTableEditorScreen.isValidTableId("NameSpace:path"));
        assertFalse(LootTableEditorScreen.isValidTableId("namespace:bad path"));
        assertTrue(LootTableEditorScreen.isValidTableId("minecraft:chests/simple_dungeon"));
        assertTrue(LootTableEditorScreen.isValidTableId("modid:new_table"));
    }

    @Test
    void firstAddedItemInitializesOnlyABlankNewIdentifier() {
        assertEquals("customloottables:", LootTableEditorScreen.idAfterAddingItem("", 0));
        assertEquals("customloottables:", LootTableEditorScreen.idAfterAddingItem("   ", 0));
        assertEquals("", LootTableEditorScreen.idAfterAddingItem("", 1));
        assertEquals("modid:chosen", LootTableEditorScreen.idAfterAddingItem("modid:chosen", 0));
    }

    @Test
    void identifierDropdownOnlyOpensForFocusedUsefulPartialMatches() {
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
    void resetOnlyRestoresAnExistingCustomization() {
        assertNull(LootTableEditorScreen.restorationId(null));
        LootTableDefinition existing = new LootTableDefinition();
        existing.id = "minecraft:chests/simple_dungeon";
        assertEquals(existing.id, LootTableEditorScreen.restorationId(existing));
        assertFalse(LootTableEditorScreen.hasResetAction(null, false));
        assertTrue(LootTableEditorScreen.hasResetAction(existing, false));
        assertTrue(LootTableEditorScreen.hasResetAction(null, true));
    }

    @Test
    void paletteUsesCustomRecipeReferenceBeforeUnderlyingItemId() {
        LootEntryDefinition normal = new LootEntryDefinition();
        normal.item_id = "minecraft:diamond";
        assertEquals("minecraft:diamond", LootTableEditorScreen.paletteIdentifier(normal));

        LootEntryDefinition custom = new LootEntryDefinition();
        custom.item_id = "minecraft:paper";
        custom.source_reference = "customrecipe:custom_item/ruby";
        assertEquals("customrecipe:custom_item/ruby", LootTableEditorScreen.paletteIdentifier(custom));
    }
}

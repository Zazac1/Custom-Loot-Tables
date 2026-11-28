package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTargetConfig;
import fr.zazac1.customloottables.LootPoolDefinition;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
    void liveEntryNumbersAreClampedWhileTyping() {
        assertEquals(1, LootTableEditorScreen.parse("", 1, 99));
        assertEquals(12, LootTableEditorScreen.parse("12", 1, 99));
        assertEquals(99, LootTableEditorScreen.parse("120", 1, 99));
    }

    @Test
    void firstItemPrefixesOnlyAnEmptyNewTableIdentifier() {
        assertEquals("customloottables:", LootTableEditorScreen.idAfterFirstItem(true, "", 0));
        assertEquals("minecraft:blocks/acacia_door",
                LootTableEditorScreen.idAfterFirstItem(true, "minecraft:blocks/acacia_door", 0));
        assertEquals("", LootTableEditorScreen.idAfterFirstItem(true, "", 1));
        assertEquals("", LootTableEditorScreen.idAfterFirstItem(false, "", 0));
    }

    @Test
    void clearingItemSearchPreservesEveryTableIdentifierState() {
        for (String id : Java8.list(
                "",
                "customloottables:",
                "customloottables:valid_name",
                "minecraft:blocks/acacia_door")) {
            LootTableEditorScreen.SearchClearState cleared = LootTableEditorScreen.searchClearState(id);
            assertEquals("", cleared.query());
            assertEquals(0, cleared.suggestionScroll());
            assertFalse(cleared.restoreSearchFocus());
            assertEquals(id, cleared.tableId());
        }
    }

    @Test
    void tableIdFieldHasNoTranslatedPlaceholder() throws IOException {
        for (String language : Java8.list("en_us", "fr_fr")) {
            try (var stream = getClass().getResourceAsStream(
                    "/assets/customloottables/lang/" + language + ".json")) {
                String translations = new String(Java8.readAllBytes(stream), StandardCharsets.UTF_8);
                assertFalse(translations.contains("customloottables.editor.id_placeholder"));
                assertFalse(translations.contains("minecraft:chests/simple_dungeon"));
            }
        }
    }

    @Test
    void resetActionFollowsTheEditorOrigin() {
        assertFalse(LootTableEditorScreen.shouldShowReset(false, false),
                "pure manual creation has nothing to restore");
        assertTrue(LootTableEditorScreen.shouldShowReset(true, false),
                "an existing customization can be restored");
        assertTrue(LootTableEditorScreen.shouldShowReset(false, true),
                "a draft imported from the loaded-table catalogue can restore its original");
    }

    @Test
    void previewUsesADeepSnapshotOfTheUnsavedDraft() {
        LootTableDefinition draft = new LootTableDefinition();
        draft.id = "customloottables:instant_preview";
        draft.mode = "replace";
        draft.rolls = 3;
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:paper";
        entry.weight = 7;
        entry.min_count = 2;
        entry.max_count = 5;
        entry.stack_data = "{\"id\":\"minecraft:paper\",\"count\":2}";
        entry.custom_item_name = "Recipe paper";
        entry.source_reference = "customrecipe:custom_item/recipe_paper";
        draft.entries.add(entry);

        LootTableDefinition snapshot = LootPreviewScreen.previewSnapshot(draft);
        draft.entries.get(0).weight = 99;

        assertEquals("customloottables:instant_preview", snapshot.id);
        assertEquals(3, snapshot.rolls);
        assertEquals(7, snapshot.entries.get(0).weight);
        assertEquals(2, snapshot.entries.get(0).min_count);
        assertEquals(5, snapshot.entries.get(0).max_count);
        assertEquals("{\"id\":\"minecraft:paper\",\"count\":2}",
                snapshot.entries.get(0).stack_data);
        assertEquals("Recipe paper", snapshot.entries.get(0).custom_item_name);
        assertEquals("customrecipe:custom_item/recipe_paper",
                snapshot.entries.get(0).source_reference);
    }

    @Test
    void editorDisplaysPreservedRangesInsteadOfTheSimplifiedFallback() {
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.rolls = 1;
        pool.rolls_json = "{\"type\":\"minecraft:uniform\",\"min\":4,\"max\":10}";

        assertEquals("4–10", LootTableEditorScreen.currentRollsText(pool));

        pool.rolls = 3;
        pool.rolls_modified = true;
        assertEquals("3", LootTableEditorScreen.currentRollsText(pool),
                "legacy constant edits must keep priority over an old preserved provider");
    }

    @Test
    void previewModeSelectsOriginalAndUnsavedDraftSources() {
        LootTableDefinition draft = new LootTableDefinition();

        draft.mode = "append";
        assertEquals(new LootPreviewScreen.PreviewSources(false, true),
                LootPreviewScreen.previewSources(draft, false));
        assertEquals(new LootPreviewScreen.PreviewSources(true, true),
                LootPreviewScreen.previewSources(draft, true));

        draft.mode = "replace";
        assertEquals(new LootPreviewScreen.PreviewSources(false, true),
                LootPreviewScreen.previewSources(draft, true));

        draft.mode = "empty";
        assertEquals(new LootPreviewScreen.PreviewSources(false, false),
                LootPreviewScreen.previewSources(draft, true));
    }

    @Test
    void tableIdSuggestionsFilterDeduplicateAndPrioritizeExactMatches() {
        List<String> suggestions = LootTableEditorScreen.tableIdSuggestions(Java8.list(
                "minecraft:chests/simple_dungeon",
                "minecraft:blocks/acacia_door",
                "minecraft:chests/simple_dungeon",
                "modded:chests/simple_dungeon"), "minecraft:chests/simple_dungeon");

        assertEquals(Java8.list("minecraft:chests/simple_dungeon"), suggestions);
        assertEquals(Java8.list("minecraft:blocks/acacia_door"),
                LootTableEditorScreen.tableIdSuggestions(
                        Java8.list("minecraft:chests/simple_dungeon", "minecraft:blocks/acacia_door"), "acacia"));
    }

    @Test
    void autocompleteOnlyOpensForFocusedPartialNonEmptyMatches() {
        List<String> available = Java8.list(
                "minecraft:blocks/acacia_door",
                "minecraft:blocks/acacia_trapdoor");

        assertFalse(LootTableEditorScreen.shouldShowTableIdSuggestions(available, "", true));
        assertFalse(LootTableEditorScreen.shouldShowTableIdSuggestions(available, "acacia", false));
        assertFalse(LootTableEditorScreen.shouldShowTableIdSuggestions(
                available, "minecraft:blocks/acacia_door", true));
        assertFalse(LootTableEditorScreen.shouldShowTableIdSuggestions(available, "missing", true));
        assertTrue(LootTableEditorScreen.shouldShowTableIdSuggestions(available, "acacia", true));
    }

    @Test
    void enchantmentSearchIgnoresIdentifiersPunctuationAndCursorLikeUnderscores() {
        assertEquals("mending", EnchantmentEditorScreen.searchable("Mending_"));
        assertEquals("minecraftmending", EnchantmentEditorScreen.searchable("minecraft:mending"));
        assertTrue(EnchantmentEditorScreen.searchable("minecraft:mending")
                .contains(EnchantmentEditorScreen.searchable("mending_")));
    }

    @Test
    void autocompleteOcclusionOnlySuppressesIntersectingContent() {
        assertTrue(LootTableEditorScreen.rectanglesIntersect(10, 10, 20, 20, 20, 20, 30, 30));
        assertFalse(LootTableEditorScreen.rectanglesIntersect(10, 10, 10, 10, 20, 20, 30, 30));
        assertFalse(LootTableEditorScreen.rectanglesIntersect(50, 10, 10, 10, 20, 20, 30, 30));
    }

    @Test
    void previewRequiresTheCurrentNonBlankValidIdentifier() {
        assertFalse(LootTableEditorScreen.canPreview(""));
        assertFalse(LootTableEditorScreen.canPreview("not a valid id"));
        assertFalse(LootTableEditorScreen.canPreview("customloottables:"));
        assertFalse(LootTableEditorScreen.canPreview("other_namespace:"));
        assertFalse(LootTableEditorScreen.canPreview(":missing_namespace"));
        assertFalse(LootTableEditorScreen.canPreview("minecraft:Uppercase"));
        assertFalse(LootTableEditorScreen.canPreview("stone"));
        assertTrue(LootTableEditorScreen.canPreview("minecraft:chests/simple_dungeon"));
        assertTrue(LootTableEditorScreen.canPreview("modid:custom/table"));
        assertTrue(LootTableEditorScreen.canPreview("customloottables:nom"));
    }

    @Test
    void resetRemovesOrdinaryTablesButDisablesManagedAllWorldsCopies() {
        LootTargetConfig ordinaryTarget = new LootTargetConfig();
        LootTableDefinition ordinary = new LootTableDefinition();
        ordinary.id = "minecraft:chests/simple_dungeon";
        ordinaryTarget.loot_tables.add(ordinary);

        ConfigScreen.restoreOriginal(ordinaryTarget, false, ordinary.id);

        assertTrue(ordinaryTarget.loot_tables.isEmpty());

        LootTargetConfig managedTarget = new LootTargetConfig();
        LootTableDefinition managed = new LootTableDefinition();
        managed.id = "minecraft:blocks/acacia_door";
        managed.global_library_source_id = managed.id;
        LootEntryDefinition staleEntry = new LootEntryDefinition();
        staleEntry.item_id = "minecraft:diamond";
        managed.entries.add(staleEntry);
        managedTarget.loot_tables.add(managed);

        ConfigScreen.restoreOriginal(managedTarget, false, managed.id);

        assertEquals(1, managedTarget.loot_tables.size());
        LootTableDefinition marker = managedTarget.loot_tables.get(0);
        assertFalse(marker.enabled);
        assertEquals(managed.id, marker.id);
        assertEquals(managed.id, marker.global_library_source_id);
        assertTrue(marker.entries.isEmpty());
        assertTrue(marker.pools.isEmpty());
    }

    @Test
    void poolEntryScrollingAlwaysMovesByCompleteRows() {
        assertEquals(0, LootTableEditorScreen.maxEntryScrollRows(28, 14, 2));
        assertEquals(1, LootTableEditorScreen.maxEntryScrollRows(29, 14, 2));
        assertEquals(14, LootTableEditorScreen.firstEntryForScrollRow(1, 14));
        assertEquals(42, LootTableEditorScreen.firstEntryForScrollRow(3, 14));
    }
}

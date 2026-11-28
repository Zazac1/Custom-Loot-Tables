package fr.zazac1.customloottables;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MapGenerationDefinitionTest {
    @Test
    void blankMalformedAndNonArrayFunctionsKeepSafeDefaults() {
        for (String json : new String[]{null, "", "{broken", "{}", "null"}) {
            MapGenerationDefinition definition = MapGenerationDefinition.fromFunctions(json);
            assertFalse(definition.enabled);
            assertEquals("minecraft:on_treasure_maps", definition.destination);
            assertEquals("minecraft:mansion", definition.decoration);
            assertEquals(2, definition.zoom);
            assertEquals(50, definition.search_radius);
            assertTrue(definition.skip_existing_chunks);
        }
    }

    @Test
    void unrelatedAndNonObjectFunctionsAreSkipped() {
        MapGenerationDefinition definition = MapGenerationDefinition.fromFunctions("""
                [null, 12, {"function":"minecraft:set_count","count":4}]
                """);
        assertFalse(definition.enabled);
    }

    @Test
    void explorationMapPropertiesAndUnknownJsonArePreserved() {
        MapGenerationDefinition definition = MapGenerationDefinition.fromFunctions("""
                [{"function":"minecraft:exploration_map",
                  "destination":"#minecraft:village","decoration":"minecraft:target_x",
                  "zoom":4,"search_radius":96,"skip_existing_chunks":false,
                  "future_property":{"kept":true}}]
                """);

        assertTrue(definition.enabled);
        assertFalse(definition.modified);
        assertEquals("#minecraft:village", definition.destination);
        assertEquals("minecraft:target_x", definition.decoration);
        assertEquals(4, definition.zoom);
        assertEquals(96, definition.search_radius);
        assertFalse(definition.skip_existing_chunks);
        assertTrue(definition.raw_json.contains("future_property"));
    }

    @Test
    void invalidPropertyTypesFallBackIndependently() {
        MapGenerationDefinition definition = MapGenerationDefinition.fromFunctions("""
                [{"function":"minecraft:exploration_map","destination":{},"decoration":[],
                  "zoom":"wrong","search_radius":false,"skip_existing_chunks":"wrong"}]
                """);

        assertTrue(definition.enabled);
        assertEquals("minecraft:on_treasure_maps", definition.destination);
        assertEquals("minecraft:mansion", definition.decoration);
        assertEquals(2, definition.zoom);
        assertEquals(50, definition.search_radius);
        assertTrue(definition.skip_existing_chunks);
    }

    @Test
    void onlyTheFirstExplorationMapFunctionIsEdited() {
        MapGenerationDefinition definition = MapGenerationDefinition.fromFunctions("""
                [
                  {"function":"minecraft:exploration_map","destination":"minecraft:first"},
                  {"function":"minecraft:exploration_map","destination":"minecraft:second"}
                ]
                """);
        assertEquals("minecraft:first", definition.destination);
    }

    @Test
    void copiesAreIndependentValueSnapshots() {
        MapGenerationDefinition original = MapGenerationDefinition.fromFunctions("""
                [{"function":"minecraft:exploration_map","destination":"minecraft:buried_treasure"}]
                """);
        original.modified = true;

        MapGenerationDefinition copy = original.copy();
        copy.destination = "minecraft:village";
        copy.zoom = 1;

        assertNotSame(original, copy);
        assertEquals("minecraft:buried_treasure", original.destination);
        assertEquals(2, original.zoom);
        assertTrue(copy.modified);
        assertEquals(original.raw_json, copy.raw_json);
    }
}

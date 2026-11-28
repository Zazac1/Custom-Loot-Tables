package fr.zazac1.customloottables;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LootTablePreviewSimulationTest {
    @Test
    void simulationRetainsTheSameItemInEveryIndependentPool() {
        LootTablePreviewParser.ResourceReader reader = reader("""
                {"type":"minecraft:chest","pools":[
                  {"rolls":1,"entries":[
                    {"type":"minecraft:item","name":"minecraft:torch","weight":2,
                     "functions":[{"function":"minecraft:set_count","count":4}]}]},
                  {"rolls":3,"entries":[
                    {"type":"minecraft:item","name":"minecraft:torch","weight":7,
                     "functions":[{"function":"minecraft:set_count","count":12}]},
                    {"type":"minecraft:item","name":"minecraft:bread","weight":1}]}
                ]}
                """);

        LootTablePreview simulation = LootTablePreviewParser.parseForSimulation("test:chest", reader);

        assertTrue(simulation.available());
        assertEquals(List.of("1", "3"), simulation.poolRolls());
        assertEquals(3, simulation.entries().size());
        assertEquals(new LootTablePreview.Entry("minecraft:torch", 2, 4, 4, 0, false),
                simulation.entries().get(0));
        assertEquals(new LootTablePreview.Entry("minecraft:torch", 7, 12, 12, 1, false),
                simulation.entries().get(1));
        assertEquals(8, simulation.entries().stream().filter(entry -> entry.pool() == 1)
                .mapToInt(LootTablePreview.Entry::weight).sum());

        // The editor's flattened catalogue remains compatible with existing imports.
        LootTablePreview catalogue = LootTablePreviewParser.parse("test:chest", reader);
        assertEquals(2, catalogue.entries().size());
        assertEquals(new LootTablePreview.Entry("minecraft:torch", 7, 4, 12, 0, false),
                catalogue.entries().getFirst());
    }

    @Test
    void simulationRetainsDuplicateAlternativesWithTheirOwnWeightsAndCountRanges() {
        LootTablePreviewParser.ResourceReader reader = reader("""
                {"pools":[{"rolls":{"min":2,"max":4},"entries":[
                  {"type":"minecraft:item","name":"minecraft:diamond","weight":2},
                  {"type":"minecraft:item","name":"minecraft:diamond","weight":3,
                   "functions":[{"function":"minecraft:set_count","count":{"min":4,"max":6}}]},
                  {"type":"minecraft:item","name":"minecraft:bread","weight":5}
                ]}]}
                """);

        LootTablePreview simulation = LootTablePreviewParser.parseForSimulation("test:chest", reader);

        assertEquals(List.of("2\u20134"), simulation.poolRolls());
        assertEquals(3, simulation.entries().size());
        assertEquals(10, simulation.entries().stream().mapToInt(LootTablePreview.Entry::weight).sum());
        assertEquals(5, simulation.entries().stream().filter(entry -> entry.itemId().equals("minecraft:diamond"))
                .mapToInt(LootTablePreview.Entry::weight).sum());
        assertEquals(new LootTablePreview.Entry("minecraft:diamond", 2, 1, 1, 0, false),
                simulation.entries().get(0));
        assertEquals(new LootTablePreview.Entry("minecraft:diamond", 3, 4, 6, 0, false),
                simulation.entries().get(1));
    }

    private static LootTablePreviewParser.ResourceReader reader(String json) {
        return new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String id) {
                return "test:chest".equals(id) ? Optional.of(json) : Optional.empty();
            }
            @Override public Optional<String> itemTag(String id) { return Optional.empty(); }
        };
    }
}




package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import org.junit.jupiter.api.Test;
import net.minecraft.world.gen.feature.structure.StructureFeatures;
import net.minecraft.tags.ItemTags;

import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConditionSuggestionCatalogTest {
    @Test
    void completionMatchesNamespacesModdedPathsAndTags() {
        List<String> values = Java8.list("minecraft:plains", "examplemod:moon_village",
                "#minecraft:village", "minecraft:village_plains");

        assertEquals(Java8.list("examplemod:moon_village"),
                ConditionSuggestionCatalog.matches(values, "examplemod:moon", 5));
        assertEquals(Java8.list("#minecraft:village"),
                ConditionSuggestionCatalog.matches(values, "#minecraft:vill", 1));
        assertEquals(Java8.list("minecraft:village_plains"),
                ConditionSuggestionCatalog.matches(values, "village_p", 5));
        assertEquals(Java8.list("#minecraft:village", "minecraft:village_plains"),
                ConditionSuggestionCatalog.matches(values, "#minecraft:villa", 5));
    }

    @Test
    void completionCanBrowseFromAnEmptyFieldAndHonoursTheLimit() {
        List<String> values = Java8.list("minecraft:desert", "minecraft:desert_hills");

        assertEquals(values, ConditionSuggestionCatalog.matches(values, "", 5));
        assertEquals(1, ConditionSuggestionCatalog.matches(values, "minecraft:desert", 1).size());
    }

    @Test
    void vanillaStructureFallbackIncludesEveryVillageVariant() {
        var values = new LinkedHashSet<String>();
        ConditionSuggestionCatalog.addKnownRegistryKeys(values, StructureFeatures.class);

        assertEquals(Java8.list("minecraft:village_desert", "minecraft:village_plains",
                        "minecraft:village_savanna", "minecraft:village_snowy", "minecraft:village_taiga"),
                values.stream().filter(value -> value.startsWith("minecraft:village_")).sorted().collect(java.util.stream.Collectors.toList()));
    }

    @Test
    void vanillaTagFallbackIncludesItemTags() {
        var values = new LinkedHashSet<String>();
        ConditionSuggestionCatalog.addKnownTags(values, ItemTags.class);

        assertTrue(values.contains("#minecraft:planks"));
    }
}

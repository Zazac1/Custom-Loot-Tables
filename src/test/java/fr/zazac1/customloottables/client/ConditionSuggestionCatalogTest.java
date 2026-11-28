package fr.zazac1.customloottables.client;

import org.junit.jupiter.api.Test;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.tags.EnchantmentTags;

import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConditionSuggestionCatalogTest {
    @Test
    void completionMatchesNamespacesModdedPathsAndTags() {
        List<String> values = List.of("minecraft:plains", "examplemod:moon_village",
                "#minecraft:village", "minecraft:village_plains");

        assertEquals(List.of("examplemod:moon_village"),
                ConditionSuggestionCatalog.matches(values, "examplemod:moon", 5));
        assertEquals(List.of("#minecraft:village"),
                ConditionSuggestionCatalog.matches(values, "#minecraft:vill", 1));
        assertEquals(List.of("minecraft:village_plains"),
                ConditionSuggestionCatalog.matches(values, "village_p", 5));
        assertEquals(List.of("#minecraft:village", "minecraft:village_plains"),
                ConditionSuggestionCatalog.matches(values, "#minecraft:villa", 5));
    }

    @Test
    void completionCanBrowseFromAnEmptyFieldAndHonoursTheLimit() {
        List<String> values = List.of("minecraft:desert", "minecraft:desert_hills");

        assertEquals(values, ConditionSuggestionCatalog.matches(values, "", 5));
        assertEquals(1, ConditionSuggestionCatalog.matches(values, "minecraft:desert", 1).size());
    }

    @Test
    void vanillaStructureFallbackIncludesEveryVillageVariant() {
        var values = new LinkedHashSet<String>();
        ConditionSuggestionCatalog.addKnownRegistryKeys(values, BuiltinStructures.class);

        assertEquals(List.of("minecraft:village_desert", "minecraft:village_plains",
                        "minecraft:village_savanna", "minecraft:village_snowy", "minecraft:village_taiga"),
                values.stream().filter(value -> value.startsWith("minecraft:village_")).sorted().toList());
    }

    @Test
    void vanillaEnchantmentFallbackIncludesSmeltsLootTag() {
        var values = new LinkedHashSet<String>();
        ConditionSuggestionCatalog.addKnownTags(values, EnchantmentTags.class);

        assertTrue(values.contains("#minecraft:smelts_loot"));
    }
}





package fr.zazac1.customloottables;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class LocationConditionCompatibilityTest {
    @Test void biomeSelectorMatchesIdsAndDimensionTags() {
        ResourceLocation plains = new ResourceLocation("minecraft", "plains");
        assertTrue(BiomeLocationLootCondition.matches("minecraft:plains", plains, Biome.Category.PLAINS, new ResourceLocation("minecraft", "overworld")));
        assertTrue(BiomeLocationLootCondition.matches("#minecraft:is_overworld", plains, Biome.Category.PLAINS, new ResourceLocation("minecraft", "overworld")));
        assertFalse(BiomeLocationLootCondition.matches("#minecraft:is_nether", plains, Biome.Category.PLAINS, new ResourceLocation("minecraft", "overworld")));
    }
    @Test void structureTagsMapToTheActualLegacyRegistryIds() {
        assertEquals("minecraft:village", StructureAreaLootCondition.normalizedStructureId("#minecraft:village"));
        assertEquals("minecraft:ruined_portal", StructureAreaLootCondition.normalizedStructureId("#minecraft:ruined_portals"));
        assertEquals("example:castle", StructureAreaLootCondition.normalizedStructureId("example:castle"));
    }
}

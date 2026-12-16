package fr.zazac1.customloottables;

import com.google.gson.JsonObject;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class Minecraft264MigrationTest {
    @Test
    void clientExportUsesTheActual264DataPackVersion() {
        var profile = DatapackExportService.clientProfile();
        assertEquals("26.4", profile.minecraftVersion());
        assertEquals(129, profile.dataMajor());
        assertEquals(0, profile.dataMinor());
        assertEquals("loot_table", profile.lootDirectory());
    }

    @Test
    void locationConditionsRemainDynamicWhenOriginIsAvailable() {
        for (LootItemCondition condition : List.of(
                new BiomeLocationLootCondition(HolderSet.direct()),
                new StructureAreaLootCondition(HolderSet.direct()))) {
            assertNull(condition.constantValue(new LootItemCondition.ConstantConditionEvaluationContext(
                    new HashSet<>(), LootContextParamSets.CHEST)),
                    "Biome and structure tests must remain dynamic for ordinary chest loot");
            assertEquals(Boolean.FALSE, condition.constantValue(new LootItemCondition.ConstantConditionEvaluationContext(
                    new HashSet<>(), LootContextParamSets.EMPTY)),
                    "A loot context without an origin cannot pass a location condition");
        }
    }

    @Test
    void editingCountsFor264KeepsAllOriginalModifiers() {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:iron_ore";
        entry.min_count = entry.max_count = 3;
        entry.raw_json = "{\"type\":\"minecraft:item\",\"name\":\"minecraft:iron_ore\",\"modifier\":[{\"type\":\"minecraft:set_count\",\"count\":2},{\"type\":\"minecraft:furnace_smelt\"}]}";
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.entries.add(entry);
        LootTableDefinition table = new LootTableDefinition();
        table.id = "customloottables:port264";
        table.mode = "replace";
        table.pools.add(pool);
        var result = DatapackExportService.analyze(List.of(table), DatapackExportService.profile("26.4"));
        assertEquals(1, result.exportableCount());
        JsonObject exported = result.tables().getFirst().json().getAsJsonArray("pools").get(0)
                .getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject();
        assertEquals(2, exported.getAsJsonArray("modifier").size());
        assertTrue(exported.toString().contains("minecraft:furnace_smelt"));
        assertTrue(exported.toString().contains("\"count\":3"));
    }
}

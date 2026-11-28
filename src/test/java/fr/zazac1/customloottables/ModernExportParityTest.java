package fr.zazac1.customloottables;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

final class ModernExportParityTest {
    @Test void editingAModernEntryCountKeepsItsOtherModifiersInTheExport() {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:iron_ore";
        entry.min_count = entry.max_count = 3;
        entry.raw_json = "{\"type\":\"minecraft:item\",\"name\":\"minecraft:iron_ore\",\"modifier\":[{\"type\":\"minecraft:set_count\",\"count\":2},{\"type\":\"minecraft:furnace_smelt\"}]}";
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.entries.add(entry);
        LootTableDefinition table = new LootTableDefinition();
        table.id = "minecraft:chests/parity";
        table.mode = "replace";
        table.pools.add(pool);
        DatapackExportService.Analysis analysis = DatapackExportService.analyze(List.of(table), DatapackExportService.profile("26.3"));
        assertEquals(1, analysis.exportableCount());
        JsonObject exported = analysis.tables().getFirst().json().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject();
        assertEquals(2, exported.getAsJsonArray("modifier").size(), "Changing count must preserve the smelting function");
        assertTrue(exported.toString().contains("minecraft:furnace_smelt"));
        assertTrue(exported.toString().contains("\"count\":3"));
    }
}

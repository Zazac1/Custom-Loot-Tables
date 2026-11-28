package fr.zazac1.customloottables;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;
final class LegacyPoolParityTest {
    @org.junit.jupiter.api.BeforeAll
    static void initializeMinecraftRegistries() { MinecraftTestBootstrap.initialize(); }
    @Test void legacyRollCountIsUsedByTheEffectivePoolAndDatapackExport() {
        LootTableDefinition table = new LootTableDefinition();
        table.id = "minecraft:chests/legacy";
        table.mode = "replace";
        table.rolls = 5;
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:diamond";
        table.entries.add(entry);
        LootPoolDefinition pool = table.effectivePools().get(0);
        assertEquals(5, pool.rolls);
        assertEquals("5", pool.rolls_json, "Legacy rolls must not collapse to the provider default of one");
        DatapackExportService.Analysis export = DatapackExportService.analyze(Arrays.asList(table), DatapackExportService.profile("1.21.1"));
        assertEquals(1, export.exportableCount());
        assertEquals(5, export.tables().get(0).json().getAsJsonArray("pools").get(0).getAsJsonObject().get("rolls").getAsInt());
    }
}

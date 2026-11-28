package fr.zazac1.customloottables;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collections;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DatapackExportServiceTest {
    @TempDir Path temporaryDirectory;

    @Test
    void profilesUseTheMaintainedFormatsAndDirectoryNames() {
        assertEquals(6, DatapackExportService.profile("1.16.5").dataMajor());
        assertEquals("loot_tables", DatapackExportService.profile("1.20.1").lootDirectory());
        assertEquals(48, DatapackExportService.profile("1.21.1").dataMajor());
        assertEquals("loot_table", DatapackExportService.profile("1.21.1").lootDirectory());
    }

    @Test
    void zipContainsMetadataLootTableAndAttributionFiles() throws IOException {
        LootTableDefinition table = replaceTable("minecraft:chests/simple_dungeon", "minecraft:diamond");
        DatapackExportService.Analysis analysis = DatapackExportService.analyze(
                Collections.singletonList(table), DatapackExportService.profile("1.16.5"));
        Path zip = temporaryDirectory.resolve("export.zip");

        DatapackExportService.exportZip(analysis, zip, "Test pack", "Test description");

        try (ZipFile archive = new ZipFile(zip.toFile(), StandardCharsets.UTF_8)) {
            assertNotNull(archive.getEntry("pack.mcmeta"));
            assertNotNull(archive.getEntry("data/minecraft/loot_tables/chests/simple_dungeon.json"));
            assertNotNull(archive.getEntry("CREDITS.txt"));
            assertNotNull(archive.getEntry("LICENSE.txt"));
            assertNotNull(archive.getEntry("EXPORT_REPORT.txt"));
            JsonObject metadata = new JsonParser().parse(new InputStreamReader(
                    archive.getInputStream(archive.getEntry("pack.mcmeta")), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals(6, metadata.getAsJsonObject("pack").get("pack_format").getAsInt());
        }
    }

    @Test
    void appendModeIsReportedInsteadOfBeingSilentlyRewritten() {
        LootTableDefinition table = replaceTable("minecraft:chests/village", "minecraft:emerald");
        table.mode = "append";

        DatapackExportService.Analysis analysis = DatapackExportService.analyze(
                Collections.singletonList(table), DatapackExportService.profile("1.16.5"));

        assertEquals(0, analysis.exportableCount());
        assertEquals(1, analysis.ignoredCount());
        assertTrue(analysis.tables().get(0).reasons().stream().anyMatch(reason -> reason.contains("Append")));
    }

    private static LootTableDefinition replaceTable(String id, String itemId) {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = itemId;
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.entries.add(entry);
        LootTableDefinition table = new LootTableDefinition();
        table.id = id;
        table.mode = "replace";
        table.pools.add(pool);
        return table;
    }
}

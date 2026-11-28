package fr.zazac1.customloottables;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DatapackExportServiceTest {
    @org.junit.jupiter.api.BeforeAll
    static void initializeMinecraftRegistries() { MinecraftTestBootstrap.initialize(); }
    @TempDir Path temporaryDirectory;

    @Test
    void legacyMapExportKeepsTheChosenDestinationAndDecoration() {
        LootTableDefinition table = replaceTable("minecraft:chests/maps", "minecraft:map", 1, 1);
        MapGenerationDefinition map = new MapGenerationDefinition();
        table.effectivePools().get(0).entries.get(0).map_generation = map;
        map.enabled = true; map.modified = true; map.decoration = "minecraft:red_x";
        DatapackExportService.Analysis analysis = DatapackExportService.analyze(Java8.list(table), DatapackExportService.profile("1.16.5"));
        assertEquals(1, analysis.exportableCount());
        com.google.gson.JsonArray functions = analysis.tables().get(0).json().getAsJsonArray("pools").get(0).getAsJsonObject()
                .getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("functions");
        JsonObject function = null;
        for (com.google.gson.JsonElement value : functions) if ("minecraft:exploration_map".equals(value.getAsJsonObject().get("function").getAsString())) function = value.getAsJsonObject();
        assertNotNull(function);
        assertEquals("buried_treasure", function.get("destination").getAsString());
        assertEquals("red_x", function.get("decoration").getAsString());
        assertEquals("minecraft:on_treasure_maps", map.destination, "Export must not change the portable draft");
        map.destination = "#minecraft:village";
        analysis = DatapackExportService.analyze(Java8.list(table), DatapackExportService.profile("1.16.5"));
        assertEquals(0, analysis.exportableCount(), "A vanilla datapack cannot replace the mod's configured-variant resolver");
        assertFalse(analysis.tables().get(0).reasons().isEmpty());
    }

    @Test
    void profilesUseMaintainedVersionFormatsAndFolderNames() {
        assertEquals(15, DatapackExportService.profile("1.20.1").dataMajor());
        assertEquals("loot_tables", DatapackExportService.profile("1.20.1").lootDirectory());
        assertEquals(48, DatapackExportService.profile("1.21.1").dataMajor());
        assertEquals("loot_table", DatapackExportService.profile("1.21.1").lootDirectory());
        assertEquals(1, DatapackExportService.profile("1.21.11").dataMinor());
        assertEquals(121, DatapackExportService.profile("26.3").dataMajor());
    }

    @Test
    void zipContainsMetadataTableCreditsLicenseAndReport() throws IOException {
        LootTableDefinition table = replaceTable("minecraft:chests/simple_dungeon", "minecraft:diamond", 1, 3);
        DatapackExportService.Analysis analysis = DatapackExportService.analyze(
                Java8.list(table), DatapackExportService.profile("1.21.1"));
        assertEquals(1, analysis.exportableCount());
        Path zip = temporaryDirectory.resolve("test.zip");

        DatapackExportService.exportZip(analysis, zip, "Test pack", "Test description");

        try (ZipFile archive = new ZipFile(zip.toFile(), StandardCharsets.UTF_8)) {
            assertNotNull(archive.getEntry("pack.mcmeta"));
            assertNotNull(archive.getEntry("data/minecraft/loot_table/chests/simple_dungeon.json"));
            assertNotNull(archive.getEntry("CREDITS.txt"));
            assertNotNull(archive.getEntry("LICENSE.txt"));
            assertNotNull(archive.getEntry("EXPORT_REPORT.txt"));
            JsonObject metadata = new JsonParser().parse(new java.io.InputStreamReader(
                    archive.getInputStream(archive.getEntry("pack.mcmeta")), StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals(48, metadata.getAsJsonObject("pack").get("pack_format").getAsInt());
        }
    }

    @Test
    void appendAndModOnlyFeaturesAreReportedInsteadOfSilentlyChanged() {
        LootTableDefinition append = replaceTable("minecraft:chests/village", "minecraft:diamond", 1, 1);
        append.mode = "append";
        LootTableDefinition weighted = replaceTable("minecraft:chests/stronghold", "minecraft:book", 1, 1);
        EnchantmentDefinition enchantment = new EnchantmentDefinition();
        enchantment.enchantment_id = "minecraft:sharpness";
        weighted.effectivePools().get(0).entries.get(0).enchantments.add(enchantment);

        DatapackExportService.Analysis analysis = DatapackExportService.analyze(
                Java8.list(append, weighted), DatapackExportService.profile("1.21.1"));

        assertEquals(0, analysis.exportableCount());
        assertEquals(2, analysis.ignoredCount());
        assertTrue(analysis.tables().get(0).reasons().stream().anyMatch(reason -> reason.contains("Append")));
        assertTrue(analysis.tables().get(1).reasons().stream().anyMatch(reason -> reason.contains("weighted")));
    }

    @Test
    void twentySixThreeConvertsCompatibleFunctionsToModifiers() {
        LootTableDefinition table = replaceTable("minecraft:blocks/test", "minecraft:diamond", 2, 4);

        DatapackExportService.Analysis analysis = DatapackExportService.analyze(
                Java8.list(table), DatapackExportService.profile("26.3"));

        assertEquals(1, analysis.exportableCount());
        JsonObject entry = analysis.tables().get(0).json().getAsJsonArray("pools").get(0).getAsJsonObject()
                .getAsJsonArray("entries").get(0).getAsJsonObject();
        assertFalse(entry.has("functions"));
        assertEquals("minecraft:set_count", entry.getAsJsonArray("modifier").get(0).getAsJsonObject()
                .get("type").getAsString());
    }

    @Test
    void shareFileIsSelfDescribingAndStillImportsLosslessly() throws IOException {
        ModConfig config = new ModConfig();
        config.global_config.loot_tables.add(
                replaceTable("minecraft:chests/simple_dungeon", "minecraft:emerald", 2, 5));
        Path share = temporaryDirectory.resolve("share.json");

        ConfigLoader.exportTo(config, share);
        String json = Java8.readString(share, StandardCharsets.UTF_8);
        ModConfig imported = ConfigLoader.importFrom(share);

        assertTrue(json.contains("\"share_file_version\""));
        assertTrue(json.contains("\"saved_with_minecraft_version\""));
        assertEquals("minecraft:emerald", imported.global_config.loot_tables.get(0)
                .effectivePools().get(0).entries.get(0).item_id);
        assertEquals(5, imported.global_config.loot_tables.get(0)
                .effectivePools().get(0).entries.get(0).max_count);
    }

    private static LootTableDefinition replaceTable(String id, String itemId, int min, int max) {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = itemId;
        entry.min_count = min;
        entry.max_count = max;
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.entries.add(entry);
        LootTableDefinition table = new LootTableDefinition();
        table.id = id;
        table.mode = "replace";
        table.pools.add(pool);
        return table;
    }

    @Test
    void exportToTwentySixThreeKeepsSequenceFunctionChildren() {
        LootTableDefinition table = replaceTable("minecraft:chests/sequence", "minecraft:iron_ore", 1, 1);
        table.effectivePools().get(0).entries.get(0).raw_json = "{\"type\":\"minecraft:item\",\"name\":\"minecraft:iron_ore\",\"functions\":[{\"function\":\"minecraft:sequence\",\"functions\":[{\"function\":\"minecraft:set_count\",\"count\":4}]}]}";
        DatapackExportService.Analysis analysis = DatapackExportService.analyze(java.util.Arrays.asList(table), DatapackExportService.profile("26.3"));
        assertEquals(1, analysis.exportableCount());
        JsonObject sequence = analysis.tables().get(0).json().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("modifier").get(0).getAsJsonObject();
        assertEquals("minecraft:sequence", sequence.get("type").getAsString());
        assertTrue(sequence.has("functions"), "A sequence function must keep its function list");
        assertFalse(sequence.has("modifier"));
        assertEquals("minecraft:set_count", sequence.getAsJsonArray("functions").get(0).getAsJsonObject().get("type").getAsString());
    }

    @Test
    void sequenceLootEntriesStillConvertTheirAttachedFunctionsToModifiers() {
        LootTableDefinition table = replaceTable("minecraft:chests/sequence_entry", "minecraft:iron_ore", 1, 1);
        LootEntryDefinition entry = table.effectivePools().get(0).entries.get(0);
        entry.entry_type = "sequence";
        entry.raw_json = "{\"type\":\"minecraft:sequence\",\"children\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:iron_ore\"}],\"functions\":[{\"function\":\"minecraft:set_count\",\"count\":4}]}";
        DatapackExportService.Analysis analysis = DatapackExportService.analyze(java.util.Arrays.asList(table), DatapackExportService.profile("26.3"));
        assertEquals(1, analysis.exportableCount());
        JsonObject exported = analysis.tables().get(0).json().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject();
        assertTrue(exported.has("children"));
        assertTrue(exported.has("modifier"));
        assertFalse(exported.has("functions"));
    }

}

package fr.zazac1.customloottables;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigLoaderSafetyTest {
    @BeforeAll
    static void initializeMinecraftRegistries() { MinecraftTestBootstrap.initialize(); }

    @Test
    void portableExportHasMetadataAndRoundTripsWithoutMutatingTheDraft(@TempDir Path directory) throws Exception {
        ModConfig draft = configWithTable("example:portable");
        Path requested = directory.resolve("portable-backup");

        ConfigLoader.exportTo(draft, requested);

        Path exported = directory.resolve("portable-backup.json");
        assertTrue(Files.isRegularFile(exported));
        JsonObject root = JsonParser.parseString(Files.readString(exported)).getAsJsonObject();
        assertEquals(1, root.get("share_file_version").getAsInt());
        assertEquals("customloottables-share", root.get("format").getAsString());
        assertTrue(root.has("saved_with_mod_version"));
        assertTrue(root.has("saved_with_minecraft_version"));
        assertEquals("example:portable",
                ConfigLoader.importFrom(exported).global_config.loot_tables.get(0).id);
        assertEquals("", draft.saved_with_mod_version,
                "Exporting must not rewrite the open in-memory draft");
    }

    @Test
    void legacyRawConfigurationFilesRemainImportable(@TempDir Path directory) throws Exception {
        Path raw = directory.resolve("raw.json");
        Files.writeString(raw, ConfigLoader.toJson(configWithTable("example:raw")));

        ModConfig imported = ConfigLoader.importFrom(raw);

        assertEquals("example:raw", imported.global_config.loot_tables.get(0).id);
    }

    @Test
    void malformedFutureAndIncompleteShareFilesAreRejected(@TempDir Path directory) throws Exception {
        for (String json : new String[]{
                "{broken",
                "{\"unrelated\":true}",
                "{}",
                "{\"share_file_version\":2,\"config\":{}}",
                "{\"share_file_version\":1}",
                "{\"share_file_version\":1,\"config\":null}",
                "{\"share_file_version\":1,\"config\":{}}",
                "{\"share_file_version\":1.5,\"config\":{\"loot_tables\":[]}}",
                "{\"share_file_version\":1,\"format\":\"another-mod\",\"config\":{\"loot_tables\":[]}}",
                "{\"share_file_version\":1,\"config\":{\"config_version\":99,\"loot_tables\":[]}}"
        }) {
            Path file = Files.createTempFile(directory, "invalid-share-", ".json");
            Files.writeString(file, json);
            assertThrows(IOException.class, () -> ConfigLoader.importFrom(file));
        }
    }

    @Test
    void oversizedPortableFileIsRejectedWithoutLoadingIt(@TempDir Path directory) throws Exception {
        Path oversized = directory.resolve("oversized.json");
        try (FileChannel channel = FileChannel.open(oversized, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE)) {
            channel.position(ConfigLoader.MAX_CONFIG_BYTES);
            channel.write(ByteBuffer.wrap(new byte[]{1}));
        }

        assertTrue(Files.size(oversized) > ConfigLoader.MAX_CONFIG_BYTES);
        assertThrows(IOException.class, () -> ConfigLoader.importFrom(oversized));
    }

    @Test
    void rotatingHistoryNeverGrowsPastItsRetentionLimit(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        assertTrue(ConfigLoader.savePreparedToPath(primary,
                ConfigLoader.prepareForSave(configWithTable("example:initial"))));
        Path history = Files.createDirectories(directory.resolve("customloottables-backups"));
        Path manualExport = Files.writeString(history.resolve("my-manual-export.json"), "kept");
        Files.setLastModifiedTime(manualExport, FileTime.fromMillis(1_000));

        for (int revision = 0; revision < 26; revision++) {
            assertTrue(ConfigLoader.savePreparedToPath(primary,
                    ConfigLoader.prepareForSave(configWithTable("example:revision_" + revision))));
        }

        try (var files = Files.list(history)) {
            assertEquals(20, files.filter(path -> path.getFileName().toString().startsWith("customloottables-")).count());
        }
        assertEquals("kept", Files.readString(manualExport));
        assertEquals("example:revision_25",
                ConfigLoader.loadFromPath(primary).global_config.loot_tables.get(0).id);
    }

    @Test
    void equallyRichRecoveryCandidatesPreferTheNewestValidFile(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        Path older = directory.resolve("customloottables.json.bak");
        Path newer = directory.resolve("customloottables.json.previous");
        Files.writeString(primary, "{broken");
        Files.writeString(older, ConfigLoader.toJson(configWithTable("example:older")));
        Files.writeString(newer, ConfigLoader.toJson(configWithTable("example:newer")));
        Files.setLastModifiedTime(older, FileTime.fromMillis(1_000));
        Files.setLastModifiedTime(newer, FileTime.fromMillis(2_000));

        ModConfig recovered = ConfigLoader.loadFromPath(primary);

        assertEquals("example:newer", recovered.global_config.loot_tables.get(0).id);
    }

    @Test
    void malformedRecoveryCandidatesAreSkippedInFavourOfAValidOne(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        Files.writeString(primary, "{broken");
        Files.writeString(directory.resolve("customloottables.json.bak"), "{also-broken");
        Files.writeString(directory.resolve("customloottables.json.previous"),
                ConfigLoader.toJson(configWithTable("example:survivor")));

        assertEquals("example:survivor",
                ConfigLoader.loadFromPath(primary).global_config.loot_tables.get(0).id);
    }

    @Test
    void missingPrimaryIsRebuiltFromTheIndependentBackup(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        Files.writeString(directory.resolve("customloottables.json.last-known-good"),
                ConfigLoader.toJson(configWithTable("example:still_here")));

        assertEquals("example:still_here",
                ConfigLoader.loadFromPath(primary).global_config.loot_tables.get(0).id);
        assertEquals("example:still_here",
                ConfigLoader.fromJson(Files.readString(primary)).global_config.loot_tables.get(0).id);
    }

    @Test
    void newerPrimarySurvivesBothLoadAndSaveEvenWhenAnOlderBackupExists(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        String newer = "{\"config_version\":4294967301,\"loot_tables\":[]}";
        Files.writeString(primary, newer);
        Files.writeString(directory.resolve("customloottables.json.bak"),
                ConfigLoader.toJson(configWithTable("example:older")));

        assertTrue(ConfigLoader.loadFromPath(primary).global_config.loot_tables.isEmpty());
        assertFalse(ConfigLoader.savePreparedToPath(primary, ConfigLoader.prepareForSave(new ModConfig())));
        assertEquals(newer, Files.readString(primary));
    }

    @Test
    void recoveryKeepsCurrentWorldNamesAndDoesNotAttachOldBulkStateToAPreexistingTable(@TempDir Path directory)
            throws Exception {
        Path primary = directory.resolve("customloottables.json");
        ModConfig current = configWithTable("example:kept");
        current.getOrCreateWorldConfig("world", "Current name");
        ModConfig backup = configWithTable("example:kept");
        LootTargetConfig backupWorld = backup.getOrCreateWorldConfig("world", "Old name");
        backupWorld.loot_tables.add(configWithTable("example:missing").global_config.loot_tables.get(0));
        BulkLootTableState oldState = new BulkLootTableState();
        oldState.table_id = "example:kept";
        oldState.effective_base = backup.global_config.loot_tables.get(0).copy();
        oldState.excluded_items.add("minecraft:diamond");
        backup.global_config.bulk_table_states.add(oldState);
        Files.writeString(directory.resolve("customloottables.json.bak"), ConfigLoader.toJson(backup));

        var result = ConfigLoader.recoverMissingFromBackup(primary, current);

        assertEquals(1, result.addedTables());
        assertEquals(0, result.addedBulkStates());
        assertEquals("Current name", current.world_names.get("world"));
        assertEquals("example:missing", current.findWorldConfig("world").loot_tables.get(0).id);
    }

    @Test
    void nullCollectionsBlankTargetsAndBrokenBulkStatesNormalizeSafely() {
        ModConfig normalized = ConfigLoader.fromJson("""
                {
                  "config_version":5,
                  "loot_target_version":3,
                  "default_editor_target_id":" ",
                  "default_editor_target_name":" ",
                  "global_config":{"loot_tables":null,"bulk_table_states":[null,
                    {"table_id":"","effective_base":{}},
                    {"table_id":"example:broken","effective_base":null}]},
                  "world_configs":{"":{},"world-ok":null,"world-live":{
                    "loot_tables":null,"bulk_table_states":null}},
                  "world_names":{"missing":"Missing","world-live":"World Live"},
                  "loot_tables":null
                }
                """);

        assertNotNull(normalized);
        assertEquals("global", normalized.default_editor_target_id);
        assertEquals("Global Library", normalized.default_editor_target_name);
        assertTrue(normalized.global_config.loot_tables.isEmpty());
        assertTrue(normalized.global_config.bulk_table_states.isEmpty());
        assertEquals(1, normalized.world_configs.size());
        assertTrue(normalized.world_configs.containsKey("world-live"));
        assertEquals(1, normalized.world_names.size());
        assertFalse(normalized.world_names.containsKey("missing"));
    }

    private static ModConfig configWithTable(String id) {
        ModConfig config = new ModConfig();
        LootTableDefinition table = new LootTableDefinition();
        table.id = id;
        table.mode = "append";
        table.type = "chest";
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:diamond";
        table.entries.add(entry);
        config.global_config.loot_tables.add(table);
        return config;
    }
}

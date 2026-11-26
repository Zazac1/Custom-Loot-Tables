package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fast porting regressions. These run with Fabric Loader JUnit during every Gradle build and protect
 * gameplay rules that are easy to accidentally lose while adapting mappings or loader APIs.
 */
final class CustomLootTablesRegressionTest {
    @BeforeAll
    static void initializeMinecraftRegistries() {
        MinecraftTestBootstrap.initialize();
    }

    @Test
    void configurationRoundTripNormalizesGameplayRanges() {
        ModConfig config = new ModConfig();
        LootTableDefinition table = table(" minecraft:chests/simple_dungeon ", "REPLACE", true,
                entry(" minecraft:diamond ", 0, 0, 150));
        table.type = "CHEST";
        table.rolls = 100;
        config.global_config.loot_tables.add(table);

        ModConfig restored = ConfigLoader.fromJson(ConfigLoader.toJson(config));

        assertNotNull(restored);
        LootTableDefinition normalized = restored.global_config.loot_tables.getFirst();
        assertEquals("minecraft:chests/simple_dungeon", normalized.id);
        assertEquals("replace", normalized.mode);
        assertEquals("chest", normalized.type);
        assertEquals(64, normalized.rolls);
        assertEquals(1, normalized.entries.getFirst().weight);
        assertEquals(1, normalized.entries.getFirst().min_count);
        assertEquals(99, normalized.entries.getFirst().max_count);
    }

    @Test
    void legacyConfigurationMigratesIntoTheGlobalLibrary() {
        String legacy = """
                {
                  "config_version": 1,
                  "loot_target_version": 0,
                  "loot_tables": [{
                    "id": "minecraft:chests/simple_dungeon",
                    "mode": "append",
                    "type": "chest",
                    "enabled": true,
                    "rolls": 1,
                    "entries": [{"item_id":"minecraft:diamond","weight":1,"min_count":1,"max_count":1}]
                  }]
                }
                """;

        ModConfig migrated = ConfigLoader.fromJson(legacy);

        assertNotNull(migrated);
        assertEquals(5, migrated.config_version);
        assertEquals(3, migrated.loot_target_version);
        assertTrue(migrated.loot_tables.isEmpty());
        assertEquals(1, migrated.global_config.loot_tables.size());
        assertEquals("minecraft:chests/simple_dungeon", migrated.global_config.loot_tables.getFirst().id);
        assertTrue(Boolean.TRUE.equals(migrated.global_config.loot_tables.getFirst().global_auto_add),
                "Tables from the old always-global model must keep applying after migration");
    }

    @Test
    void disabledLegacyGlobalTableBecomesLibraryOnly() {
        String legacy = """
                {
                  "config_version": 3,
                  "loot_target_version": 2,
                  "global_config": {"loot_tables": [{
                    "id": "minecraft:chests/simple_dungeon",
                    "mode": "append",
                    "type": "chest",
                    "enabled": false,
                    "rolls": 1,
                    "entries": [{"item_id":"minecraft:diamond","weight":1,"min_count":1,"max_count":1}]
                  }]}
                }
                """;

        ModConfig migrated = ConfigLoader.fromJson(legacy);

        assertNotNull(migrated);
        LootTableDefinition table = migrated.global_config.loot_tables.getFirst();
        assertTrue(table.enabled, "Global Library templates must remain usable");
        assertFalse(Boolean.TRUE.equals(table.global_auto_add),
                "A formerly disabled global table must not start affecting every world");
    }

    @Test
    void globalLibraryStaysSeparateAndAllWorldsCopiesAreManaged() {
        ModConfig config = new ModConfig();
        LootTableDefinition libraryOnly = table("minecraft:chests/simple_dungeon", "append", true,
                entry("minecraft:diamond", 1, 1, 1));
        LootTableDefinition allWorlds = table("minecraft:chests/village/village_plains_house", "append", true,
                entry("minecraft:bread", 1, 1, 2));
        allWorlds.global_auto_add = true;
        config.global_config.loot_tables.add(libraryOnly);
        config.global_config.loot_tables.add(allWorlds);

        LootTargetConfig world = config.getOrCreateWorldConfig("world-test", "Test World");
        LootTableDefinition worldOnly = table("minecraft:chests/shipwreck_treasure", "replace", true,
                entry("minecraft:emerald", 1, 2, 4));
        world.loot_tables.add(worldOnly);
        ConfigLoader.synchronizeAutomaticLibraryTables(config);

        var effective = ConfigLoader.effectiveTables(config, "world-test");

        assertEquals(2, effective.size());
        assertSame(worldOnly, effective.getFirst());
        LootTableDefinition automaticCopy = effective.get(1);
        assertEquals(allWorlds.id, automaticCopy.id);
        assertEquals(allWorlds.id, automaticCopy.global_library_source_id);
        assertTrue(effective.stream().noneMatch(table -> table.id.equals(libraryOnly.id)),
                "A library-only table must never affect gameplay by itself");

        assertTrue(ConfigLoader.importGlobalTableToWorld(config, "world-test", "Test World", libraryOnly));
        assertNull(world.loot_tables.get(2).global_library_source_id,
                "A manually imported table must be independent from All Worlds");

        allWorlds.global_auto_add = false;
        ConfigLoader.synchronizeAutomaticLibraryTables(config);
        assertEquals(2, ConfigLoader.effectiveTables(config, "world-test").size(),
                "Turning All Worlds off must remove only the managed copy");
        assertTrue(ConfigLoader.effectiveTables(config, "world-test").stream()
                .anyMatch(table -> table.id.equals(libraryOnly.id)),
                "Turning All Worlds off must keep independent manual imports");
    }

    @Test
    void worldCanImportOneOrAllLibraryTablesWithoutOverwritingLocalTables() {
        ModConfig config = new ModConfig();
        LootTableDefinition libraryDungeon = table("minecraft:chests/simple_dungeon", "append", true,
                entry("minecraft:diamond", 1, 1, 1));
        LootTableDefinition libraryVillage = table("minecraft:chests/village/village_plains_house", "append", true,
                entry("minecraft:bread", 1, 1, 2));
        config.global_config.loot_tables.add(libraryDungeon);
        config.global_config.loot_tables.add(libraryVillage);

        LootTargetConfig world = config.getOrCreateWorldConfig("world-test", "Test World");
        LootTableDefinition localDungeon = table(libraryDungeon.id, "replace", true,
                entry("minecraft:emerald", 1, 3, 3));
        world.loot_tables.add(localDungeon);

        ConfigLoader.LibraryImportResult preview = ConfigLoader.previewGlobalLibraryImport(
                config, world.loot_tables);
        assertEquals(1, preview.added());
        assertEquals(1, preview.alreadyPresent());

        ConfigLoader.LibraryImportResult imported = ConfigLoader.importGlobalLibraryToWorld(
                config, "world-test", "Test World");
        assertEquals(1, imported.added());
        assertEquals(1, imported.alreadyPresent());
        assertSame(localDungeon, world.loot_tables.getFirst(), "The local table must not be overwritten");
        assertEquals(libraryVillage.id, world.loot_tables.get(1).id);
        assertNull(world.loot_tables.get(1).global_library_source_id,
                "A manual import must remain independent from All Worlds synchronization");
    }

    @Test
    void serverDraftCanUseLocalLibraryWithoutImportingAllWorldsBehaviour() {
        ModConfig serverDraft = new ModConfig();
        LootTableDefinition serverCopy = table("minecraft:chests/simple_dungeon", "replace", true,
                entry("minecraft:emerald", 1, 1, 1));
        serverDraft.global_config.loot_tables.add(serverCopy);

        ModConfig local = new ModConfig();
        LootTableDefinition duplicate = table(serverCopy.id, "append", true,
                entry("minecraft:diamond", 1, 1, 1));
        LootTableDefinition reusable = table("minecraft:chests/shipwreck_treasure", "append", true,
                entry("minecraft:gold_ingot", 1, 2, 4));
        reusable.global_auto_add = true;
        local.global_config.loot_tables.add(duplicate);
        local.global_config.loot_tables.add(reusable);

        int added = ConfigLoader.mergeGlobalLibraryTemplates(serverDraft, local);

        assertEquals(1, added);
        assertEquals(2, serverDraft.global_config.loot_tables.size());
        assertSame(serverCopy, serverDraft.global_config.loot_tables.getFirst(),
                "A server template with the same identifier must keep priority");
        LootTableDefinition merged = serverDraft.global_config.loot_tables.get(1);
        assertNotSame(reusable, merged);
        assertEquals(reusable.id, merged.id);
        assertFalse(Boolean.TRUE.equals(merged.global_auto_add),
                "Local All Worlds metadata must never propagate to a dedicated server");
        assertNull(merged.global_library_source_id);
    }

    @Test
    void copiedConfigurationsAreDeepAndIndependent() {
        ModConfig original = new ModConfig();
        original.global_config.loot_tables.add(table("minecraft:chests/simple_dungeon", "append", true,
                entry("minecraft:diamond", 5, 1, 3)));
        original.getOrCreateWorldConfig("world-a", "World A").loot_tables.add(
                table("minecraft:blocks/stone", "replace", true, entry("minecraft:emerald", 1, 1, 1)));

        ModConfig copy = ConfigLoader.copy(original);
        copy.global_config.loot_tables.getFirst().entries.getFirst().max_count = 42;
        copy.world_names.put("world-a", "Changed");

        assertNotSame(original, copy);
        assertNotSame(original.global_config.loot_tables.getFirst(), copy.global_config.loot_tables.getFirst());
        assertEquals(3, original.global_config.loot_tables.getFirst().entries.getFirst().max_count);
        assertEquals("World A", original.world_names.get("world-a"));
    }

    @Test
    void preparedSaveReusesOneNormalizedValidatedJsonSnapshot() {
        ModConfig config = new ModConfig();
        config.getOrCreateWorldConfig("world-test", "Test World").loot_tables.add(
                table(" minecraft:chests/simple_dungeon ", "REPLACE", true,
                        entry(" minecraft:diamond ", 1, 1, 1)));

        ConfigLoader.PreparedSave prepared = ConfigLoader.prepareForSave(config);

        assertTrue(prepared.problems().isEmpty());
        assertEquals("minecraft:chests/simple_dungeon",
                prepared.config().findWorldConfig("world-test").loot_tables.getFirst().id);
        assertEquals(prepared.json(), ConfigLoader.toJson(prepared.config()));
    }

    @Test
    void startupReloadIsSkippedUnlessTheActiveWorldHasAnEnabledOverlay() {
        ModConfig config = new ModConfig();
        LootTableDefinition disabled = table("minecraft:chests/simple_dungeon", "empty", false);
        config.getOrCreateWorldConfig("world-test", "Test World").loot_tables.add(disabled);

        assertFalse(WorldLootTableAssignments.requiresStartupReload(config, "world-test"));
        disabled.enabled = true;
        assertTrue(WorldLootTableAssignments.requiresStartupReload(config, "world-test"));
        assertFalse(WorldLootTableAssignments.requiresStartupReload(config, "another-world"));
    }

    @Test
    void validationRejectsDuplicateEmptyAndUnknownEntries() {
        ModConfig config = new ModConfig();
        config.global_config.loot_tables.add(table("minecraft:chests/simple_dungeon", "append", true,
                entry("minecraft:diamond", 1, 1, 1)));
        config.global_config.loot_tables.add(table("minecraft:chests/simple_dungeon", "append", true,
                entry("minecraft:emerald", 1, 1, 1)));
        config.global_config.loot_tables.add(table("minecraft:chests/abandoned_mineshaft", "append", true));
        config.global_config.loot_tables.add(table("minecraft:chests/desert_pyramid", "replace", true,
                entry("missingmod:not_an_item", 1, 1, 1)));

        String problems = String.join("\n", ConfigLoader.validate(config));

        assertTrue(problems.contains("duplicate loot table"));
        assertTrue(problems.contains("add at least one item"));
        assertTrue(problems.contains("unknown item missingmod:not_an_item"));
    }

    @Test
    void invalidAndOversizedJsonIsRejected() {
        assertNull(ConfigLoader.fromJson("{not-json"));
        assertNull(ConfigLoader.fromJson("x".repeat(ConfigLoader.MAX_CONFIG_CHARS + 1)));
    }

    @Test
    void largeLibraryWithDozensOfTablesSurvivesJsonRoundTrip() {
        ModConfig config = new ModConfig();
        String largeRawPool = "{\"marker\":\"" + "x".repeat(40_000) + "\"}";
        for (int index = 0; index < 32; index++) {
            LootTableDefinition table = table("example:chests/large_" + index, "replace", true);
            LootPoolDefinition pool = new LootPoolDefinition();
            pool.name = "Large pool " + index;
            pool.raw_json = largeRawPool;
            pool.entries.add(entry("minecraft:diamond", 1, 1, 1));
            table.pools.add(pool);
            config.global_config.loot_tables.add(table);
        }

        String json = ConfigLoader.toJson(config);
        ModConfig restored = ConfigLoader.fromJson(json);

        assertTrue(json.length() > 1_000_000, "The regression must exceed the former destructive limit");
        assertNotNull(restored);
        assertEquals(32, restored.global_config.loot_tables.size());
        assertEquals("example:chests/large_31", restored.global_config.loot_tables.get(31).id);
    }

    @Test
    void invalidPrimaryConfigurationIsRecoveredFromBackup(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        ModConfig expected = new ModConfig();
        for (int index = 0; index < 24; index++) {
            expected.global_config.loot_tables.add(table("example:chests/recovered_" + index,
                    "append", true, entry("minecraft:diamond", 1, 1, 1)));
        }
        Files.writeString(primary, "{broken-json");
        Files.writeString(primary.resolveSibling("customloottables.json.bak"), ConfigLoader.toJson(expected));

        ModConfig recovered = ConfigLoader.loadFromPath(primary);

        assertEquals(24, recovered.global_config.loot_tables.size());
        assertEquals(24, ConfigLoader.fromJson(Files.readString(primary)).global_config.loot_tables.size(),
                "Recovery must also repair the primary file for the next launch");
        assertTrue(Files.list(directory).anyMatch(path -> path.getFileName().toString().contains(".invalid-")),
                "The invalid primary must be preserved for diagnosis");
    }

    @Test
    void invalidPrimaryPrefersTheRichestValidRecoveryInsteadOfAnewerEmptyFile(@TempDir Path directory)
            throws Exception {
        Path primary = directory.resolve("customloottables.json");
        Files.writeString(primary, "{broken-json");
        Path previous = primary.resolveSibling("customloottables.json.previous");
        ModConfig rich = new ModConfig();
        rich.global_config.loot_tables.add(table("example:chests/kept", "append", true,
                entry("minecraft:diamond", 1, 1, 1)));
        Files.writeString(previous, ConfigLoader.toJson(rich));
        Path emptyBackup = primary.resolveSibling("customloottables.json.bak");
        Files.writeString(emptyBackup, ConfigLoader.toJson(new ModConfig()));
        Files.setLastModifiedTime(emptyBackup, java.nio.file.attribute.FileTime.fromMillis(
                Files.getLastModifiedTime(previous).toMillis() + 1_000));

        ModConfig recovered = ConfigLoader.loadFromPath(primary);

        assertEquals(1, recovered.global_config.loot_tables.size());
        assertEquals("example:chests/kept", recovered.global_config.loot_tables.getFirst().id);
    }

    @Test
    void validEmptyPrimaryCanExplicitlyRecoverIgnoredBackup(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        ModConfig empty = new ModConfig();
        Files.writeString(primary, ConfigLoader.toJson(empty));

        ModConfig backup = new ModConfig();
        backup.global_config.loot_tables.add(table("example:chests/recovered", "append", true,
                entry("minecraft:diamond", 1, 1, 1)));
        backup.global_config.loot_tables.add(table("example:chests/second", "append", true,
                entry("minecraft:emerald", 1, 1, 1)));
        Files.writeString(primary.resolveSibling("customloottables.json.bak"), ConfigLoader.toJson(backup));

        ConfigLoader.RecoveryPreview preview = ConfigLoader.previewRecovery(primary, empty);
        ConfigLoader.RecoveryResult recovered = ConfigLoader.recoverMissingFromBackup(primary, empty);

        assertTrue(preview.available());
        assertEquals(2, preview.missingTables());
        assertEquals(2, recovered.addedTables());
        assertEquals(2, empty.global_config.loot_tables.size());
        assertEquals(0, ConfigLoader.fromJson(Files.readString(primary)).global_config.loot_tables.size(),
                "Recovery stays staged until the user explicitly presses Save");
    }

    @Test
    void transactionalSavePreservesPreviousValidConfigAndHistory(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        ModConfig previous = new ModConfig();
        previous.global_config.loot_tables.add(table("example:chests/previous", "append", true,
                entry("minecraft:diamond", 1, 1, 1)));
        String previousJson = ConfigLoader.toJson(previous);
        Files.writeString(primary, previousJson);

        ModConfig replacement = new ModConfig();
        replacement.global_config.loot_tables.add(table("example:chests/replacement", "append", true,
                entry("minecraft:emerald", 1, 1, 1)));

        assertTrue(ConfigLoader.savePreparedToPath(primary, ConfigLoader.prepareForSave(replacement)));
        assertEquals("example:chests/previous", ConfigLoader.fromJson(Files.readString(
                primary.resolveSibling("customloottables.json.previous"))).global_config.loot_tables.getFirst().id);
        assertEquals("example:chests/replacement",
                ConfigLoader.fromJson(Files.readString(primary)).global_config.loot_tables.getFirst().id);
        Path history = directory.resolve("customloottables-backups");
        assertTrue(Files.isDirectory(history));
        assertEquals(1L, Files.list(history).count());
        assertEquals("example:chests/replacement", ConfigLoader.fromJson(Files.readString(
                primary.resolveSibling("customloottables.json.last-known-good")))
                .global_config.loot_tables.getFirst().id);
    }

    @Test
    void emptySaveCannotEraseARicherLastKnownGoodMirror(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        ModConfig rich = new ModConfig();
        rich.global_config.loot_tables.add(table("example:chests/important", "append", true,
                entry("minecraft:diamond", 1, 1, 1)));
        assertTrue(ConfigLoader.savePreparedToPath(primary, ConfigLoader.prepareForSave(rich)));

        assertTrue(ConfigLoader.savePreparedToPath(primary, ConfigLoader.prepareForSave(new ModConfig())));
        ModConfig mirror = ConfigLoader.fromJson(Files.readString(
                primary.resolveSibling("customloottables.json.last-known-good")));

        assertNotNull(mirror);
        assertEquals(1, mirror.global_config.loot_tables.size(),
                "A valid but empty save must not erase the richer independent recovery mirror");
        assertEquals("example:chests/important", mirror.global_config.loot_tables.getFirst().id);
    }

    @Test
    void firstSaveCanRecoverFromItsIndependentMirrorAfterPrimaryCorruption(@TempDir Path directory)
            throws Exception {
        Path primary = directory.resolve("customloottables.json");
        ModConfig config = new ModConfig();
        config.global_config.loot_tables.add(table("example:chests/first_save", "append", true,
                entry("minecraft:emerald", 1, 1, 1)));
        assertTrue(ConfigLoader.savePreparedToPath(primary, ConfigLoader.prepareForSave(config)));
        Files.writeString(primary, "{corrupted-after-save");

        ModConfig recovered = ConfigLoader.loadFromPath(primary);

        assertEquals(1, recovered.global_config.loot_tables.size());
        assertEquals("example:chests/first_save", recovered.global_config.loot_tables.getFirst().id);
    }

    @Test
    void manualRecoveryMergesMissingTablesFromEveryWorldWithoutReplacingCurrentOnes(@TempDir Path directory)
            throws Exception {
        Path primary = directory.resolve("customloottables.json");
        ModConfig current = new ModConfig();
        LootTableDefinition currentTable = table("example:chests/current", "replace", true,
                entry("minecraft:emerald", 1, 1, 1));
        current.getOrCreateWorldConfig("world-a", "Current name").loot_tables.add(currentTable);
        Files.writeString(primary, ConfigLoader.toJson(current));

        ModConfig backup = new ModConfig();
        backup.getOrCreateWorldConfig("world-a", "Backup name").loot_tables.add(
                table("example:chests/current", "append", true,
                        entry("minecraft:diamond", 1, 1, 1)));
        backup.getOrCreateWorldConfig("world-a", "Backup name").loot_tables.add(
                table("example:chests/missing", "append", true,
                        entry("minecraft:gold_ingot", 1, 1, 1)));
        backup.getOrCreateWorldConfig("world-b", "Recovered World").loot_tables.add(
                table("example:chests/other_world", "append", true,
                        entry("minecraft:iron_ingot", 1, 1, 1)));
        Files.writeString(primary.resolveSibling("customloottables.json.previous"), ConfigLoader.toJson(backup));

        ConfigLoader.RecoveryPreview preview = ConfigLoader.previewRecovery(primary, current);
        ConfigLoader.RecoveryResult recovered = ConfigLoader.recoverMissingFromBackup(primary, current);

        assertEquals(2, preview.missingTables());
        assertEquals(2, recovered.addedTables());
        assertSame(currentTable, current.findWorldConfig("world-a").loot_tables.getFirst(),
                "An existing world table with the same ID must never be replaced");
        assertEquals(2, current.findWorldConfig("world-a").loot_tables.size());
        assertEquals("example:chests/other_world",
                current.findWorldConfig("world-b").loot_tables.getFirst().id);
        assertEquals("Recovered World", current.world_names.get("world-b"));
    }

    @Test
    void invalidPreparedSaveCannotReplaceAValidConfiguration(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        ModConfig valid = new ModConfig();
        valid.global_config.loot_tables.add(table("example:chests/valid", "append", true,
                entry("minecraft:diamond", 1, 1, 1)));
        String original = ConfigLoader.toJson(valid);
        Files.writeString(primary, original);

        ModConfig invalid = new ModConfig();
        invalid.global_config.loot_tables.add(table("example:chests/invalid", "append", true,
                entry("missingmod:not_an_item", 1, 1, 1)));
        ConfigLoader.PreparedSave prepared = ConfigLoader.prepareForSave(invalid);

        assertFalse(prepared.problems().isEmpty());
        assertFalse(ConfigLoader.savePreparedToPath(primary, prepared));
        assertEquals(original, Files.readString(primary));
        assertFalse(Files.exists(primary.resolveSibling("customloottables.json.tmp")));
    }

    @Test
    void legacyFileIsPreservedOnceBeforeMigration(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("customloottables.json");
        String legacy = """
                {
                  "config_version": 1,
                  "loot_target_version": 0,
                  "loot_tables": [{
                    "id": "example:chests/legacy",
                    "mode": "append",
                    "type": "chest",
                    "enabled": true,
                    "entries": [{"item_id":"minecraft:diamond","weight":1,"min_count":1,"max_count":1}]
                  }]
                }
                """;
        Files.writeString(primary, legacy);

        ModConfig migrated = ConfigLoader.loadFromPath(primary);
        Path backup = primary.resolveSibling("customloottables.json.legacy-backup");

        assertEquals(1, migrated.global_config.loot_tables.size());
        assertEquals(legacy, Files.readString(backup));
        Files.writeString(primary, legacy.replace("legacy", "legacy_changed"));
        ConfigLoader.loadFromPath(primary);
        assertEquals(legacy, Files.readString(backup), "The one-time legacy backup must never be replaced");
    }

    @Test
    void futureConfigurationFormatsAreRejected() {
        assertNull(ConfigLoader.fromJson("{\"config_version\":999,\"loot_target_version\":3}"));
        assertNull(ConfigLoader.fromJson("{\"config_version\":5,\"loot_target_version\":999}"));
    }

    @Test
    void savedConfigurationCarriesWriterVersions() {
        ModConfig restored = ConfigLoader.fromJson(ConfigLoader.prepareForSave(new ModConfig()).json());

        assertNotNull(restored);
        assertFalse(restored.saved_with_mod_version.isBlank());
        assertFalse(restored.saved_with_minecraft_version.isBlank());
    }

    @Test
    void customStackMetadataSurvivesCopyAndJsonRoundTrip() {
        LootEntryDefinition entry = entry("minecraft:diamond_axe", 2, 1, 1);
        entry.stack_data = "  {\"id\":\"minecraft:diamond_axe\"}  ";
        entry.custom_item_name = "  Mending Axe  ";
        entry.source_reference = "  customrecipe:custom_item/mending_axe  ";
        ModConfig config = new ModConfig();
        config.global_config.loot_tables.add(table("minecraft:chests/simple_dungeon", "replace", true, entry));

        LootEntryDefinition copied = entry.copy();
        LootEntryDefinition restored = ConfigLoader.fromJson(ConfigLoader.toJson(config))
                .global_config.loot_tables.get(0).entries.get(0);

        assertEquals(entry.stack_data, copied.stack_data);
        assertEquals(entry.custom_item_name, copied.custom_item_name);
        assertEquals(entry.source_reference, copied.source_reference);
        assertEquals("{\"id\":\"minecraft:diamond_axe\"}", restored.stack_data);
        assertEquals("Mending Axe", restored.custom_item_name);
        assertEquals("customrecipe:custom_item/mending_axe", restored.source_reference);
    }

    @Test
    void poolAndWeightedEnchantmentConfigurationSurviveRoundTrip() {
        LootTableDefinition table = table("minecraft:chests/simple_dungeon", "replace", true);
        LootPoolDefinition first = new LootPoolDefinition();
        first.name = "Rare gear";
        first.rolls = 2;
        first.bonus_rolls = 0.5D;
        first.conditions_json = "[{\"condition\":\"minecraft:random_chance\",\"chance\":0.5}]";
        LootEntryDefinition sword = entry("minecraft:diamond_sword", 3, 1, 1);
        EnchantmentDefinition sharpness = new EnchantmentDefinition();
        sharpness.enchantment_id = "minecraft:sharpness";
        sharpness.chance = 35.5D;
        sharpness.level_weights.addAll(List.of(0, 2, 5, 1, 0));
        sword.enchantments.add(sharpness);
        sword.disable_vanilla_enchantments = true;
        first.entries.add(sword);
        LootPoolDefinition empty = new LootPoolDefinition();
        empty.name = "Context-only pool";
        empty.functions_json = "[{\"function\":\"minecraft:explosion_decay\"}]";
        table.pools.add(first);
        table.pools.add(empty);
        ModConfig config = new ModConfig();
        config.global_config.loot_tables.add(table);

        LootTableDefinition restored = ConfigLoader.fromJson(ConfigLoader.toJson(config))
                .global_config.loot_tables.getFirst();

        assertEquals(2, restored.pools.size());
        assertEquals(2, restored.pools.getFirst().rolls);
        assertEquals(0.5D, restored.pools.getFirst().bonus_rolls);
        assertEquals("Rare gear", restored.pools.getFirst().name);
        assertEquals(35.5D, restored.pools.getFirst().entries.getFirst().enchantments.getFirst().chance);
        assertEquals(List.of(0, 2, 5, 1, 0),
                restored.pools.getFirst().entries.getFirst().enchantments.getFirst().level_weights);
        assertTrue(restored.pools.getFirst().entries.getFirst().disable_vanilla_enchantments);
        assertTrue(sword.copy().disable_vanilla_enchantments);
        assertTrue(restored.pools.get(1).entries.isEmpty(), "Empty pools must not disappear during normalization");
    }

    @Test
    void weightedLevelSelectionHonoursZeroWeightsAndBoundaries() {
        List<Integer> weights = List.of(0, 2, 0, 3);
        assertEquals(2, WeightedEnchantmentsLootFunction.chooseLevel(weights, 0));
        assertEquals(2, WeightedEnchantmentsLootFunction.chooseLevel(weights, 1));
        assertEquals(4, WeightedEnchantmentsLootFunction.chooseLevel(weights, 2));
        assertEquals(4, WeightedEnchantmentsLootFunction.chooseLevel(weights, 4));
        assertEquals(0, WeightedEnchantmentsLootFunction.chooseLevel(weights, 5));
    }

    @Test
    void weightedEnchantmentsTurnPlainLootBooksIntoEnchantedBooks() {
        ItemStack book = new ItemStack(Items.BOOK, 2);
        ItemStack converted = WeightedEnchantmentsLootFunction.prepareEnchantableStack(book);

        assertEquals(Items.ENCHANTED_BOOK, converted.getItem());
        assertEquals(2, converted.getCount());

        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        assertSame(sword, WeightedEnchantmentsLootFunction.prepareEnchantableStack(sword));
    }

    @Test
    void disablingVanillaEnchantmentsRemovesOnlyOriginalEnchantFunctions() {
        JsonObject entry = JsonParser.parseString("""
                {"functions":[
                  {"function":"minecraft:enchant_randomly"},
                  {"function":"minecraft:set_name","name":"Treasure"}
                ]}
                """).getAsJsonObject();
        EnchantmentDefinition mending = new EnchantmentDefinition();
        mending.enchantment_id = "minecraft:mending";
        mending.chance = 25.0D;
        mending.level_weights.add(1);

        LootTableInjector.updateWeightedEnchantmentsFunction(entry, List.of(mending), true);

        JsonArray functions = entry.getAsJsonArray("functions");
        assertEquals(2, functions.size());
        assertEquals("minecraft:set_name", functions.get(0).getAsJsonObject().get("function").getAsString());
        assertEquals("customloottables:weighted_enchantments",
                functions.get(1).getAsJsonObject().get("function").getAsString());
    }

    @Test
    void forcedVanillaLootBookCanBeReplacedByCustomWeightedEnchantments() {
        LootEntryDefinition book = entry("minecraft:book", 3, 1, 1);
        book.raw_json = """
                {"type":"minecraft:item","name":"minecraft:book","weight":3,"functions":[
                  {"function":"minecraft:enchant_randomly","options":"minecraft:swift_sneak"}
                ]}
                """;
        book.disable_vanilla_enchantments = true;
        EnchantmentDefinition mending = new EnchantmentDefinition();
        mending.enchantment_id = "minecraft:mending";
        mending.chance = 100.0D;
        mending.level_weights.add(1);
        book.enchantments.add(mending);

        JsonObject materialized = LootTableInjector.materializeEntryJson(book);
        JsonArray functions = materialized.getAsJsonArray("functions");

        assertEquals("minecraft:book", materialized.get("name").getAsString());
        assertEquals(1, functions.size());
        assertEquals("customloottables:weighted_enchantments",
                functions.get(0).getAsJsonObject().get("function").getAsString());
        assertEquals("minecraft:mending", functions.get(0).getAsJsonObject()
                .getAsJsonArray("options").get(0).getAsJsonObject()
                .get("enchantment").getAsString());
    }

    @Test
    void explorationMapFunctionIsDetectedWithMinecraftDefaults() {
        MapGenerationDefinition map = MapGenerationDefinition.fromFunctions("""
                [{"function":"minecraft:exploration_map","decoration":"minecraft:red_x",
                  "zoom":1,"skip_existing_chunks":false},
                 {"function":"minecraft:set_name","name":{"translate":"filled_map.buried_treasure"}}]
                """);

        assertTrue(map.enabled);
        assertEquals("minecraft:on_treasure_maps", map.destination);
        assertEquals("minecraft:red_x", map.decoration);
        assertEquals(1, map.zoom);
        assertEquals(50, map.search_radius);
        assertFalse(map.skip_existing_chunks);
    }

    @Test
    void editedExplorationMapPreservesOtherAndUnknownFunctions() {
        LootEntryDefinition mapEntry = entry("minecraft:map", 1, 1, 1);
        mapEntry.raw_json = """
                {"type":"minecraft:item","name":"minecraft:map","functions":[
                  {"function":"minecraft:exploration_map","decoration":"minecraft:red_x",
                   "custom_future_property":7},
                  {"function":"minecraft:set_name","name":{"translate":"filled_map.buried_treasure"},
                   "target":"item_name"}
                ]}
                """;
        mapEntry.map_generation = new MapGenerationDefinition();
        mapEntry.map_generation.enabled = true;
        mapEntry.map_generation.modified = true;
        mapEntry.map_generation.destination = "minecraft:on_ocean_explorer_maps";
        mapEntry.map_generation.decoration = "minecraft:monument";
        mapEntry.map_generation.zoom = 3;
        mapEntry.map_generation.search_radius = 80;
        mapEntry.map_generation.skip_existing_chunks = false;
        mapEntry.map_generation.raw_json = """
                {"function":"minecraft:exploration_map","decoration":"minecraft:red_x",
                 "custom_future_property":7}
                """;

        JsonArray functions = LootTableInjector.materializeEntryJson(mapEntry).getAsJsonArray("functions");
        JsonObject exploration = functions.get(0).getAsJsonObject();
        assertEquals("minecraft:on_ocean_explorer_maps", exploration.get("destination").getAsString());
        assertEquals("minecraft:monument", exploration.get("decoration").getAsString());
        assertEquals(3, exploration.get("zoom").getAsInt());
        assertEquals(80, exploration.get("search_radius").getAsInt());
        assertEquals(7, exploration.get("custom_future_property").getAsInt());
        assertEquals("minecraft:set_name", functions.get(1).getAsJsonObject().get("function").getAsString());
    }

    @Test
    void disablingExplorationMapLeavesItsMapNameFunctionUntouched() {
        LootEntryDefinition mapEntry = entry("minecraft:map", 1, 1, 1);
        mapEntry.raw_json = """
                {"type":"minecraft:item","name":"minecraft:map","functions":[
                  {"function":"minecraft:exploration_map"},
                  {"function":"minecraft:set_name","name":{"translate":"filled_map.buried_treasure"}}
                ]}
                """;
        mapEntry.map_generation = new MapGenerationDefinition();
        mapEntry.map_generation.enabled = false;
        mapEntry.map_generation.modified = true;

        JsonArray functions = LootTableInjector.materializeEntryJson(mapEntry).getAsJsonArray("functions");
        assertEquals(1, functions.size());
        assertEquals("minecraft:set_name", functions.get(0).getAsJsonObject().get("function").getAsString());
    }

    @Test
    void emptyEntriesKeepTheirWeightAndNeverBecomeFakeItems() {
        LootEntryDefinition empty = entry("minecraft:empty", 7, 0, 0);
        empty.entry_type = "empty";
        empty.raw_json = "{\"type\":\"minecraft:empty\",\"weight\":2,"
                + "\"conditions\":[{\"condition\":\"minecraft:random_chance\",\"chance\":0.5}]}";

        JsonObject json = LootTableInjector.materializeEntryJson(empty);

        assertEquals("minecraft:empty", json.get("type").getAsString());
        assertEquals(7, json.get("weight").getAsInt());
        assertFalse(json.has("name"));
        assertTrue(json.has("conditions"));
    }

    @Test
    void editedEntryConditionsReplacePreservedConditionsWithoutLosingTheEntry() {
        LootEntryDefinition diamond = entry("minecraft:diamond", 2, 1, 1);
        diamond.raw_json = """
                {"type":"minecraft:item","name":"minecraft:diamond","weight":2,
                 "conditions":[{"condition":"minecraft:survives_explosion"}]}
                """;
        diamond.conditions_json = """
                [{"condition":"minecraft:entity_properties","entity":"attacker",
                  "predicate":{"type":"#minecraft:skeletons"}}]
                """;
        diamond.conditions_modified = true;

        JsonObject json = LootTableInjector.materializeEntryJson(diamond);

        assertEquals("minecraft:diamond", json.get("name").getAsString());
        JsonObject condition = json.getAsJsonArray("conditions").get(0).getAsJsonObject();
        assertEquals("minecraft:entity_properties", condition.get("condition").getAsString());
        assertEquals("#minecraft:skeletons",
                condition.getAsJsonObject("predicate").get("type").getAsString());
    }

    @Test
    void structuralTagEntriesKeepTheirIdentityAndEditableWeight() {
        LootEntryDefinition tag = entry("", 9, 0, 0);
        tag.entry_type = "tag";
        tag.source_reference = "#minecraft:creeper_drop_music_discs";
        tag.raw_json = """
                {"type":"minecraft:tag","name":"minecraft:creeper_drop_music_discs",
                 "expand":true,"weight":1}
                """;

        JsonObject json = LootTableInjector.materializeEntryJson(tag);

        assertEquals("minecraft:tag", json.get("type").getAsString());
        assertEquals("minecraft:creeper_drop_music_discs", json.get("name").getAsString());
        assertTrue(json.get("expand").getAsBoolean());
        assertEquals(9, json.get("weight").getAsInt());
    }

    @Test
    void editedRollRangeIsMaterializedAsAUniformProvider() {
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.raw_json = "{\"rolls\":1,\"bonus_rolls\":0,\"entries\":[]}";
        pool.rolls = 4;
        pool.rolls_json = "{\"type\":\"minecraft:uniform\",\"min\":4,\"max\":10}";
        pool.rolls_provider_modified = true;

        JsonObject json = LootTableInjector.materializePoolJson(pool);
        JsonObject rolls = json.getAsJsonObject("rolls");

        assertEquals("minecraft:uniform", rolls.get("type").getAsString());
        assertEquals(4, rolls.get("min").getAsInt());
        assertEquals(10, rolls.get("max").getAsInt());
    }

    @Test
    void structuralPreviewKeepsEmptyPoolsAndTopLevelReferencesSeparate() {
        Map<String, String> tables = Map.of(
                "test:root", """
                        {"type":"minecraft:chest","pools":[
                          {"rolls":0,"conditions":[{"condition":"minecraft:random_chance","chance":0.1}],
                           "functions":[{"function":"minecraft:explosion_decay"}],"entries":[]},
                          {"rolls":2,"bonus_rolls":0.5,"entries":[
                            {"type":"minecraft:tag","name":"test:gems"},
                            {"type":"minecraft:loot_table","value":"test:nested"}
                          ]}
                        ]}
                        """,
                "test:nested", """
                        {"pools":[{"rolls":1,"entries":[
                          {"type":"minecraft:item","name":"minecraft:apple"}
                        ]}]}
                        """);
        LootTablePreview preview = LootTablePreviewParser.parse("test:root", reader(tables,
                Map.of("test:gems", "{\"values\":[\"minecraft:diamond\",\"minecraft:emerald\"]}")));

        assertEquals(2, preview.pools().size());
        assertTrue(preview.pools().getFirst().entries().isEmpty());
        assertTrue(preview.pools().getFirst().conditional());
        assertTrue(preview.pools().getFirst().functional());
        assertEquals(2, preview.pools().get(1).entries().size(),
                "Expanded tag/nested items must not become duplicate top-level entries");
        assertEquals("tag", preview.pools().get(1).entries().getFirst().entryType());
        assertEquals("loot_table", preview.pools().get(1).entries().get(1).entryType());
        assertTrue(preview.entries().stream().anyMatch(entry -> entry.itemId().equals("minecraft:apple")));
    }

    @Test
    void previewExpandsVanillaEnchantmentTagsForItemTooltips() {
        String json = """
                {"type":"minecraft:chest","pools":[{"rolls":1,"entries":[{
                  "type":"minecraft:item","name":"minecraft:diamond_shovel",
                  "functions":[{"function":"minecraft:enchant_randomly",
                    "options":"#minecraft:on_random_loot"}]
                }]}]}
                """;
        LootTablePreview preview = LootTablePreviewParser.parse("test:enchanted", new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String id) { return Optional.of(json); }
            @Override public Optional<String> itemTag(String id) { return Optional.empty(); }
            @Override public List<String> enchantmentOptions(String selector, String itemId,
                                                              boolean onlyCompatible) {
                assertEquals("#minecraft:on_random_loot", selector);
                assertEquals("minecraft:diamond_shovel", itemId);
                assertTrue(onlyCompatible);
                return List.of("minecraft:efficiency", "minecraft:fortune", "minecraft:unbreaking");
            }
        });

        List<String> rules = preview.pools().getFirst().entries().getFirst().enchantmentFunctions();
        assertTrue(rules.getFirst().contains("3 possible"));
        assertTrue(rules.stream().anyMatch(line -> line.contains("minecraft:fortune")));
    }

    @Test
    void previewKeepsEveryRandomEnchantmentRuleWhenBookEntriesAreMerged() {
        String json = """
                {"type":"minecraft:chest","pools":[{"rolls":1,"entries":[
                  {"type":"minecraft:item","name":"minecraft:book","functions":[
                    {"function":"minecraft:enchant_randomly"}]},
                  {"type":"minecraft:item","name":"minecraft:book","functions":[
                    {"function":"minecraft:set_enchantments",
                     "enchantments":{"minecraft:mending":1}}]}
                ]}]}
                """;
        LootTablePreview preview = LootTablePreviewParser.parse("test:books",
                new LootTablePreviewParser.ResourceReader() {
                    @Override public Optional<String> lootTable(String id) { return Optional.of(json); }
                    @Override public Optional<String> itemTag(String id) { return Optional.empty(); }
                    @Override public List<String> enchantmentOptions(String selector, String itemId,
                                                                      boolean onlyCompatible) {
                        assertEquals("", selector);
                        assertEquals("minecraft:book", itemId);
                        return List.of("minecraft:fire_protection", "minecraft:mending");
                    }
                });

        List<String> rules = preview.entries().getFirst().enchantmentFunctions();
        assertTrue(rules.stream().anyMatch(line -> line.contains("minecraft:fire_protection")));
        assertTrue(rules.stream().anyMatch(line -> line.contains("set_enchantments · minecraft:mending")));
    }

    @Test
    void customRecipeBridgeReadsSavedCustomItemsWithoutModClasses() throws Exception {
        Path config = Files.createTempFile("customrecipe-bridge", ".json");
        Files.writeString(config, """
                {"custom_items":[
                  {"id":"mending_axe","name":"Mending Axe","item_id":"minecraft:diamond_axe",
                   "stack_data":"{\\\"id\\\":\\\"minecraft:diamond_axe\\\"}"},
                  {"id":"invalid","item_id":"minecraft:stone","stack_data":""}
                ]}
                """);

        var items = CustomRecipeItemBridge.load(config);

        assertEquals(1, items.size());
        assertEquals("customrecipe:custom_item/mending_axe", items.get(0).sourceReference());
        assertEquals("Mending Axe", items.get(0).name());
        assertEquals("minecraft:diamond_axe", items.get(0).itemId());
        assertEquals("{\"id\":\"minecraft:diamond_axe\"}", items.get(0).stackData());
    }

    @Test
    void previewParserFindsItemsTagsNestedTablesAndConditions() {
        Map<String, String> tables = new LinkedHashMap<>();
        tables.put("test:root", """
                {
                  "type":"minecraft:chest",
                  "pools":[{
                    "rolls":{"min":1,"max":3},
                    "entries":[
                      {"type":"minecraft:item","name":"minecraft:diamond","weight":3,
                       "functions":[{"function":"minecraft:set_count","count":{"min":2,"max":4}}]},
                      {"type":"minecraft:tag","name":"test:gems"},
                      {"type":"minecraft:loot_table","value":"test:nested",
                       "conditions":[{"condition":"minecraft:random_chance","chance":0.5}]}
                    ]
                  }]
                }
                """);
        tables.put("test:nested", """
                {"pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:apple"}]}]}
                """);
        Map<String, String> tags = Map.of("test:gems", """
                {"values":["minecraft:emerald","minecraft:diamond"]}
                """);

        LootTablePreview preview = LootTablePreviewParser.parse("test:root", reader(tables, tags));

        assertTrue(preview.available());
        assertEquals("chest", preview.type());
        assertEquals("1–3", preview.poolRolls().getFirst());
        assertTrue(preview.conditional());
        assertFalse(preview.dynamic());
        assertEquals(3, preview.entries().size());
        LootTablePreview.Entry diamond = preview.entries().stream()
                .filter(entry -> entry.itemId().equals("minecraft:diamond")).findFirst().orElseThrow();
        assertEquals(3, diamond.weight());
        assertEquals(1, diamond.minCount());
        assertEquals(4, diamond.maxCount());
        assertTrue(preview.entries().stream().anyMatch(entry -> entry.itemId().equals("minecraft:emerald")));
        assertTrue(preview.entries().stream().anyMatch(entry -> entry.itemId().equals("minecraft:apple")
                && entry.conditional()));
    }

    @Test
    void previewParserReportsUnavailableAndDynamicTablesSafely() {
        LootTablePreview missing = LootTablePreviewParser.parse("test:missing", reader(Map.of(), Map.of()));
        assertFalse(missing.available());

        Map<String, String> tables = Map.of("test:dynamic", """
                {"pools":[{"rolls":1,"entries":[{"type":"minecraft:dynamic","name":"minecraft:contents"}]}]}
                """);
        LootTablePreview dynamic = LootTablePreviewParser.parse("test:dynamic", reader(tables, Map.of()));
        assertTrue(dynamic.available());
        assertTrue(dynamic.dynamic());
    }

    @Test
    void doorsBedsAndTallBlocksUseOnlyOneLootProducingHalf() {
        assertEquals(LootTableInjector.MultiBlockGuard.LOWER_HALF,
                LootTableInjector.multiBlockGuard(Identifier.fromNamespaceAndPath("minecraft", "blocks/oak_door")));
        assertEquals(LootTableInjector.MultiBlockGuard.BED_HEAD,
                LootTableInjector.multiBlockGuard(Identifier.fromNamespaceAndPath("minecraft", "blocks/red_bed")));
        assertEquals(LootTableInjector.MultiBlockGuard.LOWER_HALF,
                LootTableInjector.multiBlockGuard(Identifier.fromNamespaceAndPath("minecraft", "blocks/sunflower")));
        assertEquals(LootTableInjector.MultiBlockGuard.NONE,
                LootTableInjector.multiBlockGuard(Identifier.fromNamespaceAndPath("minecraft", "blocks/stone")));
        assertEquals(LootTableInjector.MultiBlockGuard.NONE,
                LootTableInjector.multiBlockGuard(Identifier.fromNamespaceAndPath("minecraft", "chests/simple_dungeon")));
    }

    @Test
    void legacyStructurePresetUpgradesToWholeStructureAreaCondition() {
        var legacy = JsonParser.parseString("""
                {"condition":"minecraft:location_check",
                 "predicate":{"structures":"#minecraft:village"}}
                """);

        JsonObject upgraded = LootTableInjector.upgradeLegacyLocationCondition(legacy).getAsJsonObject();

        assertEquals("customloottables:structure_area", upgraded.get("condition").getAsString());
        assertEquals("#minecraft:village", upgraded.get("structures").getAsString());
    }

    @Test
    void legacyBiomePresetUpgradesToDirectBiomeLocationCondition() {
        var legacy = JsonParser.parseString("""
                {"condition":"minecraft:location_check",
                 "predicate":{"biomes":["minecraft:plains"]}}
                """);

        JsonObject upgraded = LootTableInjector.upgradeLegacyLocationCondition(legacy).getAsJsonObject();

        assertEquals("customloottables:biome_location", upgraded.get("condition").getAsString());
        assertEquals("minecraft:plains", upgraded.getAsJsonArray("biomes").get(0).getAsString());
    }

    @Test
    void worldIdsAreStableButIsolatedBySavePath() {
        String first = WorldLootTableAssignments.worldId(Path.of("test-saves", "world-a"));
        String same = WorldLootTableAssignments.worldId(Path.of("test-saves", ".", "world-a"));
        String other = WorldLootTableAssignments.worldId(Path.of("test-saves", "world-b"));

        assertEquals(first, same);
        assertTrue(first.startsWith("world-"));
        assertFalse(first.equals(other));
    }

    private static LootTableDefinition table(String id, String mode, boolean enabled,
                                             LootEntryDefinition... entries) {
        LootTableDefinition table = new LootTableDefinition();
        table.id = id;
        table.mode = mode;
        table.enabled = enabled;
        table.entries.clear();
        table.entries.addAll(java.util.List.of(entries));
        return table;
    }

    private static LootEntryDefinition entry(String id, int weight, int min, int max) {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = id;
        entry.weight = weight;
        entry.min_count = min;
        entry.max_count = max;
        return entry;
    }

    private static LootTablePreviewParser.ResourceReader reader(Map<String, String> tables,
                                                                Map<String, String> tags) {
        return new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String id) { return Optional.ofNullable(tables.get(id)); }
            @Override public Optional<String> itemTag(String id) { return Optional.ofNullable(tags.get(id)); }
        };
    }
}

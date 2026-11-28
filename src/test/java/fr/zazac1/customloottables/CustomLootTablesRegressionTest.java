package fr.zazac1.customloottables;

import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import com.google.gson.JsonParser;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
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
    static void initializeMinecraftRegistries() { MinecraftTestBootstrap.initialize(); }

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

        assertFalse(LootTableInjector.shouldSuppressMultiBlockDrops(Blocks.OAK_DOOR.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)));
        assertTrue(LootTableInjector.shouldSuppressMultiBlockDrops(Blocks.OAK_DOOR.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)));
        assertFalse(LootTableInjector.shouldSuppressMultiBlockDrops(Blocks.BED.red().defaultBlockState()
                .setValue(BlockStateProperties.BED_PART, BedPart.HEAD)));
        assertTrue(LootTableInjector.shouldSuppressMultiBlockDrops(Blocks.BED.red().defaultBlockState()
                .setValue(BlockStateProperties.BED_PART, BedPart.FOOT)));
        assertFalse(LootTableInjector.shouldSuppressMultiBlockDrops(Blocks.STONE.defaultBlockState()));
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
        assertEquals("example:chests/kept", recovered.global_config.loot_tables.get(0).id);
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
                primary.resolveSibling("customloottables.json.previous"))).global_config.loot_tables.get(0).id);
        assertEquals("example:chests/replacement",
                ConfigLoader.fromJson(Files.readString(primary)).global_config.loot_tables.get(0).id);
        Path history = directory.resolve("customloottables-backups");
        assertTrue(Files.isDirectory(history));
        assertEquals(1L, Files.list(history).count());
        assertEquals("example:chests/replacement", ConfigLoader.fromJson(Files.readString(
                primary.resolveSibling("customloottables.json.last-known-good")))
                .global_config.loot_tables.get(0).id);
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
        assertEquals("example:chests/important", mirror.global_config.loot_tables.get(0).id);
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
        assertEquals("example:chests/first_save", recovered.global_config.loot_tables.get(0).id);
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
        assertSame(currentTable, current.findWorldConfig("world-a").loot_tables.get(0),
                "An existing world table with the same ID must never be replaced");
        assertEquals(2, current.findWorldConfig("world-a").loot_tables.size());
        assertEquals("example:chests/other_world",
                current.findWorldConfig("world-b").loot_tables.get(0).id);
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
}

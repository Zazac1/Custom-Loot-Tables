package fr.zazac1.customloottables;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ConfigLoader {
    private static final int CURRENT_CONFIG_VERSION = 5;
    private static final int CURRENT_LOOT_TARGET_VERSION = 3;
    /** Large modded tables can legitimately make the shared library several megabytes. */
    public static final int MAX_CONFIG_CHARS = 16 * 1024 * 1024;
    public static final long MAX_CONFIG_BYTES = 32L * 1024L * 1024L;
    private static final int BACKUP_RETENTION = 20;
    private static final int MAX_WORLD_CONFIGS = 4_096;
    private static final int MAX_TABLES_PER_TARGET = 4_096;
    private static final int MAX_TOTAL_TABLES = 16_384;
    private static final int MAX_ENTRIES_PER_TABLE = 1_024;
    private static final int MAX_POOLS_PER_TABLE = 256;
    private static final int MAX_TOTAL_ENTRIES = 65_536;
    private static final int MAX_IDENTIFIER_CHARS = 512;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = configPath();
    private static List<String> validateNormalized(ModConfig normalized, RegistryLookup registries) {
        List<String> problems = new ArrayList<>();
        if (normalized.default_editor_target_id.length() > 256
                || normalized.default_editor_target_name.length() > 256) {
            problems.add("The default editor target is invalid.");
        }
        if (normalized.world_configs.size() > MAX_WORLD_CONFIGS) {
            problems.add("Too many world configurations (maximum " + MAX_WORLD_CONFIGS + ").");
        }
        normalized.world_configs.keySet().stream()
                .filter(id -> id.length() > 256)
                .findFirst()
                .ifPresent(id -> problems.add("A world identifier is too long."));
        normalized.world_names.values().stream()
                .filter(name -> name != null && name.length() > 256)
                .findFirst()
                .ifPresent(name -> problems.add("A world name is too long."));
        int[] totals = {0, 0};
        validateTarget("Global", normalized.global_config, problems, totals, registries);
        normalized.world_configs.forEach((id, target) ->
                validateTarget(normalized.world_names.getOrDefault(id, id), target, problems, totals, registries));
        if (totals[0] > MAX_TOTAL_TABLES) {
            problems.add("Too many configured loot tables (maximum " + MAX_TOTAL_TABLES + ").");
        }
        if (totals[1] > MAX_TOTAL_ENTRIES) {
            problems.add("Too many configured loot entries (maximum " + MAX_TOTAL_ENTRIES + ").");
        }
        return problems;
    }

    static List<String> validate(ModConfig config, RegistryLookup registries) {
        return validateNormalized(copy(config), registries);
    }

    interface RegistryLookup {
        boolean itemExists(ResourceLocation id);
        boolean enchantmentExists(ResourceLocation id);
    }

    private static Path configPath() {
        String testDirectory = System.getProperty("customloottables.testConfigDir");
        if (testDirectory != null && !testDirectory.isBlank()) {
            return Path.of(testDirectory).resolve("customloottables.json");
        }
        return resolveConfigPath();
    }

    private static Path resolveConfigPath() {
        try {
            return FMLPaths.CONFIGDIR.get().resolve("customloottables.json");
        } catch (Throwable ignored) {
            return Path.of(System.getProperty("java.io.tmpdir"), "customloottables-tests",
                    "customloottables.json");
        }
    }

    private static RegistryLookup minecraftRegistries() {
        return new RegistryLookup() {
            @Override public boolean itemExists(ResourceLocation id) { return Registry.ITEM.containsKey(id); }
            @Override public boolean enchantmentExists(ResourceLocation id) { return Registry.ENCHANTMENT.containsKey(id); }
        };
    }

    private static ModConfig cached;
    /** Prevents background world synchronization from replacing an unreadable primary with defaults. */
    private static boolean automaticSavesBlocked;

    public static synchronized ModConfig get() {
        if (cached == null) cached = load();
        return cached;
    }

    public static synchronized void invalidate() {
        cached = null;
    }

    public static synchronized boolean saveAndInvalidate(ModConfig config) {
        if (automaticSavesBlocked) {
            CustomLootTablesMod.LOGGER.error(
                    "Automatic configuration save blocked because {} could not be recovered", PATH);
            return false;
        }
        return savePrepared(prepareForSave(config));
    }

    /** Normalizes, validates and serializes one immutable save snapshot in a single pass. */
    public static PreparedSave prepareForSave(ModConfig config) {
        ModConfig normalized = copy(config);
        stampSaveMetadata(normalized);
        return new PreparedSave(normalized, GSON.toJson(normalized),
                List.copyOf(validateNormalized(normalized)));
    }

    public static synchronized boolean savePrepared(PreparedSave prepared) {
        if (!savePreparedToPath(PATH, prepared)) return false;
        cached = prepared.config();
        automaticSavesBlocked = false;
        return true;
    }

    /** Transactional writer shared by production and disk-safety regression tests. */
    static boolean savePreparedToPath(Path path, PreparedSave prepared) {
        if (path == null || prepared == null || prepared.config() == null || prepared.json() == null
                || prepared.json().length() > MAX_CONFIG_CHARS || !prepared.problems().isEmpty()) return false;
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            ModConfig active = readConfig(path);
            if (active == null && Files.exists(path)) {
                if (isNewerConfigOnDisk(path)) {
                    CustomLootTablesMod.LOGGER.warn("Refusing to overwrite a newer configuration at {}", path);
                    return false;
                }
                preserveInvalidConfig(path);
            }
            if (active != null) {
                createHistoricalBackup(path);
                Files.copy(path, path.resolveSibling(path.getFileName() + ".previous"),
                        StandardCopyOption.REPLACE_EXISTING);
                Files.copy(path, path.resolveSibling(path.getFileName() + ".bak"),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            writeDurably(temporary, prepared.json());
            if (Files.size(temporary) > MAX_CONFIG_BYTES || readConfig(temporary) == null) {
                throw new IOException("The temporary configuration failed validation.");
            }
            moveReplacing(temporary, path);
            ModConfig committed = readConfig(path);
            if (committed == null) {
                RecoveryCandidate recovery = richestValidRecovery(path);
                if (recovery != null) restoreRecoveredConfig(path, recovery.path(), recovery.config());
                throw new IOException("The committed configuration failed its verification read.");
            }
            updateLastKnownGood(path, prepared.json(), committed);
            return true;
        } catch (IOException error) {
            CustomLootTablesMod.LOGGER.error("Could not save {}", path, error);
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupError) {
                CustomLootTablesMod.LOGGER.warn("Could not remove temporary configuration {}", temporary,
                        cleanupError);
            }
            return false;
        }
    }

    private static void writeDurably(Path path, String json) throws IOException {
        Files.writeString(path, json, StandardCharsets.UTF_8);
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }

    private static void moveReplacing(Path source, Path destination) throws IOException {
        try {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Keeps an independently validated recovery mirror. A smaller/empty configuration never replaces a
     * richer mirror, while equally rich edits continue to refresh it.
     */
    private static void updateLastKnownGood(Path primary, String json, ModConfig committed) {
        Path mirror = primary.resolveSibling(primary.getFileName() + ".last-known-good");
        ModConfig existing = readConfig(mirror);
        if (existing != null && recoveryScore(existing) > recoveryScore(committed)) return;
        Path temporary = mirror.resolveSibling(mirror.getFileName() + ".tmp");
        try {
            writeDurably(temporary, json);
            if (readConfig(temporary) == null) throw new IOException("Recovery mirror validation failed.");
            moveReplacing(temporary, mirror);
        } catch (IOException error) {
            CustomLootTablesMod.LOGGER.warn("Could not refresh last-known-good configuration {}", mirror, error);
            try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
        }
    }

    public static String toJson(ModConfig config) {
        ModConfig normalized = copy(config);
        stampSaveMetadata(normalized);
        return GSON.toJson(normalized);
    }

    public static ModConfig fromJson(String json) {
        if (json == null || json.length() > MAX_CONFIG_CHARS) return null;
        try {
            JsonElement root = JsonParser.parseString(json);
            return root.isJsonObject() ? parseConfiguration(root.getAsJsonObject()) : null;
        } catch (RuntimeException error) {
            return null;
        }
    }

    private static ModConfig parseConfiguration(JsonObject object) {
        if (isNewerConfiguration(object) || object.has("share_file_version") || object.has("format")) return null;
        if (!object.has("global_config") && !object.has("world_configs") && !object.has("loot_tables")) return null;
        return normalize(GSON.fromJson(object, ModConfig.class));
    }

    private static boolean isNewerConfiguration(JsonObject object) {
        return exceedsVersion(object, "config_version", CURRENT_CONFIG_VERSION)
                || exceedsVersion(object, "loot_target_version", CURRENT_LOOT_TARGET_VERSION);
    }

    private static boolean exceedsVersion(JsonObject object, String key, int version) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive()) return false;
        try { return value.getAsBigDecimal().compareTo(java.math.BigDecimal.valueOf(version)) > 0; }
        catch (NumberFormatException ignored) { return false; }
    }

    public static ModConfig copy(ModConfig config) {
        ModConfig copy = GSON.fromJson(GSON.toJson(config), ModConfig.class);
        return normalize(copy == null ? new ModConfig() : copy);
    }

    public static List<String> validate(ModConfig config) {
        return validateNormalized(copy(config));
    }

    private static List<String> validateNormalized(ModConfig normalized) {
        return validateNormalized(normalized, minecraftRegistries());
    }

    public record PreparedSave(ModConfig config, String json, List<String> problems) {}

    private static void validateTarget(String targetName, LootTargetConfig target, List<String> problems,
                                       int[] totals, RegistryLookup registries) {
        totals[0] += target.loot_tables.size();
        if (target.loot_tables.size() > MAX_TABLES_PER_TARGET) {
            problems.add(targetName + " — too many loot tables (maximum " + MAX_TABLES_PER_TARGET + ").");
        }
        Set<String> ids = new HashSet<>();
        int index = 0;
        for (LootTableDefinition table : target.loot_tables) {
            index++;
            int entryCount = table.entryCount();
            totals[1] += entryCount;
            if (entryCount > MAX_ENTRIES_PER_TABLE) {
                problems.add(targetName + " — " + table.id + ": too many entries (maximum "
                        + MAX_ENTRIES_PER_TABLE + ").");
            }
            if (table.pools.size() > MAX_POOLS_PER_TABLE) {
                problems.add(targetName + " — " + table.id + ": too many pools (maximum "
                        + MAX_POOLS_PER_TABLE + ").");
            }
            ResourceLocation tableId = table.id.length() <= MAX_IDENTIFIER_CHARS
                    ? ResourceLocation.tryParse(table.id) : null;
            if (tableId == null) problems.add(targetName + " — loot table " + index + ": invalid identifier.");
            if (tableId != null && !ids.add(table.id)) problems.add(targetName + " — duplicate loot table: " + table.id);
            if (table.enabled && entryCount == 0 && !"empty".equals(table.mode)) {
                problems.add(targetName + " — " + table.id + ": add at least one item.");
            }
            for (LootEntryDefinition entry : table.allEntries()) {
                if (!entry.enabled) continue;
                if ("empty".equals(entry.entry_type)) continue;
                if (!"item".equals(entry.entry_type) && !entry.raw_json.isBlank()) continue;
                ResourceLocation itemId = entry.item_id.length() <= MAX_IDENTIFIER_CHARS
                        ? ResourceLocation.tryParse(entry.item_id) : null;
                if (itemId == null || !registries.itemExists(itemId)) {
                    problems.add(targetName + " — " + table.id + ": unknown item " + entry.item_id);
                }
                Set<String> enchantments = new HashSet<>();
                for (EnchantmentDefinition enchantment : entry.enchantments) {
                    ResourceLocation enchantmentId = ResourceLocation.tryParse(enchantment.enchantment_id);
                    if (enchantmentId == null) {
                        problems.add(targetName + " — " + table.id + ": invalid enchantment "
                                + enchantment.enchantment_id);
                    } else if (!registries.enchantmentExists(enchantmentId)) {
                        problems.add(targetName + " — " + table.id + ": unknown enchantment "
                                + enchantment.enchantment_id);
                    } else if (!enchantments.add(enchantment.enchantment_id)) {
                        problems.add(targetName + " — " + table.id + ": duplicate enchantment "
                                + enchantment.enchantment_id);
                    }
                    if (enchantment.enabledLevelCount() == 0) {
                        problems.add(targetName + " — " + table.id + ": " + enchantment.enchantment_id
                                + " needs at least one level with a positive weight.");
                    }
                }
            }
        }
    }

    /** Runtime loot tables belong only to the active world. The global target is a reusable library. */
    public static List<LootTableDefinition> effectiveTables(ModConfig config, String worldId) {
        // Configurations returned by get() are normalized before publication. Do not
        // mutate that shared object here: loot tables may be built concurrently by
        // Minecraft's resource-reload workers.
        ModConfig normalized = config == null ? new ModConfig() : config;
        LootTargetConfig world = normalized.findWorldConfig(worldId);
        return world == null ? new ArrayList<>() : new ArrayList<>(world.loot_tables);
    }

    /**
     * Makes the client's reusable library available in a server editor draft.
     *
     * <p>This mirrors Custom Recipe's server-editor merge: server entries keep priority and only missing
     * templates are copied.  Automatic "All Worlds" state is deliberately removed because it belongs to
     * local single-player saves and must never spread a template across dedicated servers.</p>
     */
    public static int mergeGlobalLibraryTemplates(ModConfig destination, ModConfig localConfig) {
        if (destination == null || localConfig == null || localConfig.global_config == null) return 0;
        if (destination.global_config == null) destination.global_config = new LootTargetConfig();
        if (destination.global_config.loot_tables == null) destination.global_config.loot_tables = new ArrayList<>();

        Set<String> knownIds = new HashSet<>();
        for (LootTableDefinition existing : destination.global_config.loot_tables) {
            if (existing != null && existing.id != null) knownIds.add(existing.id);
        }

        int added = 0;
        for (LootTableDefinition source : localConfig.global_config.loot_tables) {
            if (source == null || source.id == null || source.id.isBlank() || !knownIds.add(source.id)) continue;
            LootTableDefinition copy = source.copy();
            copy.enabled = true;
            copy.global_auto_add = Boolean.FALSE;
            copy.global_library_source_id = null;
            destination.global_config.loot_tables.add(copy);
            added++;
        }
        return added;
    }

    /** Counts Global Library tables that can be copied without replacing a world table. */
    public static LibraryImportResult previewGlobalLibraryImport(ModConfig config,
                                                                  List<LootTableDefinition> targetTables) {
        if (config == null || config.global_config == null) return new LibraryImportResult(0, 0);
        return countMissingTables(config.global_config.loot_tables, targetTables);
    }

    /** Copies every missing Global Library table into one isolated world target. */
    public static LibraryImportResult importGlobalLibraryToWorld(ModConfig config, String worldId,
                                                                  String worldName) {
        if (config == null || config.global_config == null || worldId == null || worldId.isBlank()) {
            return new LibraryImportResult(0, 0);
        }
        return importMissingTables(config.global_config.loot_tables,
                config.getOrCreateWorldConfig(worldId, worldName));
    }

    /** Copies one library table as an independent world table. */
    public static boolean importGlobalTableToWorld(ModConfig config, String worldId, String worldName,
                                                    LootTableDefinition source) {
        if (config == null || source == null || worldId == null || worldId.isBlank()) return false;
        LootTargetConfig target = config.getOrCreateWorldConfig(worldId, worldName);
        if (target.loot_tables.stream().anyMatch(existing -> existing.id.equals(source.id))) return false;
        LootTableDefinition copy = source.copy();
        copy.enabled = true;
        copy.global_auto_add = null;
        copy.global_library_source_id = null;
        target.loot_tables.add(copy);
        return true;
    }

    /** Ensures a newly opened local world receives every library table marked All Worlds. */
    public static void ensureAutomaticLibraryTablesForWorld(String worldId, String worldName) {
        if (worldId == null || worldId.isBlank()) return;
        ModConfig config = get();
        boolean created = config.findWorldConfig(worldId) == null;
        LootTargetConfig world = config.getOrCreateWorldConfig(worldId, worldName);
        boolean changed = synchronizeAutomaticLibraryTables(config, world);
        if (created || changed) saveAndInvalidate(config);
    }

    /** Synchronizes All Worlds copies for every local world already known by the editor. */
    public static void synchronizeAutomaticLibraryTables(ModConfig config) {
        if (config == null || config.world_configs == null) return;
        for (LootTargetConfig world : config.world_configs.values()) {
            synchronizeAutomaticLibraryTables(config, world);
        }
    }

    private static boolean synchronizeAutomaticLibraryTables(ModConfig config, LootTargetConfig target) {
        if (config == null || config.global_config == null || target == null) return false;
        if (target.loot_tables == null) target.loot_tables = new ArrayList<>();

        Map<String, LootTableDefinition> automatic = new LinkedHashMap<>();
        for (LootTableDefinition table : config.global_config.loot_tables) {
            if (table != null && table.id != null && !table.id.isBlank()
                    && Boolean.TRUE.equals(table.global_auto_add)) automatic.put(table.id, table);
        }

        int previousSize = target.loot_tables.size();
        target.loot_tables.removeIf(table -> table != null
                && table.global_library_source_id != null
                && !table.global_library_source_id.isBlank()
                && !automatic.containsKey(table.global_library_source_id));
        boolean changed = previousSize != target.loot_tables.size();

        for (LootTableDefinition source : automatic.values()) {
            boolean present = target.loot_tables.stream().anyMatch(existing -> existing != null
                    && (source.id.equals(existing.global_library_source_id) || source.id.equals(existing.id)));
            if (present) continue;
            LootTableDefinition copy = source.copy();
            copy.enabled = true;
            copy.global_auto_add = null;
            copy.global_library_source_id = source.id;
            target.loot_tables.add(copy);
            changed = true;
        }
        return changed;
    }

    private static LibraryImportResult countMissingTables(List<LootTableDefinition> source,
                                                           List<LootTableDefinition> target) {
        if (source == null || source.isEmpty()) return new LibraryImportResult(0, 0);
        List<LootTableDefinition> known = target == null ? List.of() : target;
        int added = 0;
        int alreadyPresent = 0;
        for (LootTableDefinition table : source) {
            if (table == null) continue;
            if (known.stream().anyMatch(existing -> existing.id.equals(table.id))) alreadyPresent++;
            else added++;
        }
        return new LibraryImportResult(added, alreadyPresent);
    }

    private static LibraryImportResult importMissingTables(List<LootTableDefinition> source,
                                                            LootTargetConfig target) {
        if (source == null || source.isEmpty() || target == null) return new LibraryImportResult(0, 0);
        int added = 0;
        int alreadyPresent = 0;
        for (LootTableDefinition table : source) {
            if (table == null) continue;
            if (target.loot_tables.stream().anyMatch(existing -> existing.id.equals(table.id))) {
                alreadyPresent++;
                continue;
            }
            LootTableDefinition copy = table.copy();
            copy.enabled = true;
            copy.global_auto_add = null;
            copy.global_library_source_id = null;
            target.loot_tables.add(copy);
            added++;
        }
        return new LibraryImportResult(added, alreadyPresent);
    }

    public static LootTargetConfig target(ModConfig config, String worldId, String worldName) {
        ModConfig normalized = normalize(config);
        return worldId == null || worldId.isBlank()
                ? normalized.global_config : normalized.getOrCreateWorldConfig(worldId, worldName);
    }

    public static void exportTo(ModConfig config, Path path) throws IOException {
        Path destination = path.toString().toLowerCase().endsWith(".json")
                ? path : path.resolveSibling(path.getFileName() + ".json");
        ShareFile exported = new ShareFile();
        exported.saved_with_mod_version = installedVersion(CustomLootTablesMod.MOD_ID);
        exported.saved_with_minecraft_version = installedVersion("minecraft");
        exported.config = copy(config);
        Files.writeString(destination, GSON.toJson(exported), StandardCharsets.UTF_8);
    }

    public static ModConfig importFrom(Path path) throws IOException {
        if (Files.size(path) > MAX_CONFIG_BYTES) throw new IOException("The selected configuration is too large.");
        String json = Files.readString(path, StandardCharsets.UTF_8);
        if (json.length() > MAX_CONFIG_CHARS) throw new IOException("The selected configuration is too large.");
        ModConfig imported = null;
        try {
            JsonElement root = JsonParser.parseString(json);
            boolean looksLikeShareFile = root.isJsonObject()
                    && (root.getAsJsonObject().has("share_file_version")
                    || root.getAsJsonObject().has("format"));
            if (looksLikeShareFile) {
                JsonObject object = root.getAsJsonObject();
                JsonElement version = object.get("share_file_version");
                JsonElement embedded = object.get("config");
                if (version != null && version.isJsonPrimitive() && version.getAsJsonPrimitive().isNumber()
                        && version.getAsBigDecimal().compareTo(java.math.BigDecimal.ONE) == 0
                        && (!object.has("format") || "customloottables-share".equals(object.get("format").getAsString()))
                        && embedded != null && embedded.isJsonObject()) {
                    imported = parseConfiguration(embedded.getAsJsonObject());
                }
            } else if (root.isJsonObject()) imported = parseConfiguration(root.getAsJsonObject());
        } catch (RuntimeException ignored) { }
        if (imported == null) throw new IOException("The selected JSON is not a valid Custom Loot Tables configuration.");
        return imported;
    }

    private static String installedVersion(String modId) {
        try {
            if ("minecraft".equals(modId)) return FMLLoader.versionInfo().mcVersion();
            return ModList.get().getModContainerById(modId)
                    .map(container -> container.getModInfo().getVersion().toString())
                    .orElse("development");
        } catch (Throwable ignored) {
            return "development";
        }
    }

    private static void stampSaveMetadata(ModConfig config) {
        config.saved_with_mod_version = installedVersion(CustomLootTablesMod.MOD_ID);
        config.saved_with_minecraft_version = installedVersion("minecraft");
    }

    /** Lossless, self-describing exchange format. Legacy raw-config exports remain importable. */
    private static final class ShareFile {
        int share_file_version = 1;
        String format = "customloottables-share";
        String saved_with_mod_version = "development";
        String saved_with_minecraft_version = "unknown";
        ModConfig config = new ModConfig();
    }

    private static ModConfig load() {
        return loadFromPath(PATH, true);
    }

    /** Visible to regression tests so disk recovery is exercised without touching the real config. */
    static ModConfig loadFromPath(Path path) {
        return loadFromPath(path, false);
    }

    private static ModConfig loadFromPath(Path path, boolean createWhenMissing) {
        boolean primaryExists = Files.exists(path);
        ModConfig loaded = readConfig(path, true);
        if (loaded != null) {
            if (createWhenMissing) automaticSavesBlocked = false;
            return loaded;
        }

        if (primaryExists && isNewerConfigOnDisk(path)) {
            if (createWhenMissing) automaticSavesBlocked = true;
            CustomLootTablesMod.LOGGER.warn("Configuration {} was written in a newer format", path);
            return new ModConfig();
        }

        RecoveryCandidate recovery = richestValidRecovery(path);
        if (recovery != null) {
            Path candidate = recovery.path();
            ModConfig recovered = recovery.config();
            if (restoreRecoveredConfig(path, candidate, recovered)) {
                CustomLootTablesMod.LOGGER.warn("Recovered invalid configuration {} from {}", path, candidate);
            } else {
                CustomLootTablesMod.LOGGER.warn("Loaded recovery configuration {} in memory; {} could not be restored",
                        candidate, path);
            }
            if (createWhenMissing) automaticSavesBlocked = false;
            return recovered;
        }

        if (!primaryExists) {
            ModConfig created = new ModConfig();
            if (createWhenMissing) {
                automaticSavesBlocked = false;
                saveAndInvalidate(created);
            }
            return created;
        }
        try { preserveInvalidConfig(path); }
        catch (IOException error) {
            CustomLootTablesMod.LOGGER.error("Could not preserve unreadable configuration {}", path, error);
        }
        if (createWhenMissing) automaticSavesBlocked = true;
        CustomLootTablesMod.LOGGER.error(
                "Configuration {} is invalid and no valid backup was found. The original file was left untouched.",
                path);
        return new ModConfig();
    }

    /** Prefers the recovery file containing the most user data, then the newest one. */
    private static RecoveryCandidate richestValidRecovery(Path primary) {
        RecoveryCandidate best = null;
        for (Path candidate : recoveryCandidates(primary)) {
            ModConfig recovered = readConfig(candidate);
            if (recovered == null) continue;
            int tableCount = totalTableCount(recovered);
            int bulkCount = totalBulkStateCount(recovered);
            RecoveryCandidate inspected = new RecoveryCandidate(candidate, recovered, tableCount, bulkCount,
                    lastModified(candidate));
            int inspectedTotal = tableCount + bulkCount;
            int bestTotal = best == null ? -1 : best.missingTables() + best.missingBulkStates();
            if (best == null || inspectedTotal > bestTotal
                    || inspectedTotal == bestTotal && inspected.lastModified() > best.lastModified()) best = inspected;
        }
        return best;
    }

    private static int recoveryScore(ModConfig config) {
        return totalTableCount(config) + totalBulkStateCount(config);
    }

    private static int totalTableCount(ModConfig config) {
        int total = config.global_config.loot_tables.size();
        for (LootTargetConfig target : config.world_configs.values()) total += target.loot_tables.size();
        return total;
    }

    private static int totalBulkStateCount(ModConfig config) {
        int total = config.global_config.bulk_table_states.size();
        for (LootTargetConfig target : config.world_configs.values()) total += target.bulk_table_states.size();
        return total;
    }

    /** Finds missing definitions in the richest valid recovery file without changing the current draft. */
    public static RecoveryPreview previewRecovery(ModConfig current) {
        RecoveryCandidate candidate = bestRecoveryCandidate(PATH, normalize(current));
        return candidate == null ? new RecoveryPreview(0, 0, "")
                : new RecoveryPreview(candidate.missingTables(), candidate.missingBulkStates(),
                candidate.path().getFileName().toString());
    }

    /** Merges only missing definitions; newer definitions already in the current draft always win. */
    public static RecoveryResult recoverMissingFromBackup(ModConfig current) {
        ModConfig normalized = normalize(current);
        RecoveryCandidate candidate = bestRecoveryCandidate(PATH, normalized);
        if (candidate == null) return new RecoveryResult(0, 0, "");
        int[] added = mergeMissingConfig(normalized, candidate.config());
        return new RecoveryResult(added[0], added[1], candidate.path().getFileName().toString());
    }

    static RecoveryPreview previewRecovery(Path primary, ModConfig current) {
        RecoveryCandidate candidate = bestRecoveryCandidate(primary, normalize(current));
        return candidate == null ? new RecoveryPreview(0, 0, "")
                : new RecoveryPreview(candidate.missingTables(), candidate.missingBulkStates(),
                candidate.path().getFileName().toString());
    }

    static RecoveryResult recoverMissingFromBackup(Path primary, ModConfig current) {
        ModConfig normalized = normalize(current);
        RecoveryCandidate candidate = bestRecoveryCandidate(primary, normalized);
        if (candidate == null) return new RecoveryResult(0, 0, "");
        int[] added = mergeMissingConfig(normalized, candidate.config());
        return new RecoveryResult(added[0], added[1], candidate.path().getFileName().toString());
    }

    private static RecoveryCandidate bestRecoveryCandidate(Path primary, ModConfig current) {
        RecoveryCandidate best = null;
        for (Path path : recoveryCandidates(primary)) {
            ModConfig candidate = readConfig(path);
            if (candidate == null) continue;
            int missingTables = countMissingConfigTables(current, candidate);
            int missingBulkStates = countMissingBulkStates(current, candidate);
            if (missingTables == 0 && missingBulkStates == 0) continue;
            RecoveryCandidate inspected = new RecoveryCandidate(path, candidate, missingTables,
                    missingBulkStates, lastModified(path));
            int inspectedTotal = inspected.missingTables() + inspected.missingBulkStates();
            int bestTotal = best == null ? -1 : best.missingTables() + best.missingBulkStates();
            if (best == null || inspectedTotal > bestTotal
                    || inspectedTotal == bestTotal && inspected.lastModified() > best.lastModified()) best = inspected;
        }
        return best;
    }

    private static int countMissingConfigTables(ModConfig current, ModConfig candidate) {
        int missing = countMissingTargetTables(current.global_config, candidate.global_config);
        for (Map.Entry<String, LootTargetConfig> entry : candidate.world_configs.entrySet()) {
            missing += countMissingTargetTables(current.world_configs.get(entry.getKey()), entry.getValue());
        }
        return missing;
    }

    private static int countMissingTargetTables(LootTargetConfig current, LootTargetConfig candidate) {
        if (candidate == null) return 0;
        Set<String> known = new HashSet<>();
        if (current != null) current.loot_tables.stream().map(table -> table.id).forEach(known::add);
        int missing = 0;
        for (LootTableDefinition table : candidate.loot_tables) {
            if (table != null && table.id != null && !table.id.isBlank() && known.add(table.id)) missing++;
        }
        return missing;
    }

    private static int countMissingBulkStates(ModConfig current, ModConfig candidate) {
        int missing = countMissingTargetBulkStates(current.global_config, candidate.global_config);
        for (Map.Entry<String, LootTargetConfig> entry : candidate.world_configs.entrySet()) {
            missing += countMissingTargetBulkStates(current.world_configs.get(entry.getKey()), entry.getValue());
        }
        return missing;
    }

    private static int countMissingTargetBulkStates(LootTargetConfig current, LootTargetConfig candidate) {
        if (candidate == null) return 0;
        Set<String> known = new HashSet<>();
        if (current != null) {
            current.bulk_table_states.stream().map(state -> state.table_id).forEach(known::add);
            current.loot_tables.stream().map(table -> table.id).forEach(known::add);
        }
        int missing = 0;
        for (BulkLootTableState state : candidate.bulk_table_states) {
            if (state != null && state.table_id != null && !state.table_id.isBlank()
                    && known.add(state.table_id)) missing++;
        }
        return missing;
    }

    private static int[] mergeMissingConfig(ModConfig current, ModConfig candidate) {
        int[] added = {0, 0};
        mergeMissingTarget(current.global_config, candidate.global_config, added);
        for (Map.Entry<String, LootTargetConfig> entry : candidate.world_configs.entrySet()) {
            String worldId = entry.getKey();
            LootTargetConfig backup = entry.getValue();
            LootTargetConfig target = current.findWorldConfig(worldId);
            if (countMissingTargetTables(target, backup) == 0 && countMissingTargetBulkStates(target, backup) == 0) {
                continue;
            }
            if (target == null) {
                target = current.getOrCreateWorldConfig(worldId, candidate.world_names.getOrDefault(worldId, worldId));
            }
            mergeMissingTarget(target, backup, added);
        }
        return added;
    }

    private static void mergeMissingTarget(LootTargetConfig current, LootTargetConfig candidate, int[] added) {
        if (current == null || candidate == null) return;
        Set<String> tableIds = new HashSet<>();
        current.loot_tables.stream().map(table -> table.id).forEach(tableIds::add);
        Set<String> bulkIds = new HashSet<>(tableIds);
        current.bulk_table_states.stream().map(state -> state.table_id).forEach(bulkIds::add);
        for (LootTableDefinition table : candidate.loot_tables) {
            if (table != null && table.id != null && !table.id.isBlank() && tableIds.add(table.id)) {
                current.loot_tables.add(table.copy());
                added[0]++;
            }
        }
        for (BulkLootTableState state : candidate.bulk_table_states) {
            if (state != null && state.table_id != null && !state.table_id.isBlank()
                    && bulkIds.add(state.table_id)) {
                current.bulk_table_states.add(state.copy());
                added[1]++;
            }
        }
    }

    private static List<Path> recoveryCandidates(Path primary) {
        LinkedHashSet<Path> candidates = new LinkedHashSet<>();
        Path parent = primary.getParent();
        if (parent != null && Files.isDirectory(parent)) {
            String prefix = primary.getFileName() + ".";
            try (var siblings = Files.list(parent)) {
                siblings.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().startsWith(prefix))
                        .sorted(Comparator.comparingLong(ConfigLoader::lastModified).reversed())
                        .forEach(candidates::add);
            } catch (IOException error) {
                CustomLootTablesMod.LOGGER.error("Could not inspect recovery files next to {}", primary, error);
            }
        }
        Path backupDirectory = backupDirectory(primary);
        if (Files.isDirectory(backupDirectory)) {
            try (var backups = Files.list(backupDirectory)) {
                backups.filter(ConfigLoader::isHistoricalBackup)
                        .sorted(Comparator.comparingLong(ConfigLoader::lastModified).reversed())
                        .forEach(candidates::add);
            } catch (IOException error) {
                CustomLootTablesMod.LOGGER.error("Could not inspect configuration backups in {}",
                        backupDirectory, error);
            }
        }
        return List.copyOf(candidates);
    }

    private static ModConfig readConfig(Path path) {
        return readConfig(path, false);
    }

    private static ModConfig readConfig(Path path, boolean preserveLegacy) {
        try {
            if (!Files.isRegularFile(path) || Files.size(path) > MAX_CONFIG_BYTES) return null;
            String json = Files.readString(path, StandardCharsets.UTF_8);
            if (preserveLegacy && needsLegacyBackup(json)) backupLegacyConfig(path, json);
            return fromJson(json);
        } catch (IOException error) {
            CustomLootTablesMod.LOGGER.error("Could not read {}", path, error);
            return null;
        }
    }

    private static boolean needsLegacyBackup(String json) {
        try {
            com.google.gson.JsonElement root = com.google.gson.JsonParser.parseString(json);
            if (!root.isJsonObject()) return false;
            com.google.gson.JsonObject object = root.getAsJsonObject();
            int configVersion = object.has("config_version") ? object.get("config_version").getAsInt() : 1;
            int targetVersion = object.has("loot_target_version")
                    ? object.get("loot_target_version").getAsInt() : 0;
            return configVersion < CURRENT_CONFIG_VERSION || targetVersion < CURRENT_LOOT_TARGET_VERSION;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static boolean isNewerConfigOnDisk(Path path) {
        try {
            if (!Files.isRegularFile(path) || Files.size(path) > MAX_CONFIG_BYTES) return false;
            JsonElement root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            return root.isJsonObject() && isNewerConfiguration(root.getAsJsonObject());
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }

    /** Keeps the exact pre-migration file once, matching Custom Recipe's legacy safety copy. */
    private static void backupLegacyConfig(Path primary, String json) {
        Path backup = primary.resolveSibling(primary.getFileName() + ".legacy-backup");
        if (Files.exists(backup)) return;
        try {
            writeDurably(backup, json);
            CustomLootTablesMod.LOGGER.info("Backed up legacy configuration to {}", backup);
        } catch (IOException error) {
            CustomLootTablesMod.LOGGER.warn("Could not back up legacy configuration {}", primary, error);
        }
    }

    /** Preserves an unreadable active file even when no usable recovery candidate exists. */
    private static void preserveInvalidConfig(Path primary) throws IOException {
        if (!Files.isRegularFile(primary)) return;
        String name = primary.getFileName() + ".invalid-" + Instant.now().toEpochMilli();
        Path invalid = primary.resolveSibling(name);
        for (int suffix = 2; Files.exists(invalid); suffix++) {
            invalid = primary.resolveSibling(name + "-" + suffix);
        }
        Files.copy(primary, invalid);
        CustomLootTablesMod.LOGGER.warn("Preserved unreadable configuration as {}", invalid);
    }

    private static boolean restoreRecoveredConfig(Path destination, Path source, ModConfig recovered) {
        Path temporary = destination.resolveSibling(destination.getFileName() + ".recovery.tmp");
        try {
            Files.createDirectories(destination.getParent());
            preserveInvalidConfig(destination);
            String recoveredJson = GSON.toJson(recovered);
            writeDurably(temporary, recoveredJson);
            if (readConfig(temporary) == null) throw new IOException("Recovered configuration failed validation.");
            moveReplacing(temporary, destination);
            updateLastKnownGood(destination, recoveredJson, recovered);
            return true;
        } catch (IOException error) {
            CustomLootTablesMod.LOGGER.error("Could not restore {} from {}", destination, source, error);
            try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            return false;
        }
    }

    private static void createHistoricalBackup(Path source) throws IOException {
        Path directory = backupDirectory(source);
        Files.createDirectories(directory);
        long timestamp = Instant.now().toEpochMilli();
        Path destination = directory.resolve("customloottables-" + timestamp + ".json");
        int suffix = 2;
        while (Files.exists(destination)) {
            destination = directory.resolve("customloottables-" + timestamp + "-" + suffix++ + ".json");
        }
        Files.copy(source, destination);
        try (var backups = Files.list(directory)) {
            List<Path> obsolete = backups.filter(ConfigLoader::isHistoricalBackup)
                    .sorted(Comparator.comparingLong(ConfigLoader::lastModified).reversed())
                    .skip(BACKUP_RETENTION)
                    .toList();
            for (Path backup : obsolete) Files.deleteIfExists(backup);
        }
    }

    private static Path backupDirectory(Path configPath) {
        return configPath.getParent().resolve("customloottables-backups");
    }

    private static boolean isHistoricalBackup(Path path) {
        return Files.isRegularFile(path)
                && path.getFileName().toString().matches("customloottables-[0-9]+(?:-[0-9]+)?\\.json");
    }

    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException ignored) {
            return Long.MIN_VALUE;
        }
    }

    private static ModConfig normalize(ModConfig config) {
        if (config == null) config = new ModConfig();
        int previousVersion = config.config_version;
        config.config_version = CURRENT_CONFIG_VERSION;
        if (config.saved_with_mod_version == null) config.saved_with_mod_version = "";
        if (config.saved_with_minecraft_version == null) config.saved_with_minecraft_version = "";
        if (config.loot_tables == null) config.loot_tables = new ArrayList<>();
        if (config.global_config == null) config.global_config = new LootTargetConfig();
        if (config.global_config.loot_tables == null) config.global_config.loot_tables = new ArrayList<>();
        if (config.world_configs == null) config.world_configs = new LinkedHashMap<>();
        if (config.world_names == null) config.world_names = new LinkedHashMap<>();
        if (config.loot_target_version < 2 || (!config.loot_tables.isEmpty()
                && config.global_config.loot_tables.isEmpty())) {
            config.global_config.loot_tables.addAll(config.loot_tables);
            config.loot_tables = new ArrayList<>();
            config.loot_target_version = 2;
        }
        // Version 2 treated global entries as live definitions in every world.
        // Preserve that behaviour during migration by marking them All Worlds;
        // users can later turn individual entries back into library-only templates.
        if (config.loot_target_version < 3) {
            for (LootTableDefinition table : config.global_config.loot_tables) {
                if (table != null && table.global_auto_add == null) {
                    table.global_auto_add = table.enabled ? Boolean.TRUE : Boolean.FALSE;
                }
            }
            config.loot_target_version = CURRENT_LOOT_TARGET_VERSION;
        }
        if (config.default_editor_target_id == null || config.default_editor_target_id.isBlank()) {
            config.default_editor_target_id = "global";
        }
        if (config.default_editor_target_name == null || config.default_editor_target_name.isBlank()) {
            config.default_editor_target_name = "Global Library";
        }
        if (previousVersion < 3 && "current".equals(config.default_editor_target_id)) {
            config.default_editor_target_id = "global";
            config.default_editor_target_name = "Global Library";
        }
        normalizeTarget(config.global_config);
        normalizeLibraryTables(config.global_config);
        config.world_configs.entrySet().removeIf(entry -> entry.getKey() == null || entry.getKey().isBlank()
                || entry.getValue() == null);
        config.world_configs.values().forEach(ConfigLoader::normalizeTarget);
        config.world_names.keySet().retainAll(new LinkedHashSet<>(config.world_configs.keySet()));
        return config;
    }

    /** Global Library entries are templates, not directly enabled/disabled runtime entries. */
    private static void normalizeLibraryTables(LootTargetConfig library) {
        if (library == null || library.loot_tables == null) return;
        for (LootTableDefinition table : library.loot_tables) {
            if (table == null) continue;
            table.enabled = true;
            table.global_library_source_id = null;
        }
    }

    private static void normalizeTarget(LootTargetConfig target) {
        if (target.editor_tip_world_instance == null) target.editor_tip_world_instance = "";
        if (target.loot_tables == null) target.loot_tables = new ArrayList<>();
        if (target.bulk_table_states == null) target.bulk_table_states = new ArrayList<>();
        target.bulk_table_states.removeIf(state -> state == null || state.table_id == null
                || state.table_id.isBlank() || state.effective_base == null);
        for (BulkLootTableState state : target.bulk_table_states) {
            state.table_id = state.table_id.strip();
            if (state.excluded_items == null) state.excluded_items = new ArrayList<>();
            if (state.excluded_enchantments == null) state.excluded_enchantments = new ArrayList<>();
            state.excluded_items.removeIf(id -> id == null || id.isBlank());
            state.excluded_enchantments.removeIf(id -> id == null || id.isBlank());
            normalizeStandaloneTable(state.effective_base);
            if (state.original_table != null) normalizeStandaloneTable(state.original_table);
        }
        target.bulk_table_states.removeIf(BulkLootTableState::empty);
        target.loot_tables.removeIf(table -> table == null);
        for (LootTableDefinition table : target.loot_tables) {
            normalizeStandaloneTable(table);
        }
    }

    private static void normalizeStandaloneTable(LootTableDefinition table) {
            if (table == null) return;
            table.id = table.id == null ? "" : table.id.strip();
            table.mode = switch (table.mode == null ? "append" : table.mode.toLowerCase()) {
                case "replace" -> "replace";
                case "empty" -> "empty";
                default -> "append";
            };
            table.type = switch (table.type == null ? "generic" : table.type.toLowerCase()) {
                case "chest", "block", "entity", "fishing", "gift" -> table.type.toLowerCase();
                default -> "generic";
            };
            table.rolls = Math.max(1, Math.min(64, table.rolls));
            if (table.entries == null) table.entries = new ArrayList<>();
            table.entries.removeIf(entry -> entry == null);
            for (LootEntryDefinition entry : table.entries) normalizeEntry(entry);
            if (table.pools == null) table.pools = new ArrayList<>();
            table.pools.removeIf(pool -> pool == null);
            for (int poolIndex = 0; poolIndex < table.pools.size(); poolIndex++) {
                LootPoolDefinition pool = table.pools.get(poolIndex);
                pool.name = pool.name == null || pool.name.isBlank() ? "Pool " + (poolIndex + 1) : pool.name.strip();
                pool.rolls = Math.max(0, Math.min(64, pool.rolls));
                pool.bonus_rolls = Math.max(0.0D, Math.min(64.0D, pool.bonus_rolls));
                pool.rolls_json = pool.rolls_json == null || pool.rolls_json.isBlank()
                        ? Integer.toString(pool.rolls) : pool.rolls_json.strip();
                pool.bonus_rolls_json = pool.bonus_rolls_json == null || pool.bonus_rolls_json.isBlank()
                        ? Double.toString(pool.bonus_rolls) : pool.bonus_rolls_json.strip();
                pool.raw_json = pool.raw_json == null ? "" : pool.raw_json.strip();
                pool.conditions_json = pool.conditions_json == null ? "[]" : pool.conditions_json.strip();
                pool.functions_json = pool.functions_json == null ? "[]" : pool.functions_json.strip();
                if (pool.entries == null) pool.entries = new ArrayList<>();
                pool.entries.removeIf(entry -> entry == null);
                pool.entries.forEach(ConfigLoader::normalizeEntry);
            }
        }

    private static void normalizeEntry(LootEntryDefinition entry) {
        entry.item_id = entry.item_id == null ? "" : entry.item_id.strip();
        entry.stack_data = entry.stack_data == null ? "" : entry.stack_data.strip();
        entry.custom_item_name = entry.custom_item_name == null ? "" : entry.custom_item_name.strip();
        entry.source_reference = entry.source_reference == null ? "" : entry.source_reference.strip();
        entry.raw_json = entry.raw_json == null ? "" : entry.raw_json.strip();
        entry.entry_type = entry.entry_type == null || entry.entry_type.isBlank() ? "item" : entry.entry_type.strip();
        entry.conditions_json = entry.conditions_json == null ? "[]" : entry.conditions_json.strip();
        entry.functions_json = entry.functions_json == null ? "[]" : entry.functions_json.strip();
        entry.origin = entry.origin == null || entry.origin.isBlank() ? "customloottables" : entry.origin.strip();
        MapGenerationDefinition detectedMap = MapGenerationDefinition.fromFunctions(entry.functions_json);
        if (detectedMap.enabled && (entry.map_generation == null
                || !entry.map_generation.modified && !entry.map_generation.enabled)) {
            entry.map_generation = detectedMap;
        }
        if (entry.map_generation != null) {
            entry.map_generation.destination = entry.map_generation.destination == null
                    ? "minecraft:on_treasure_maps" : entry.map_generation.destination.strip();
            entry.map_generation.decoration = entry.map_generation.decoration == null
                    ? "minecraft:mansion" : entry.map_generation.decoration.strip();
            entry.map_generation.zoom = Math.max(0, Math.min(4, entry.map_generation.zoom));
            entry.map_generation.search_radius = Math.max(1, Math.min(256, entry.map_generation.search_radius));
            entry.map_generation.raw_json = entry.map_generation.raw_json == null
                    ? "" : entry.map_generation.raw_json.strip();
        }
        entry.weight = Math.max(1, Math.min(10_000, entry.weight));
        if ("empty".equals(entry.entry_type)) {
            entry.min_count = 0;
            entry.max_count = 0;
        } else {
            entry.min_count = Math.max(1, Math.min(99, entry.min_count));
            entry.max_count = Math.max(entry.min_count, Math.min(99, entry.max_count));
        }
        if (entry.enchantments == null) entry.enchantments = new ArrayList<>();
        if (entry.detected_enchantment_functions == null) {
            entry.detected_enchantment_functions = new ArrayList<>();
        }
        entry.enchantments.removeIf(enchantment -> enchantment == null);
        for (EnchantmentDefinition enchantment : entry.enchantments) {
            enchantment.enchantment_id = enchantment.enchantment_id == null
                    ? "" : enchantment.enchantment_id.strip();
            enchantment.chance = Math.max(0.0D, Math.min(100.0D, enchantment.chance));
            if (enchantment.level_weights == null) enchantment.level_weights = new ArrayList<>();
            for (int index = 0; index < enchantment.level_weights.size(); index++) {
                Integer weight = enchantment.level_weights.get(index);
                enchantment.level_weights.set(index, Math.max(0, Math.min(10_000, weight == null ? 0 : weight)));
            }
        }
    }

    private ConfigLoader() {}

    public record LibraryImportResult(int added, int alreadyPresent) {}
    public record RecoveryPreview(int missingTables, int missingBulkStates, String sourceFile) {
        public boolean available() { return missingTables > 0 || missingBulkStates > 0; }
    }
    public record RecoveryResult(int addedTables, int addedBulkStates, String sourceFile) {
        public boolean recovered() { return addedTables > 0 || addedBulkStates > 0; }
    }
    private record RecoveryCandidate(Path path, ModConfig config, int missingTables,
                                     int missingBulkStates, long lastModified) {}
}

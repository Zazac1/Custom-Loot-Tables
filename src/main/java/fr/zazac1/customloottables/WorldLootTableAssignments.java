package fr.zazac1.customloottables;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;

/** Tracks the running save so runtime loot tables stay scoped to one isolated world profile. */
public final class WorldLootTableAssignments {
    private static volatile String activeWorldId = "";
    private static volatile String activeWorldName = "";
    private static volatile HolderLookup.Provider activeRegistries;

    public static void initialize() {
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent event) -> {
            var server = event.getServer();
            activeWorldId = worldId(server.getWorldPath(LevelResource.ROOT));
            activeRegistries = server.registryAccess();
            activeWorldName = server.getWorldData().getLevelName();
            if (activeWorldName == null || activeWorldName.isBlank()) activeWorldName = "Current world";
            // "All Worlds" belongs to the local single-player library. A dedicated
            // server keeps its own authoritative world configuration and must never
            // import templates from the machine that happens to host it.
            if (!server.isDedicatedServer()) {
                ConfigLoader.ensureAutomaticLibraryTablesForWorld(activeWorldId, activeWorldName);
            }
        });
        // The first loot reload happens before SERVER_STARTING. Reload once the
        // save identity is available so the per-world layer becomes authoritative.
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> event.getServer().execute(() -> {
            var server = event.getServer();
            ConfigLoader.invalidate();
            if (!requiresStartupReload(ConfigLoader.get(), activeWorldId)) return;
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "reload");
        }));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            activeWorldId = "";
            activeWorldName = "";
            activeRegistries = null;
        });
    }

    public static String activeWorldId() { return activeWorldId; }
    public static String activeWorldName() { return activeWorldName; }
    public static HolderLookup.Provider activeRegistries() { return activeRegistries; }

    static boolean requiresStartupReload(ModConfig config, String worldId) {
        return ConfigLoader.effectiveTables(config, worldId).stream().anyMatch(table -> table.enabled);
    }

    /** Persists the one-time local-world editor hint in the owning world profile. */
    public static boolean markEditorTipShown(String worldId, String worldName, String worldInstanceId) {
        if (worldId == null || worldId.isBlank()) return false;
        ModConfig config = ConfigLoader.get();
        LootTargetConfig worldConfig = config.getOrCreateWorldConfig(worldId, worldName);
        String instance = worldInstanceId == null ? "" : worldInstanceId;
        if (worldConfig.shown_editor_tip && instance.equals(worldConfig.editor_tip_world_instance)) return false;
        worldConfig.shown_editor_tip = true;
        worldConfig.editor_tip_world_instance = instance;
        return ConfigLoader.saveAndInvalidate(config);
    }

    public static String worldId(Path worldPath) {
        String normalized = worldPath.toAbsolutePath().normalize().toString();
        return "world-" + UUID.nameUUIDFromBytes(normalized.getBytes(StandardCharsets.UTF_8));
    }

    private WorldLootTableAssignments() {}
}




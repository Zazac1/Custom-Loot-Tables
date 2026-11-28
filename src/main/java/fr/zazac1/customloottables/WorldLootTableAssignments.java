package fr.zazac1.customloottables;

import net.minecraft.world.storage.FolderName;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.event.server.FMLServerStartedEvent;
import net.minecraftforge.fml.event.server.FMLServerStartingEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppedEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;

/** Tracks the running save so runtime loot tables stay scoped to one isolated world profile. */
public final class WorldLootTableAssignments {
    private static volatile String activeWorldId = "";
    private static volatile String activeWorldName = "";

    public static void initialize() {
        MinecraftForge.EVENT_BUS.addListener((FMLServerStartingEvent event) -> {
            var server = event.getServer();
            activeWorldId = worldId(server.getWorldPath(FolderName.ROOT));
            activeWorldName = server.getWorldData().getLevelName();
            if (activeWorldName == null || activeWorldName.trim().isEmpty()) activeWorldName = "Current world";
            // "All Worlds" belongs to the local single-player library. A dedicated
            // server keeps its own authoritative world configuration and must never
            // import templates from the machine that happens to host it.
            if (!server.isDedicatedServer()) {
                ConfigLoader.ensureAutomaticLibraryTablesForWorld(activeWorldId, activeWorldName);
            }
        });
        // The first loot reload happens before SERVER_STARTING. Reload once the
        // save identity is available so the per-world layer becomes authoritative.
        MinecraftForge.EVENT_BUS.addListener((FMLServerStartedEvent event) -> event.getServer().execute(() -> {
            ConfigLoader.invalidate();
            var server = event.getServer();
            server.getCommands().performCommand(server.createCommandSourceStack().withSuppressedOutput(), "reload");
        }));
        MinecraftForge.EVENT_BUS.addListener((FMLServerStoppedEvent event) -> {
            activeWorldId = "";
            activeWorldName = "";
        });
    }

    public static String activeWorldId() { return activeWorldId; }
    public static String activeWorldName() { return activeWorldName; }

    /** Persists the one-time local-world editor hint in the owning world profile. */
    public static boolean markEditorTipShown(String worldId, String worldName, String worldInstanceId) {
        if (worldId == null || worldId.trim().isEmpty()) return false;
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

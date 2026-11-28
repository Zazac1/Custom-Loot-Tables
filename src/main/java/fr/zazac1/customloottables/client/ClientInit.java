package fr.zazac1.customloottables.client;

import com.google.gson.Gson;
import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.CustomLootTablesMod;
import fr.zazac1.customloottables.EditorData;
import fr.zazac1.customloottables.LootTargetConfig;
import fr.zazac1.customloottables.OpenEditorPayload;
import fr.zazac1.customloottables.SaveResultPayload;
import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewPayload;
import fr.zazac1.customloottables.LootTablePreviewService;
import fr.zazac1.customloottables.WorldLootTableAssignments;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import fr.zazac1.customloottables.DefaultLootTableCatalog;

import static net.minecraft.commands.Commands.literal;

public final class ClientInit {
    private static final Gson GSON = new Gson();
    private static Integer previousGuiScale;
    private static Boolean editorAutomaticGuiScale;
    private static final PreloadedLootCatalog PRELOADED_CATALOG = new PreloadedLootCatalog();
    private static final java.util.concurrent.Executor PRELOAD_EXECUTOR = java.util.concurrent.Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "customloottables-resource-discovery"); thread.setDaemon(true); return thread;
    });
    private static boolean startupPreloadInitialized;
    private static String activeClientWorldId = "";
    /** Opening must wait until the chat screen has completed its command-close cycle. */
    private static boolean pendingSoloEditorOpen;
    /** Server commands use the same one-tick delay as Custom Recipes. */
    private static Runnable deferredEditorOpen;
    private static int deferredEditorOpenTicks;

    public static void initialize(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (IConfigScreenFactory) (mod, parent) -> ConfigScreen.fromModMenu(parent));
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) -> event.getDispatcher().register(
                literal("customloottables_solo")
                        .requires(source -> Minecraft.getInstance().getSingleplayerServer() != null)
                        .executes(context -> queueSoloEditor())
        ));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft client = Minecraft.getInstance();
            if (!startupPreloadInitialized) {
                startupPreloadInitialized = true;
                ClientLootStacks.preloadAtStartup(client);
                refreshPreloadedCatalog(ConfigLoader.get().preload_loot_tables_on_startup);
            }
            openDeferredEditorIfReady();
            if (pendingSoloEditorOpen) {
                pendingSoloEditorOpen = false;
                if (client.getSingleplayerServer() != null) {
                    client.setScreen(ConfigScreen.fromPauseMenu(new PauseScreen(true)));
                }
            }
            updateGuiScale(client);
            showLocalWorldEditorHint(client);
        });
    }

    public static void receiveOpenEditor(OpenEditorPayload payload) {
            if (!ClientNetworking.canManageServer()) return;
            EditorData data;
            try {
                data = GSON.fromJson(payload.json(), EditorData.class);
            } catch (RuntimeException error) {
                return;
            }
            if (data == null || data.config() == null) return;
            var serverDraft = ConfigLoader.copy(data.config());
            ConfigLoader.mergeGlobalLibraryTemplates(serverDraft, ConfigLoader.get());
            deferEditorOpen(() -> {
                Minecraft client = Minecraft.getInstance();
                Screen parent = client.screen;
                client.setScreen(new ConfigScreen(parent, serverDraft, data.loadedTableIds(), true,
                        data.activeWorldId(), data.activeWorldName()));
            });
    }

    public static void receiveSaveResult(SaveResultPayload payload) {
            if (ClientNetworking.canManageServer()) ClientNetworking.completeSave(payload.result());
    }

    public static void receivePreview(LootTablePreviewPayload payload) {
            if (!ClientNetworking.canManageServer()) return;
            LootTablePreview preview = LootTablePreviewService.fromJson(payload.json());
            if (preview != null && ClientNetworking.completePreview(preview)) return;
            if (preview != null && Minecraft.getInstance().screen instanceof LoadedLootTablesScreen screen) {
                screen.applyPreview(preview);
            }
    }

    private static int queueSoloEditor() {
        pendingSoloEditorOpen = true;
        return 1;
    }

    private static void deferEditorOpen(Runnable open) {
        deferredEditorOpen = open;
        deferredEditorOpenTicks = 1;
    }

    private static void openDeferredEditorIfReady() {
        if (deferredEditorOpen == null) return;
        if (deferredEditorOpenTicks > 0) {
            deferredEditorOpenTicks--;
            return;
        }
        Runnable open = deferredEditorOpen;
        deferredEditorOpen = null;
        open.run();
    }

    private static void showLocalWorldEditorHint(Minecraft client) {
        if (client.getSingleplayerServer() == null) {
            activeClientWorldId = "";
            return;
        }
        if (client.player == null) return;

        String worldId = currentLocalWorldId(client);
        if (worldId.equals(activeClientWorldId)) return;
        activeClientWorldId = worldId;

        String levelName = client.getSingleplayerServer().getWorldData().getLevelName();
        long day = client.getSingleplayerServer().overworld().getDayTime() / 24_000L;
        String worldInstanceId = currentLocalWorldInstanceId(client);
        LootTargetConfig savedWorldConfig = ConfigLoader.get().findWorldConfig(worldId);
        boolean alreadyShown = savedWorldConfig != null && savedWorldConfig.shown_editor_tip
                && worldInstanceId.equals(savedWorldConfig.editor_tip_world_instance);
        CustomLootTablesMod.LOGGER.info(
                "[Custom Loot Tables] Editor hint check: world='{}', id='{}', instance='{}', day={}, alreadyShown={}",
                levelName, worldId, worldInstanceId, day, alreadyShown);

        if (day != 0L) return;
        if (!WorldLootTableAssignments.markEditorTipShown(worldId, levelName, worldInstanceId)) return;

        Component editorLink = Component.translatable("customloottables.chat.world_tip.link")
                .setStyle(Style.EMPTY.withColor(ChatFormatting.AQUA).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/customloottables_solo"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("customloottables.chat.world_tip.hover"))));
        client.player.displayClientMessage(Component.translatable("customloottables.chat.world_tip", editorLink), false);
    }

    private static String currentLocalWorldId(Minecraft client) {
        return WorldLootTableAssignments.worldId(currentLocalWorldDirectory(client));
    }

    private static String currentLocalWorldInstanceId(Minecraft client) {
        Path worldDirectory = currentLocalWorldDirectory(client);
        try {
            long created = Files.readAttributes(worldDirectory, BasicFileAttributes.class)
                    .creationTime().toMillis();
            return "created-" + created;
        } catch (Exception ignored) {
            return "seed-" + client.getSingleplayerServer().overworld().getSeed();
        }
    }

    private static Path currentLocalWorldDirectory(Minecraft client) {
        String levelName = client.getSingleplayerServer().getWorldData().getLevelName();
        if (levelName != null && !levelName.isBlank()) {
            Path saves = client.getLevelSource().getBaseDir();
            Path worldDirectory = saves.resolve(levelName);
            if (Files.isDirectory(worldDirectory)) return worldDirectory;
        }
        return client.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
    }

    private static void updateGuiScale(Minecraft client) {
        Screen screen = client.screen;
        boolean customScreen = screen != null
                && screen.getClass().getPackageName().startsWith("fr.zazac1.customloottables.client");
        boolean automaticScale = editorAutomaticGuiScale != null
                ? editorAutomaticGuiScale : ConfigLoader.get().automatic_gui_scale;
        if (customScreen && automaticScale) {
            if (previousGuiScale == null) previousGuiScale = client.options.guiScale().get();
            // Custom Recipes deliberately uses one stable editor scale.  Keeping the
            // same value here avoids the editor becoming tiny in a restored window
            // and also prevents a resize from changing every panel's proportions.
            int targetScale = 3;
            if (client.options.guiScale().get() != targetScale) {
                client.options.guiScale().set(targetScale);
                client.resizeDisplay();
            }
        } else if (previousGuiScale != null) {
            int restore = previousGuiScale;
            previousGuiScale = null;
            if (client.options.guiScale().get() != restore) {
                client.options.guiScale().set(restore);
                client.resizeDisplay();
            }
            if (!customScreen) editorAutomaticGuiScale = null;
        }
    }

    static void setEditorAutomaticGuiScale(boolean enabled) {
        editorAutomaticGuiScale = enabled;
    }

    static List<String> catalog(Collection<String> loadedIds, boolean preloadEnabled) {
        ArrayList<String> merged = new ArrayList<>(DefaultLootTableCatalog.collect(loadedIds));
        if (preloadEnabled) merged.addAll(PRELOADED_CATALOG.snapshot().tableIds());
        return merged.stream().distinct().sorted().toList();
    }

    static long catalogRevision() { return PRELOADED_CATALOG.snapshot().revision(); }

    static void refreshPreloadedCatalog(boolean enabled) {
        if (!enabled) {
            PRELOADED_CATALOG.cancel();
            BulkLootPreviewIndex.cancel();
            return;
        }
        Minecraft client = Minecraft.getInstance();
        PRELOADED_CATALOG.refresh(DefaultLootTableCatalog.collect(List.of()),
                ClientLootTablePreviewLoader::discoverLootTableIds, PRELOAD_EXECUTOR, client::execute,
                catalog -> BulkLootPreviewIndex.prepare(client, catalog, "startup", false),
                error -> CustomLootTablesMod.LOGGER.warn("Could not preload mod loot resources", error));
    }
}

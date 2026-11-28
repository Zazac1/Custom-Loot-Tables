package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.google.gson.Gson;
import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.CustomLootTablesMod;
import fr.zazac1.customloottables.EditorData;
import fr.zazac1.customloottables.LootTargetConfig;
import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewService;
import fr.zazac1.customloottables.WorldLootTableAssignments;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.IngameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraft.util.text.Style;
import net.minecraft.world.storage.FolderName;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import java.util.List;
import fr.zazac1.customloottables.DefaultLootTableCatalog;

public final class ClientInit {
    private static final Gson GSON = new Gson();
    private static Integer previousGuiScale;
    private static Boolean editorAutomaticGuiScale;
    private static List<String> preloadedCatalog = fr.zazac1.customloottables.Java8.list();
    private static boolean startupPreloadInitialized;
    private static int preloadGeneration;
    private static String activeClientWorldId = "";
    /** Opening must wait until the chat screen has completed its command-close cycle. */
    private static boolean pendingSoloEditorOpen;
    /** Server commands use the same one-tick delay as Custom Recipes. */
    private static Runnable deferredEditorOpen;
    private static int deferredEditorOpenTicks;

    public static void initialize() {
        MinecraftForge.EVENT_BUS.addListener(ClientInit::registerClientCommands);
        MinecraftForge.EVENT_BUS.addListener(ClientInit::onClientTick);

    }

    private static void registerClientCommands(ClientChatEvent event) {
        if ("/customloottables_solo".equals(event.getMessage())
                && Minecraft.getInstance().getSingleplayerServer() != null) {
            event.setCanceled(true);
            queueSoloEditor();
        }
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft client = Minecraft.getInstance();
            if (!startupPreloadInitialized) {
                startupPreloadInitialized = true;
                ClientLootStacks.preloadAtStartup(client);
                if (ConfigLoader.get().preload_loot_tables_on_startup) refreshPreloadedCatalogAsync(client);
            }
            openDeferredEditorIfReady();
            if (pendingSoloEditorOpen) {
                pendingSoloEditorOpen = false;
                if (client.getSingleplayerServer() != null) {
                    client.setScreen(ConfigScreen.fromPauseMenu(new IngameMenuScreen(true)));
                }
            }
            updateGuiScale(client);
            showLocalWorldEditorHint(client);
    }

    static void openServerEditor(Minecraft client, String json) {
        if (!ClientNetworking.canManageServer()) return;
        EditorData data;
        try {
            data = GSON.fromJson(json, EditorData.class);
        } catch (RuntimeException error) {
            return;
        }
        if (data == null || data.config() == null) return;
        var serverDraft = ConfigLoader.copy(data.config());
        ConfigLoader.mergeGlobalLibraryTemplates(serverDraft, ConfigLoader.get());
        deferEditorOpen(() -> {
            Screen parent = client.screen;
            client.setScreen(new ConfigScreen(parent, serverDraft, data.loadedTableIds(), true,
                    data.activeWorldId(), data.activeWorldName()));
        });
    }

    static void applyServerPreview(Minecraft client, String json) {
        if (!ClientNetworking.canManageServer()) return;
        LootTablePreview preview = LootTablePreviewService.fromJson(json);
        if (preview != null && ClientNetworking.completePreview(preview)) return;
        if (preview != null && client.screen instanceof LoadedLootTablesScreen screen) {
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

        ITextComponent editorLink = new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.world_tip.link")
                .setStyle(Style.EMPTY.withColor(TextFormatting.AQUA).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/customloottables_solo"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.world_tip.hover"))));
        client.player.sendMessage(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.world_tip", editorLink),
                java.util.UUID.randomUUID());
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
        if (levelName != null && !levelName.trim().isEmpty()) {
            Path saves = client.getLevelSource().getBaseDir();
            Path worldDirectory = saves.resolve(levelName);
            if (Files.isDirectory(worldDirectory)) return worldDirectory;
        }
        return client.getSingleplayerServer().getWorldPath(FolderName.ROOT);
    }

    private static void updateGuiScale(Minecraft client) {
        Screen screen = client.screen;
        boolean customScreen = screen != null
                && screen.getClass().getPackage().getName().startsWith("fr.zazac1.customloottables.client");
        boolean automaticScale = editorAutomaticGuiScale != null
                ? editorAutomaticGuiScale : ConfigLoader.get().automatic_gui_scale;
        if (customScreen && automaticScale) {
            if (previousGuiScale == null) previousGuiScale = client.options.guiScale;
            // Custom Recipes deliberately uses one stable editor scale.  Keeping the
            // same value here avoids the editor becoming tiny in a restored window
            // and also prevents a resize from changing every panel's proportions.
            int targetScale = 3;
            if (client.options.guiScale != targetScale) {
                client.options.guiScale = targetScale;
                client.resizeDisplay();
            }
        } else if (previousGuiScale != null) {
            int restore = previousGuiScale;
            previousGuiScale = null;
            if (client.options.guiScale != restore) {
                client.options.guiScale = restore;
                client.resizeDisplay();
            }
            if (!customScreen) editorAutomaticGuiScale = null;
        }
    }

    static void setEditorAutomaticGuiScale(boolean enabled) {
        editorAutomaticGuiScale = enabled;
    }

    static List<String> catalog(Collection<String> loadedIds, boolean preloadEnabled) {
        if (!preloadEnabled || preloadedCatalog.isEmpty()) return DefaultLootTableCatalog.collect(loadedIds);
        ArrayList<String> merged = new ArrayList<>(preloadedCatalog);
        if (loadedIds != null) merged.addAll(loadedIds);
        return merged.stream().distinct().sorted().collect(java.util.stream.Collectors.toList());
    }

    static void refreshPreloadedCatalog(boolean enabled) {
        if (!enabled) {
            preloadGeneration++;
            preloadedCatalog = Java8.list();
            BulkLootPreviewIndex.cancel();
            return;
        }
        refreshPreloadedCatalogAsync(Minecraft.getInstance());
    }
    private static void refreshPreloadedCatalogAsync(Minecraft client) {
        int generation = ++preloadGeneration;
        CompletableFuture.supplyAsync(ClientInit::buildPreloadedCatalog)
                .thenAccept(catalog -> client.execute(() -> {
                    if (generation != preloadGeneration) return;
                    preloadedCatalog = catalog;
                    BulkLootPreviewIndex.prepare(client, catalog, "startup", false);
                }))
                .exceptionally(error -> null);
    }
    private static List<String> buildPreloadedCatalog() {
        ArrayList<String> ids = new ArrayList<>(DefaultLootTableCatalog.collect(Java8.list()));
        ids.addAll(ClientLootTablePreviewLoader.discoverLootTableIds());
        return ids.stream().distinct().sorted().collect(java.util.stream.Collectors.toList());
    }
}

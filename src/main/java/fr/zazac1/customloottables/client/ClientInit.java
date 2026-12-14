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
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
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
import java.util.concurrent.CompletableFuture;
import fr.zazac1.customloottables.DefaultLootTableCatalog;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

@Environment(EnvType.CLIENT)
public final class ClientInit implements ClientModInitializer {
    private static final Gson GSON = new Gson();
    private static final int MAX_PACKET_CHARS = 1_000_000;
    private static Integer previousGuiScale;
    private static Boolean editorAutomaticGuiScale;
    private static List<String> preloadedCatalog = List.of();
    private static String activeClientWorldId = "";
    /** Opening must wait until the chat screen has completed its command-close cycle. */
    private static boolean pendingSoloEditorOpen;
    /** Server commands use the same one-tick delay as Custom Recipes. */
    private static Runnable deferredEditorOpen;
    private static int deferredEditorOpenTicks;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                literal("customloottables_solo")
                        .requires(source -> Minecraft.getInstance().getSingleplayerServer() != null)
                        .executes(context -> queueSoloEditor())
        ));
        ClientPlayNetworking.registerGlobalReceiver(OpenEditorPayload.ID,
                (minecraft, handler, buffer, responseSender) -> {
            String json = buffer.readUtf(MAX_PACKET_CHARS);
            minecraft.execute(() -> {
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
                    Screen parent = minecraft.screen;
                    minecraft.setScreen(new ConfigScreen(parent, serverDraft, data.loadedTableIds(), true,
                            data.activeWorldId(), data.activeWorldName()));
                });
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(SaveResultPayload.ID,
                (minecraft, handler, buffer, responseSender) -> {
            String result = buffer.readUtf(MAX_PACKET_CHARS);
            minecraft.execute(() -> {
                if (ClientNetworking.canManageServer()) ClientNetworking.completeSave(result);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(LootTablePreviewPayload.ID,
                (minecraft, handler, buffer, responseSender) -> {
            String json = buffer.readUtf(MAX_PACKET_CHARS);
            minecraft.execute(() -> {
                if (!ClientNetworking.canManageServer()) return;
                LootTablePreview preview = LootTablePreviewService.fromJson(json);
                if (preview != null && ClientNetworking.completePreview(preview)) return;
                if (preview != null && minecraft.screen instanceof LoadedLootTablesScreen screen) {
                    screen.applyPreview(preview);
                }
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            openDeferredEditorIfReady();
            if (pendingSoloEditorOpen) {
                pendingSoloEditorOpen = false;
                if (minecraft.getSingleplayerServer() != null) {
                    minecraft.setScreen(ConfigScreen.fromPauseMenu(new PauseScreen(true)));
                }
            }
            updateGuiScale(minecraft);
            showLocalWorldEditorHint(minecraft);
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(minecraft -> {
            ClientLootStacks.preloadAtStartup(minecraft);
            if (ConfigLoader.get().preload_loot_tables_on_startup) {
                refreshPreloadedCatalogAsync(minecraft);
            }
        });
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

    private static void showLocalWorldEditorHint(Minecraft minecraft) {
        if (minecraft.getSingleplayerServer() == null) {
            activeClientWorldId = "";
            return;
        }
        if (minecraft.player == null) return;

        String worldId = currentLocalWorldId(minecraft);
        if (worldId.equals(activeClientWorldId)) return;
        activeClientWorldId = worldId;

        String levelName = minecraft.getSingleplayerServer().getWorldData().getLevelName();
        long day = minecraft.getSingleplayerServer().overworld().getDayTime() / 24_000L;
        String worldInstanceId = currentLocalWorldInstanceId(minecraft);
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
        minecraft.player.displayClientMessage(Component.translatable("customloottables.chat.world_tip", editorLink), false);
    }

    private static String currentLocalWorldId(Minecraft minecraft) {
        return WorldLootTableAssignments.worldId(currentLocalWorldDirectory(minecraft));
    }

    private static String currentLocalWorldInstanceId(Minecraft minecraft) {
        Path worldDirectory = currentLocalWorldDirectory(minecraft);
        try {
            long created = Files.readAttributes(worldDirectory, BasicFileAttributes.class)
                    .creationTime().toMillis();
            return "created-" + created;
        } catch (Exception ignored) {
            return "seed-" + minecraft.getSingleplayerServer().overworld().getSeed();
        }
    }

    private static Path currentLocalWorldDirectory(Minecraft minecraft) {
        String levelName = minecraft.getSingleplayerServer().getWorldData().getLevelName();
        if (levelName != null && !levelName.isBlank()) {
            Path saves = minecraft.getLevelSource().getBaseDir();
            Path worldDirectory = saves.resolve(levelName);
            if (Files.isDirectory(worldDirectory)) return worldDirectory;
        }
        return minecraft.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
    }

    private static void updateGuiScale(Minecraft minecraft) {
        Screen screen = minecraft.screen;
        boolean customScreen = screen != null
                && screen.getClass().getPackageName().startsWith("fr.zazac1.customloottables.client");
        boolean automaticScale = editorAutomaticGuiScale != null
                ? editorAutomaticGuiScale : ConfigLoader.get().automatic_gui_scale;
        if (customScreen && automaticScale) {
            if (previousGuiScale == null) previousGuiScale = minecraft.options.guiScale().get();
            // Keep the preferred scale on large displays, but reserve enough GUI space
            // for the item grid and its controls instead of letting their hit boxes overlap.
            int targetScale = automaticEditorGuiScale(minecraft.getWindow().getWidth(),
                    minecraft.getWindow().getHeight());
            if (minecraft.options.guiScale().get() != targetScale) {
                minecraft.options.guiScale().set(targetScale);
                minecraft.resizeDisplay();
            }
        } else if (previousGuiScale != null) {
            int restore = previousGuiScale;
            previousGuiScale = null;
            if (minecraft.options.guiScale().get() != restore) {
                minecraft.options.guiScale().set(restore);
                minecraft.resizeDisplay();
            }
            if (!customScreen) editorAutomaticGuiScale = null;
        }
    }

    static int automaticEditorGuiScale(int framebufferWidth, int framebufferHeight) {
        return Math.max(1, Math.min(3, Math.min(framebufferWidth / 520, framebufferHeight / 360)));
    }

    static void setEditorAutomaticGuiScale(boolean enabled) {
        editorAutomaticGuiScale = enabled;
    }

    static List<String> catalog(Collection<String> loadedIds, boolean preloadEnabled) {
        if (!preloadEnabled || preloadedCatalog.isEmpty()) return DefaultLootTableCatalog.collect(loadedIds);
        ArrayList<String> merged = new ArrayList<>(preloadedCatalog);
        if (loadedIds != null) merged.addAll(loadedIds);
        return merged.stream().distinct().sorted().toList();
    }

    static void refreshPreloadedCatalog(boolean enabled) {
        if (!enabled) {
            preloadGeneration++;
            preloadedCatalog = List.of();
            BulkLootPreviewIndex.cancel();
            return;
        }
        refreshPreloadedCatalogAsync(Minecraft.getInstance());
    }

    private static int preloadGeneration;

    private static void refreshPreloadedCatalogAsync(Minecraft minecraft) {
        int generation = ++preloadGeneration;
        CompletableFuture.supplyAsync(ClientInit::buildPreloadedCatalog)
                .thenAccept(catalog -> minecraft.execute(() -> {
                    if (generation != preloadGeneration) return;
                    preloadedCatalog = catalog;
                    BulkLootPreviewIndex.prepare(minecraft, catalog, "startup", false);
                }))
                .exceptionally(error -> null);
    }

    private static List<String> buildPreloadedCatalog() {
        ArrayList<String> ids = new ArrayList<>(DefaultLootTableCatalog.collect(List.of()));
        ids.addAll(ClientLootTablePreviewLoader.discoverLootTableIds());
        return ids.stream().distinct().sorted().toList();
    }
}





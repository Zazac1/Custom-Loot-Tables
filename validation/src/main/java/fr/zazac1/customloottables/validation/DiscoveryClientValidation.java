package fr.zazac1.customloottables.validation;

import fr.zazac1.customloottables.ModConfig;
import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.client.ConfigScreen;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.client.Minecraft;

@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = "customloottables", value = net.minecraftforge.api.distmarker.Dist.CLIENT)
public final class DiscoveryClientValidation {
    private static int ticks, phase;
    private static ConfigScreen editor;
    private static final String TARGET = "clt_discovery:custom/arbitrary_chest";
    private static final String SOURCE = "clt_discovery:custom/source";
    private static Object call(String type, Object target, String name, Class<?>[] parameters, Object... args) throws Exception {
        Method method = Class.forName("fr.zazac1.customloottables.client." + type).getDeclaredMethod(name, parameters);
        method.setAccessible(true); return method.invoke(target, args);
    }
    private static List<?> catalog() throws Exception { return (List<?>)call("ClientInit", null, "catalog", new Class<?>[]{java.util.Collection.class, boolean.class}, List.of(), true); }
    private static List<?> editorCatalog() throws Exception { return (List<?>)call("ConfigScreen", editor, "catalogTableIds", new Class<?>[]{}); }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void tick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        if (!Boolean.getBoolean("customloottables.discoveryValidation") || phase < 0) return;
        Minecraft client = Minecraft.getInstance();
        try {
            if (++ticks > 6000) throw new AssertionError("Timed out waiting for pre-world mod discovery");
            require(client.level == null && client.getSingleplayerServer() == null, "Validation must run before opening a world");
            if (client.screen != null && client.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) {
                client.setScreen(new net.minecraft.client.gui.screens.TitleScreen()); return;
            }
            if (ticks % 200 == 0) System.out.println("CLT_DISCOVERY_PROGRESS: phase=" + phase + ", screen=" + (client.screen == null ? "none" : client.screen.getClass().getSimpleName()) + ", fixture=" + catalog().contains(TARGET));
            if (phase == 0) {
                if (client.screen == null || !client.screen.getClass().getSimpleName().equals("TitleScreen") || !catalog().contains(TARGET)) return;
                LootTablePreview preview = (LootTablePreview)call("ClientLootTablePreviewLoader", null, "load", new Class<?>[]{String.class}, TARGET);
                require(preview.available(), "Discovered table cannot be read");
                require(preview.entries().stream().anyMatch(entry -> entry.itemId().equals("minecraft:diamond")), "Nested source not resolved before a world");
                require(preview.entries().stream().anyMatch(entry -> entry.itemId().equals("minecraft:emerald")), "Mod item tag not resolved before a world");
                require(preview.entries().stream().filter(entry -> entry.itemId().equals("minecraft:book"))
                        .flatMap(entry -> entry.enchantmentFunctions().stream())
                        .anyMatch(description -> description.contains("minecraft:unbreaking")),
                        "Loot-function enchantment catalogue not resolved before a world");
                ModConfig draft = new ModConfig(); draft.automatic_gui_scale = false;
                editor = new ConfigScreen(client.screen, draft, List.of(), false, "", "");
                client.setScreen(editor);
                require(editorCatalog().contains(TARGET), "The editor does not include the discovered table");
                call("ClientInit", null, "refreshPreloadedCatalog", new Class<?>[]{boolean.class}, false);
                require(!catalog().contains(TARGET) && !editorCatalog().contains(TARGET), "Disabling preload kept stale table IDs");
                call("ClientInit", null, "refreshPreloadedCatalog", new Class<?>[]{boolean.class}, true);
                phase = 1;
            } else {
                if (!catalog().contains(TARGET)) return;
                if (!(Boolean)call("BulkLootPreviewIndex", null, "ready", new Class<?>[]{})) return;
                require(editorCatalog().contains(TARGET), "The already-created editor did not refresh after preload");
                List<?> sources = (List<?>)call("BulkLootPreviewIndex", null, "matchingItems", new Class<?>[]{String.class}, "minecraft:diamond");
                require(sources.contains(SOURCE), "Bulk search missed the indirect source table");
                System.out.println("CLT_DISCOVERY_CLIENT_PASS: actual mod origins, arbitrary tables, nested/tag/enchantment previews, bulk index, preload toggle and live editor refresh; catalog=" + catalog().size());
                phase = -1; client.stop();
            }
        } catch (Throwable error) {
            System.err.println("CLT_DISCOVERY_CLIENT_FAIL"); error.printStackTrace(); phase = -1; client.stop();
        }
    }
}

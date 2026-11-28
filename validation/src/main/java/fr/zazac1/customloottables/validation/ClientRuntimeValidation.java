package fr.zazac1.customloottables.validation;

import fr.zazac1.customloottables.*;
import fr.zazac1.customloottables.client.ConfigScreen;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.MainMenuScreen;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Runs only in an isolated, explicitly requested development client. */
@Mod.EventBusSubscriber(modid = "customloottables", value = Dist.CLIENT)
public final class ClientRuntimeValidation {
    private static int ticks, step = -1;
    private static ConfigScreen home;
    private static List<Screen> screens;
    private static final List<String> issues = new ArrayList<>();
    private static Object construct(String name, Object... arguments) throws Exception {
        Class<?> type = Class.forName("fr.zazac1.customloottables.client." + name);
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            if (parameters.length != arguments.length) continue;
            boolean matches = true;
            for (int i = 0; i < parameters.length; i++) if (arguments[i] != null && !parameters[i].isInstance(arguments[i])) matches = false;
            if (matches) { constructor.setAccessible(true); return constructor.newInstance(arguments); }
        }
        throw new NoSuchMethodException(name);
    }
    private static Object call(Object target, String method, Class<?>[] parameters, Object... arguments) throws Exception {
        Method found = target.getClass().getDeclaredMethod(method, parameters); found.setAccessible(true); return found.invoke(target, arguments);
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void initialize(Minecraft client) throws Exception {
        ModConfig config = new ModConfig(); config.automatic_gui_scale = false;
        home = new ConfigScreen(client.screen, config, Arrays.asList("minecraft:chests/simple_dungeon"), false, "", "");
        LootTableDefinition table = new LootTableDefinition(); table.id = "minecraft:chests/simple_dungeon";
        LootPoolDefinition pool = new LootPoolDefinition(); table.pools.add(pool);
        LootEntryDefinition entry = new LootEntryDefinition(); entry.item_id = "minecraft:diamond_sword"; pool.entries.add(entry);
        EnchantmentDefinition enchantment = new EnchantmentDefinition(); enchantment.enchantment_id = "minecraft:sharpness";
        enchantment.level_weights = new ArrayList<>(Arrays.asList(0, 1, 2, 3, 4)); entry.enchantments.add(enchantment);
        screens = new ArrayList<>(); screens.add(home);
        for (String name : Arrays.asList("LootTablesScreen", "LoadedLootTablesScreen", "BulkLootChangesScreen", "DatapackExportScreen", "ExportFormatScreen", "ModSettingsScreen", "LootTargetSelectScreen")) screens.add((Screen)construct(name, home));
        screens.add((Screen)construct("LootTableEditorScreen", home, table));
        screens.add((Screen)construct("LootEntriesScreen", home, table));
        screens.add((Screen)construct("LootEntryEditorScreen", home, table, entry));
        screens.add((Screen)construct("LootPreviewScreen", home, table));
        screens.add((Screen)construct("MapGenerationEditorScreen", home, entry));
        screens.add((Screen)construct("EnchantmentEditorScreen", home, entry));
        screens.add((Screen)construct("EnchantmentWarningScreen", home, entry));
        screens.add((Screen)construct("LootConditionsEditorScreen", home, pool, entry));
        screens.add((Screen)construct("ImportConfigurationScreen", home, config));
        Class<?> conditions = Class.forName("fr.zazac1.customloottables.client.LootConditionsEditorScreen");
        Field presetField = conditions.getDeclaredField("preset"); presetField.setAccessible(true);
        for (Object preset : presetField.getType().getEnumConstants()) {
            Screen editor = (Screen)construct("LootConditionsEditorScreen", home, pool, entry);
            presetField.set(editor, preset); screens.add(editor);
        }
        // Exercise the one-level bulk snapshot on the live client model.
        call(home, "capturePreBulkSave", new Class<?>[]{List.class}, Arrays.asList(table.id));
        require((Boolean)call(home, "hasPreBulkSave", new Class<?>[]{}), "Bulk snapshot not available");
        require((Boolean)call(home, "restorePreBulkSave", new Class<?>[]{}), "Bulk undo failed");
        Class<?> enchantments = Class.forName("fr.zazac1.customloottables.client.EnchantmentEditorScreen");
        Method options = enchantments.getDeclaredMethod("lootFunctionEnchantments", String.class, String.class, boolean.class); options.setAccessible(true);
        List<?> compatible = (List<?>)options.invoke(null, "", "minecraft:diamond_sword", true);
        require(compatible.contains("minecraft:sharpness") && !compatible.contains("minecraft:respiration"), "Native enchantment compatibility differs from the target item");
        client.options.guiScale = 2; client.resizeDisplay();
        System.out.println("CLT_CLIENT_JAVA: " + System.getProperty("java.version"));
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (!Boolean.getBoolean("customloottables.runtimeValidation") || event.phase != TickEvent.Phase.END) return;
        Minecraft client = Minecraft.getInstance();
        if (++ticks > 18000) { System.err.println("CLT_CLIENT_VALIDATION_FAIL: timeout"); client.stop(); return; }
        try {
            if (step < 0) {
                if (!(client.screen instanceof MainMenuScreen) || client.getOverlay() != null) return;
                initialize(client); step = 0; ticks = 0;
            }
            if (ticks % 12 != 0) return;
            int screenIndex = step / 4, phase = step % 4;
            if (screenIndex >= screens.size()) {
                Class<?> index = Class.forName("fr.zazac1.customloottables.client.BulkLootPreviewIndex");
                Method ready = index.getDeclaredMethod("ready"); ready.setAccessible(true);
                require((Boolean)ready.invoke(null), "The pre-world loot index did not finish");
                Method matches = index.getDeclaredMethod("matchingItems", String.class); matches.setAccessible(true);
                require(((List<?>)matches.invoke(null, "minecraft:diamond")).contains("minecraft:chests/end_city_treasure"), "The live index missed a native diamond source");
                require(issues.isEmpty(), String.join("; ", issues));
                System.out.println("CLT_CLIENT_VALIDATION_PASS: " + screens.size() + " screens, native compatibility, bulk undo, minimum GUI bounds");
                step = Integer.MIN_VALUE; client.stop(); return;
            }
            Screen screen = screens.get(screenIndex);
            if (phase == 0 || phase == 2) {
                int w = phase == 0 ? 640 : 1280, h = phase == 0 ? 480 : 720;
                org.lwjgl.glfw.GLFW.glfwSetWindowSize(client.getWindow().getWindow(), w, h);
                client.resizeDisplay(); client.setScreen(screen);
            }
            else {
                for (net.minecraft.client.gui.IGuiEventListener child : screen.children()) if (child instanceof Widget) {
                    Widget widget = (Widget)child;
                    if (widget.visible && (widget.x < 0 || widget.y < 0 || widget.x + widget.getWidth() > screen.width || widget.y + widget.getHeight() > screen.height))
                        issues.add(screen.getClass().getSimpleName() + ": " + widget.getMessage().getString() + " @" + widget.x + "," + widget.y + " " + widget.getWidth() + "x" + widget.getHeight());
                }
                if (screen.getClass().getSimpleName().equals("EnchantmentEditorScreen")) {
                    Field levels = screen.getClass().getDeclaredField("levelFields"); levels.setAccessible(true);
                    Method bar = screen.getClass().getDeclaredMethod("levelScrollbarX"); bar.setAccessible(true);
                    for (Object field : (List<?>)levels.get(screen)) {
                        Widget widget = (Widget)field;
                        require(widget.x + widget.getWidth() < (Integer)bar.invoke(screen), "The level scrollbar covers an enchantment weight");
                    }
                }
                System.out.println("CLT_CLIENT_SCREEN: " + screen.getClass().getSimpleName());
                ScreenShotHelper.grab(client.gameDirectory, "clt-" + screenIndex + "-" + screen.getClass().getSimpleName() + "-" + screen.width + ".png",
                        client.getWindow().getWidth(), client.getWindow().getHeight(), client.getMainRenderTarget(), message -> {});
            }
            step++;
        } catch (Throwable error) { System.err.println("CLT_CLIENT_VALIDATION_FAIL"); error.printStackTrace(); step = Integer.MIN_VALUE; client.stop(); }
    }
}

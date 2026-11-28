package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.ModConfig;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** Opens the real editor in a real client and drives every main navigation path. */
@SuppressWarnings("UnstableApiUsage")
public final class ClientEditorGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        assertTitleScreenItemsAreUsable(context);

        try (TestSingleplayerContext ignored = context.worldBuilder().create()) {
            context.setScreen(() -> new ConfigScreen(null, new ModConfig(),
                    List.of("minecraft:chests/simple_dungeon"), false, "gametest-world", "GameTest World"));
            context.waitForScreen(ConfigScreen.class);
            context.takeScreenshot("custom-loot-tables-home");

            openAndReturn(context, 1, LootTablesScreen.class);
            openAndReturn(context, 2, LootTableEditorScreen.class);
            openAndReturn(context, 3, LoadedLootTablesScreen.class);
            openAndReturn(context, 4, BulkLootChangesScreen.class);
            verifyImportConfirmation(context);
        }
    }

    private static void verifyImportConfirmation(ClientGameTestContext context) {
        ModConfig imported = new ModConfig();
        LootTableDefinition table = new LootTableDefinition();
        table.id = "customloottables_test:imported";
        table.mode = "empty";
        imported.global_config.loot_tables.add(table);

        context.runOnClient(client -> {
            ConfigScreen editor = (ConfigScreen) client.gui.screen();
            assertHomeFileButtonVisible(editor, "customloottables.button.import");
            assertHomeFileButtonVisible(editor, "customloottables.button.export");
            client.gui.setScreen(new ImportConfigurationScreen(editor, imported));
        });
        context.waitForScreen(ImportConfigurationScreen.class);
        context.takeScreenshot("custom-loot-tables-import-confirmation");
        pressButton(context, ImportConfigurationScreen.class, 1);
        context.waitForScreen(ConfigScreen.class);
        context.runOnClient(client -> {
            ConfigScreen editor = (ConfigScreen) client.gui.screen();
            if (!editor.config().global_config.loot_tables.isEmpty()) {
                throw new AssertionError("Cancel must keep the current editor draft");
            }
            client.gui.setScreen(new ImportConfigurationScreen(editor, imported));
        });
        context.waitForScreen(ImportConfigurationScreen.class);
        pressButton(context, ImportConfigurationScreen.class, 0);
        context.waitForScreen(ConfigScreen.class);
        context.runOnClient(client -> {
            ConfigScreen editor = (ConfigScreen) client.gui.screen();
            if (!table.id.equals(editor.config().global_config.loot_tables.getFirst().id)) {
                throw new AssertionError("Confirm must stage the imported loot table");
            }
            ConfigLoader.invalidate();
            if (ConfigLoader.get().global_config.loot_tables.stream().anyMatch(saved -> table.id.equals(saved.id))) {
                throw new AssertionError("Confirm must leave the file unchanged until Save");
            }
            editor.onClose();
        });
        context.waitForScreen(SaveChangesScreen.class);
        context.takeScreenshot("custom-loot-tables-save-confirmation");
        pressButton(context, SaveChangesScreen.class, 2);
        context.waitForScreen(ConfigScreen.class);
    }

    private static void assertHomeFileButtonVisible(ConfigScreen editor, String translationKey) {
        String label = Component.translatable(translationKey).getString();
        Button button = editor.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(candidate -> label.equals(candidate.getMessage().getString())).findFirst().orElseThrow();
        if (button.getX() < 0 || button.getY() < 0 || button.getX() + button.getWidth() > editor.width
                || button.getY() + button.getHeight() > editor.height) {
            throw new AssertionError(label + " must fit within the editor window");
        }
    }

    private static void assertTitleScreenItemsAreUsable(ClientGameTestContext context) {
        context.runOnClient(client -> {
            ItemStack stack = ClientLootStacks.stack(Items.BOOKSHELF);
            if (stack.isEmpty()) throw new AssertionError("The title-screen icon stack is empty");
            String name = stack.getHoverName().getString();
            if (name.isBlank() || name.contains("item.minecraft")) {
                throw new AssertionError("The title-screen item name is not translated: " + name);
            }
        });
    }

    private static void openAndReturn(ClientGameTestContext context, int homeButtonIndex,
                                      Class<? extends Screen> expected) {
        pressButton(context, ConfigScreen.class, homeButtonIndex);
        context.waitForScreen(expected);
        context.runOnClient(client -> client.gui.setScreen(new ConfigScreen(null, new ModConfig(),
                List.of("minecraft:chests/simple_dungeon"), false, "gametest-world", "GameTest World")));
        context.waitForScreen(ConfigScreen.class);
    }

    private static void pressButton(ClientGameTestContext context, Class<? extends Screen> expected, int index) {
        context.runOnClient(client -> {
            Screen screen = client.gui.screen();
            if (!expected.isInstance(screen)) {
                throw new AssertionError("Expected the Custom Loot Tables home screen");
            }
            List<Button> buttons = screen.children().stream()
                    .filter(Button.class::isInstance)
                    .map(Button.class::cast)
                    .toList();
            if (buttons.size() <= index) {
                throw new AssertionError("Home button " + index + " is missing; found " + buttons.size());
            }
            Button button = buttons.get(index);
            if (!button.active) throw new AssertionError("Home button " + index + " is disabled");
            button.onPress(new InputWithModifiers() {
                @Override public int input() { return 0; }
                @Override public int modifiers() { return 0; }
            });
        });
        context.waitTick();
    }
}

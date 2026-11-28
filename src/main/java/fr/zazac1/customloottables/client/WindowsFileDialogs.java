package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.CustomLootTablesMod;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Native JSON chooser using Minecraft's bundled LWJGL runtime. */
final class WindowsFileDialogs {
    static void openJson(Consumer<Path> selected, Consumer<String> failed) {
        run(I18n.get("customloottables.file_dialog.open_title"), initialDirectory(), false, selected, failed);
    }

    static void saveJson(String filename, Consumer<Path> selected, Consumer<String> failed) {
        run(I18n.get("customloottables.file_dialog.save_title"),
                java.nio.file.Paths.get(initialDirectory(), filename).toString(), true, "*.json",
                I18n.get("customloottables.file_dialog.filter"), selected, failed);
    }

    static void saveZip(String filename, Consumer<Path> selected, Consumer<String> failed) {
        run(I18n.get("customloottables.file_dialog.datapack_title"),
                java.nio.file.Paths.get(initialDirectory(), filename).toString(), true, "*.zip",
                I18n.get("customloottables.file_dialog.zip_filter"), selected, failed);
    }

    private static void run(String title, String defaultPath, boolean save,
                            Consumer<Path> selected, Consumer<String> failed) {
        run(title, defaultPath, save, "*.json", I18n.get("customloottables.file_dialog.filter"),
                selected, failed);
    }

    private static void run(String title, String defaultPath, boolean save,
                            String pattern, String filterDescription,
                            Consumer<Path> selected, Consumer<String> failed) {
        Thread thread = new Thread(() -> {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer filters = stack.pointers(stack.UTF8(pattern));
                String result = save
                        ? TinyFileDialogs.tinyfd_saveFileDialog(title, defaultPath, filters,
                        filterDescription)
                        : TinyFileDialogs.tinyfd_openFileDialog(title, defaultPath, filters,
                        filterDescription, false);
                Minecraft.getInstance().execute(() -> {
                    focusGame();
                    if (result != null && !result.trim().isEmpty()) selected.accept(java.nio.file.Paths.get(result));
                });
            } catch (Throwable error) {
                CustomLootTablesMod.LOGGER.error("Native file chooser failed", error);
                Minecraft.getInstance().execute(() -> {
                    focusGame();
                    failed.accept("Could not open the file chooser: " + error.getMessage());
                });
            }
        }, "CustomLootTables-NativeFileDialog");
        thread.setDaemon(true);
        thread.start();
    }

    private static String initialDirectory() {
        Path home = java.nio.file.Paths.get(System.getProperty("user.home"));
        Path documents = home.resolve("Documents");
        return Files.isDirectory(documents) ? documents.toString() : home.toString();
    }

    private static void focusGame() {
        try {
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.getWindow() != null) {
                GLFW.glfwShowWindow(client.getWindow().getWindow());
                GLFW.glfwFocusWindow(client.getWindow().getWindow());
            }
        } catch (Throwable ignored) {
            // Focus restoration must not turn a successful import/export into an error.
        }
    }

    private WindowsFileDialogs() {}
}

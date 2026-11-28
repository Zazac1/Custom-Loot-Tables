package fr.zazac1.customloottables.client;

import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLVideo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Uses the native Windows chooser in a separate process, never AWT inside the LWJGL client. */
final class WindowsFileDialogs {
    private static final String JSON_FILTER = "Custom Loot Tables config (*.json)|*.json|All files (*.*)|*.*";
    private static final String ZIP_FILTER = "Minecraft datapack (*.zip)|*.zip|All files (*.*)|*.*";

    static void openJson(Consumer<Path> selected, Consumer<String> failed) {
        run("OpenFileDialog", "", JSON_FILTER, selected, failed);
    }

    static void saveJson(String filename, Consumer<Path> selected, Consumer<String> failed) {
        run("SaveFileDialog", filename, JSON_FILTER, selected, failed);
    }

    static void saveZip(String filename, Consumer<Path> selected, Consumer<String> failed) {
        run("SaveFileDialog", filename, ZIP_FILTER, selected, failed);
    }

    private static void run(String type, String filename, String filter,
                            Consumer<Path> selected, Consumer<String> failed) {
        Thread dialogThread = new Thread(() -> {
            try {
                String command = "$ErrorActionPreference = 'Stop'; Add-Type -AssemblyName System.Windows.Forms; "
                        + "$d = New-Object System.Windows.Forms." + type + "; "
                        + "$d.Filter = '" + filter.replace("'", "''") + "'; "
                        + "$d.InitialDirectory = [Environment]::GetFolderPath('MyDocuments'); "
                        + (filename.isBlank() ? "" : "$d.FileName = '" + filename.replace("'", "''") + "'; ")
                        + "if ($d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) { [Console]::Out.Write($d.FileName) }";
                Process process = new ProcessBuilder("powershell.exe", "-NoProfile", "-STA", "-Command", command)
                        .redirectErrorStream(true).start();
                String result = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
                int exit = process.waitFor();
                Minecraft.getInstance().execute(() -> {
                    focusGame();
                    if (exit != 0) failed.accept("Windows file dialog failed.");
                    else if (!result.isBlank()) selected.accept(Path.of(result));
                });
            } catch (IOException | InterruptedException error) {
                if (error instanceof InterruptedException) Thread.currentThread().interrupt();
                Minecraft.getInstance().execute(() -> {
                    focusGame();
                    failed.accept(error.getMessage());
                });
            }
        }, "CustomLootTables-NativeFileDialog");
        dialogThread.setDaemon(true);
        dialogThread.start();
    }

    private static void focusGame() {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.getWindow() != null) {
            SDLVideo.SDL_ShowWindow(client.getWindow().handle());
            SDLVideo.SDL_RaiseWindow(client.getWindow().handle());
        }
    }

    private WindowsFileDialogs() {}
}

package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.google.gson.Gson;
import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.ModNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class ClientNetworking {
    private static final int MAX_CONFIG_CHARS = 1_000_000;
    private static final Gson GSON = new Gson();
    private static BiConsumer<Boolean, String> saveCallback;
    private static Consumer<fr.zazac1.customloottables.LootTablePreview> previewCallback;

    static boolean canManageServer() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null) return false;
        if (client.getSingleplayerServer() != null) return true;
        return client.player.hasPermissions(2);
    }

    static boolean save(fr.zazac1.customloottables.ModConfig config, BiConsumer<Boolean, String> callback) {
        return save(ConfigLoader.toJson(config), callback);
    }

    static boolean save(String json, BiConsumer<Boolean, String> callback) {
        if (!canManageServer()) {
            callback.accept(false, "The server editor is not available for this connection.");
            return false;
        }
        if (saveCallback != null) {
            callback.accept(false, "A server save is already in progress.");
            return false;
        }
        if (json.length() > MAX_CONFIG_CHARS) {
            callback.accept(false, "The configuration is too large to send to the server.");
            return false;
        }
        saveCallback = callback;
        ModNetworking.sendSaveConfig(json);
        return true;
    }

    static boolean requestPreview(String tableId) {
        return requestPreview(tableId, null);
    }

    static boolean requestPreview(String tableId,
                                  Consumer<fr.zazac1.customloottables.LootTablePreview> callback) {
        if (!canManageServer() || tableId == null || tableId.length() > 512
                || ResourceLocation.tryParse(tableId) == null || previewCallback != null) return false;
        previewCallback = callback;
        ModNetworking.sendPreviewRequest(tableId);
        return true;
    }

    static boolean completePreview(fr.zazac1.customloottables.LootTablePreview preview) {
        Consumer<fr.zazac1.customloottables.LootTablePreview> callback = previewCallback;
        previewCallback = null;
        if (callback == null) return false;
        callback.accept(preview);
        return true;
    }

    static void completeSave(String result) {
        BiConsumer<Boolean, String> callback = saveCallback;
        saveCallback = null;
        if (callback == null) return;
        try {
            SaveResult parsed = GSON.fromJson(result, SaveResult.class);
            if (parsed == null) callback.accept(false, "The server returned an invalid save response.");
            else callback.accept(parsed.saved(), parsed.message() == null ? "" : parsed.message());
        } catch (RuntimeException error) {
            callback.accept(false, "The server returned an invalid save response.");
        }
    }

    @com.github.bsideup.jabel.Desugar
    private record SaveResult(boolean saved, String code, String message) {}

    private ClientNetworking() {}
}

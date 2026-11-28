package fr.zazac1.customloottables.client;

import com.google.gson.Gson;
import fr.zazac1.customloottables.SaveConfigPayload;
import fr.zazac1.customloottables.LootTablePreviewRequestPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.Permissions;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import fr.zazac1.customloottables.LootTablePreview;

final class ClientNetworking {
    private static final int MAX_CONFIG_CHARS = 1_000_000;
    private static final Gson GSON = new Gson();
    private static BiConsumer<Boolean, String> saveCallback;
    private static Consumer<LootTablePreview> previewCallback;

    static boolean canManageServer() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getConnection() == null) return false;
        if (minecraft.getSingleplayerServer() != null) return true;
        return minecraft.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    static boolean save(String json, BiConsumer<Boolean, String> callback) {
        if (!canManageServer() || !ClientPlayNetworking.canSend(SaveConfigPayload.ID)) {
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
        ClientPlayNetworking.send(new SaveConfigPayload(json));
        return true;
    }

    static boolean requestPreview(String tableId) {
        if (!canManageServer() || tableId == null || tableId.length() > 512
                || Identifier.tryParse(tableId) == null
                || !ClientPlayNetworking.canSend(LootTablePreviewRequestPayload.ID)) return false;
        ClientPlayNetworking.send(new LootTablePreviewRequestPayload(tableId));
        return true;
    }

    static boolean requestPreview(String tableId, Consumer<LootTablePreview> callback) {
        if (previewCallback != null || callback == null || !requestPreview(tableId)) return false;
        previewCallback = callback;
        return true;
    }

    static boolean completePreview(LootTablePreview preview) {
        Consumer<LootTablePreview> callback = previewCallback;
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

    private record SaveResult(boolean saved, String code, String message) {}

    private ClientNetworking() {}
}


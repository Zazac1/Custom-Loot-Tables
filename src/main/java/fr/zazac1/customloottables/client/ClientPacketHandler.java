package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import net.minecraft.client.Minecraft;

/** Client-only packet endpoints, isolated so a dedicated server never loads client classes. */
public final class ClientPacketHandler {
    public static void openEditor(String json) {
        var client = Minecraft.getInstance();
        client.execute(() -> ClientInit.openServerEditor(client, json));
    }

    public static void saveResult(String json) {
        var client = Minecraft.getInstance();
        client.execute(() -> {
            if (ClientNetworking.canManageServer()) ClientNetworking.completeSave(json);
        });
    }

    public static void preview(String json) {
        var client = Minecraft.getInstance();
        client.execute(() -> ClientInit.applyServerPreview(client, json));
    }

    private ClientPacketHandler() {}
}

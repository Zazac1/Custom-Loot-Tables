package fr.zazac1.customloottables;

import fr.zazac1.customloottables.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

/** Forge transport for the same five editor flows used by the Fabric build. */
public final class ModNetworking {
    private static final int MAX_JSON_CHARS = 1_000_000;
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CustomLootTablesMod.MOD_ID, "main"),
            () -> PROTOCOL, ModNetworking::acceptsRemote, ModNetworking::acceptsRemote);
    private static int nextId;

    public static void initialize() {
        CHANNEL.registerMessage(nextId++, SaveConfigPacket.class, StringPacket::encode, SaveConfigPacket::decode,
                SaveConfigPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId++, PreviewRequestPacket.class, StringPacket::encode, PreviewRequestPacket::decode,
                PreviewRequestPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextId++, OpenEditorPacket.class, StringPacket::encode, OpenEditorPacket::decode,
                OpenEditorPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId++, SaveResultPacket.class, StringPacket::encode, SaveResultPacket::decode,
                SaveResultPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextId++, PreviewPacket.class, StringPacket::encode, PreviewPacket::decode,
                PreviewPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sendSaveConfig(String json) { CHANNEL.sendToServer(new SaveConfigPacket(json)); }
    public static void sendPreviewRequest(String id) { CHANNEL.sendToServer(new PreviewRequestPacket(id)); }
    public static boolean canSend(ServerPlayer player) {
        if (player == null) return false;
        try {
            return CHANNEL.isRemotePresent(player.connection.connection);
        } catch (RuntimeException ignored) {
            return false;
        }
    }
    public static void sendOpenEditor(ServerPlayer player, String json) { send(player, new OpenEditorPacket(json)); }
    public static void sendSaveResult(ServerPlayer player, String json) { send(player, new SaveResultPacket(json)); }
    public static void sendPreview(ServerPlayer player, String json) { send(player, new PreviewPacket(json)); }
    private static void send(ServerPlayer player, Object packet) {
        if (!canSend(player)) return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    private static boolean acceptsRemote(String version) {
        return PROTOCOL.equals(version) || NetworkRegistry.ABSENT.equals(version)
                || NetworkRegistry.ACCEPTVANILLA.equals(version);
    }

    private interface StringPacket {
        String value();
        static void encode(StringPacket packet, FriendlyByteBuf buffer) {
            buffer.writeUtf(packet.value(), MAX_JSON_CHARS);
        }
    }

    private static void handled(NetworkEvent.Context context) { context.setPacketHandled(true); }

    private record SaveConfigPacket(String value) implements StringPacket {
        static SaveConfigPacket decode(FriendlyByteBuf buffer) { return new SaveConfigPacket(buffer.readUtf(MAX_JSON_CHARS)); }
        static void handle(SaveConfigPacket packet, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            context.enqueueWork(() -> ServerNetworking.handleSave(context.getSender(), packet.value));
            handled(context);
        }
    }

    private record PreviewRequestPacket(String value) implements StringPacket {
        static PreviewRequestPacket decode(FriendlyByteBuf buffer) { return new PreviewRequestPacket(buffer.readUtf(512)); }
        static void handle(PreviewRequestPacket packet, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            context.enqueueWork(() -> ServerNetworking.handlePreview(context.getSender(), packet.value));
            handled(context);
        }
    }

    private record OpenEditorPacket(String value) implements StringPacket {
        static OpenEditorPacket decode(FriendlyByteBuf buffer) { return new OpenEditorPacket(buffer.readUtf(MAX_JSON_CHARS)); }
        static void handle(OpenEditorPacket packet, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientPacketHandler.openEditor(packet.value)));
            handled(context);
        }
    }

    private record SaveResultPacket(String value) implements StringPacket {
        static SaveResultPacket decode(FriendlyByteBuf buffer) { return new SaveResultPacket(buffer.readUtf(2048)); }
        static void handle(SaveResultPacket packet, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientPacketHandler.saveResult(packet.value)));
            handled(context);
        }
    }

    private record PreviewPacket(String value) implements StringPacket {
        static PreviewPacket decode(FriendlyByteBuf buffer) { return new PreviewPacket(buffer.readUtf(MAX_JSON_CHARS)); }
        static void handle(PreviewPacket packet, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientPacketHandler.preview(packet.value)));
            handled(context);
        }
    }

    private ModNetworking() {}
}

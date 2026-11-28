package fr.zazac1.customloottables;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record LootTablePreviewRequestPayload(String tableId) implements CustomPacketPayload {
    public static final Type<LootTablePreviewRequestPayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath(CustomLootTablesMod.MOD_ID, "preview_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LootTablePreviewRequestPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(512), LootTablePreviewRequestPayload::tableId, LootTablePreviewRequestPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}


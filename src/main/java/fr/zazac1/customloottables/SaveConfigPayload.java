package fr.zazac1.customloottables;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SaveConfigPayload(String json) implements CustomPacketPayload {
    public static final Type<SaveConfigPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(CustomLootTablesMod.MOD_ID, "save_config"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveConfigPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1_000_000), SaveConfigPayload::json, SaveConfigPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}

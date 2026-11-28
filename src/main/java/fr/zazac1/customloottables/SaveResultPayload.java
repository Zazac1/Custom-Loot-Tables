package fr.zazac1.customloottables;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SaveResultPayload(String result) implements CustomPacketPayload {
    public static final Type<SaveResultPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(CustomLootTablesMod.MOD_ID, "save_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveResultPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(2048), SaveResultPayload::result, SaveResultPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}

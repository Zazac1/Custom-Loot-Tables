package fr.zazac1.customloottables;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record OpenEditorPayload(String json) implements CustomPacketPayload {
    public static final Type<OpenEditorPayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath(CustomLootTablesMod.MOD_ID, "open_editor"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenEditorPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1_000_000), OpenEditorPayload::json, OpenEditorPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}


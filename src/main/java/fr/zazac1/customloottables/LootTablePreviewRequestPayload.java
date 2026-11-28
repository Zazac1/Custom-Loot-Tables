package fr.zazac1.customloottables;

import net.minecraft.resources.ResourceLocation;

public record LootTablePreviewRequestPayload(String tableId) {
    public static final ResourceLocation ID = new ResourceLocation(CustomLootTablesMod.MOD_ID, "preview_request");
}

package fr.zazac1.customloottables;

import net.minecraft.util.ResourceLocation;

@com.github.bsideup.jabel.Desugar

public record LootTablePreviewRequestPayload(String tableId) {
    public static final ResourceLocation ID = new ResourceLocation(CustomLootTablesMod.MOD_ID, "preview_request");
}

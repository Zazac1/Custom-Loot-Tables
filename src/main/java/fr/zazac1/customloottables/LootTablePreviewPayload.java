package fr.zazac1.customloottables;

import net.minecraft.resources.ResourceLocation;

public record LootTablePreviewPayload(String json) {
    public static final ResourceLocation ID = new ResourceLocation(CustomLootTablesMod.MOD_ID, "preview");
}

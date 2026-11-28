package fr.zazac1.customloottables;

import net.minecraft.resources.ResourceLocation;

public record SaveResultPayload(String result) {
    public static final ResourceLocation ID = new ResourceLocation(CustomLootTablesMod.MOD_ID, "save_result");
}

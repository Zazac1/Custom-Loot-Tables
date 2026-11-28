package fr.zazac1.customloottables;

import net.minecraft.util.ResourceLocation;

@com.github.bsideup.jabel.Desugar

public record SaveConfigPayload(String json) {
    public static final ResourceLocation ID = new ResourceLocation(CustomLootTablesMod.MOD_ID, "save_config");
}

package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Shared sprites copied from Custom Recipes so every editor uses the same visual language. */
final class CustomLootTableSprites {
    static final ResourceLocation ACCEPT = icon("accept");
    static final ResourceLocation REJECT = icon("reject");
    static final ResourceLocation ADD = icon("add");
    static final ResourceLocation EYE = icon("eye");
    static final ResourceLocation SAVE = icon("save");
    static final ResourceLocation RESET = icon("reset");
    static final ResourceLocation SETTINGS = icon("settings");
    static final ResourceLocation SCROLLER_IDLE = icon("scroller_idle");
    static final ResourceLocation SCROLLER_ACTIVE = icon("scroller_active");
    static final ResourceLocation SLOT = texture("gui/container/slot");
    static final ResourceLocation SLOT_SELECTED = texture("gui/container/slot_selected");
    static final ResourceLocation OUTPUT = texture("gui/container/output");
    static final ResourceLocation OUTPUT_SELECTED = texture("gui/container/output_selected");
    static final ResourceLocation OUTPUT_ARROW = texture("gui/container/output_arrow");
    static final ResourceLocation WORLD_GLOBE = texture("gui/world_globe");
    private static final ResourceLocation MOD_ICON =
            ResourceLocation.fromNamespaceAndPath("customloottables", "icon.png");

    private static ResourceLocation icon(String name) {
        return ResourceLocation.fromNamespaceAndPath("customloottables", "textures/gui/icons/" + name + ".png");
    }

    private static ResourceLocation texture(String path) {
        return ResourceLocation.fromNamespaceAndPath("customloottables", "textures/" + path + ".png");
    }

    static void draw(GuiGraphics context, ResourceLocation sprite, int x, int y, int width, int height) {
        context.blit(sprite, x, y, x + width, y + height, 0.0F, 1.0F, 0.0F, 1.0F);
    }

    static void drawWorldGlobe(GuiGraphics context, int x, int y, int width, int height) {
        context.blit(WORLD_GLOBE, x, y, x + width, y + height, 0.0F, 1.0F, 0.0F, 1.0F);
    }

    static void registerTextures(TextureManager textures) {
        List.of(ACCEPT, REJECT, ADD, EYE, SAVE, RESET, SETTINGS, SCROLLER_IDLE, SCROLLER_ACTIVE,
                SLOT, SLOT_SELECTED, OUTPUT, OUTPUT_SELECTED, OUTPUT_ARROW, WORLD_GLOBE, MOD_ICON)
                .forEach(id -> textures.registerAndLoad(id, new SimpleTexture(id)));
    }

    private CustomLootTableSprites() {}
}





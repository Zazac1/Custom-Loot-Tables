package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.util.ResourceLocation;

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

    private static ResourceLocation icon(String name) {
        return new ResourceLocation("customloottables", "textures/gui/icons/" + name + ".png");
    }

    private static ResourceLocation texture(String path) {
        return new ResourceLocation("customloottables", "textures/" + path + ".png");
    }

    static void draw(GuiGraphics context, ResourceLocation sprite, int x, int y, int width, int height) {
        context.blit(sprite, x, y, 0, 0, width, height, width, height);
    }

    static void drawWorldGlobe(GuiGraphics context, int x, int y, int width, int height) {
        context.blit(WORLD_GLOBE, x, y, width, height,
                0.0F, 0.0F, 251, 269, 251, 269);
    }

    private CustomLootTableSprites() {}
}

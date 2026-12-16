package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Shared sprites copied from Custom Recipes so every editor uses the same visual language. */
final class CustomLootTableSprites {
    static final Identifier ACCEPT = icon("accept");
    static final Identifier REJECT = icon("reject");
    static final Identifier ADD = icon("add");
    static final Identifier EYE = icon("eye");
    static final Identifier SAVE = icon("save");
    static final Identifier RESET = icon("reset");
    static final Identifier SETTINGS = icon("settings");
    static final Identifier SCROLLER_IDLE = icon("scroller_idle");
    static final Identifier SCROLLER_ACTIVE = icon("scroller_active");
    static final Identifier SLOT = texture("gui/container/slot");
    static final Identifier SLOT_SELECTED = texture("gui/container/slot_selected");
    static final Identifier OUTPUT = texture("gui/container/output");
    static final Identifier OUTPUT_SELECTED = texture("gui/container/output_selected");
    static final Identifier OUTPUT_ARROW = texture("gui/container/output_arrow");
    static final Identifier WORLD_GLOBE = texture("gui/world_globe");
    private static final Identifier MOD_ICON =
            Identifier.fromNamespaceAndPath("customloottables", "icon.png");

    private static Identifier icon(String name) {
        return Identifier.fromNamespaceAndPath("customloottables", "textures/gui/icons/" + name + ".png");
    }

    private static Identifier texture(String path) {
        return Identifier.fromNamespaceAndPath("customloottables", "textures/" + path + ".png");
    }

    static void draw(GuiGraphicsExtractor context, Identifier sprite, int x, int y, int width, int height) {
        context.blit(sprite, x, y, x + width, y + height, 0.0F, 1.0F, 0.0F, 1.0F);
    }

    static void drawWorldGlobe(GuiGraphicsExtractor context, int x, int y, int width, int height) {
        context.blit(WORLD_GLOBE, x, y, x + width, y + height, 0.0F, 1.0F, 0.0F, 1.0F);
    }

    static void registerTextures(TextureManager textures) {
        List.of(ACCEPT, REJECT, ADD, EYE, SAVE, RESET, SETTINGS, SCROLLER_IDLE, SCROLLER_ACTIVE,
                SLOT, SLOT_SELECTED, OUTPUT, OUTPUT_SELECTED, OUTPUT_ARROW, WORLD_GLOBE, MOD_ICON)
                .forEach(id -> textures.registerProvider(id, TextureProvider2d.INSTANCE));
    }

    private CustomLootTableSprites() {}
}


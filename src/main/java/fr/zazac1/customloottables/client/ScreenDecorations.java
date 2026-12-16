package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.mixin.client.ScreenRenderablesAccessor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Minecraft 26.4 render-only decorations; these never enter input or narration lists. */
public final class ScreenDecorations {
    public static void add(Screen screen, Renderer renderer) {
        ((ScreenRenderablesAccessor) screen).customloottables$getRenderables().add(graphics ->
                renderer.render(graphics, graphics.mouseX(), graphics.mouseY(),
                        graphics.deltaTracker().getGameTimeDeltaPartialTick(false)));
    }

    @FunctionalInterface
    public interface Renderer {
        void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta);
    }

    private ScreenDecorations() { }
}

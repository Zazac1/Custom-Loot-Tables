package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;

final class ScreenStyle {
    static final int TEXT = 0xFFFFFFFF;
    static final int MUTED = 0xFFAAAAAA;
    static final int GREEN = 0xFF55FF55;
    static final int RED = 0xFFFF5555;

    static void background(Screen screen, GuiGraphics context) {
        boolean titleScreen = net.minecraft.client.Minecraft.getInstance().level == null;
        context.fillGradient(0, 0, screen.width, screen.height,
                titleScreen ? 0xFF101010 : 0xC0101010, titleScreen ? 0xFF101010 : 0xD0101010);
    }

    static void panel(GuiGraphics context, int left, int top, int right, int bottom) {
        context.fill(left, top, right, bottom, 0xAA000000);
        context.renderOutline(left, top, right - left, bottom - top, 0xFF555555);
    }

    private ScreenStyle() {}
}

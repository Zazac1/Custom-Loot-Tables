package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphics;

final class ScreenStyle {
    static final int TEXT = 0xFFFFFFFF;
    static final int MUTED = 0xFFAAAAAA;
    static final int GREEN = 0xFF55FF55;
    static final int RED = 0xFFFF5555;

    static void panel(GuiGraphics context, int left, int top, int right, int bottom) {
        context.fill(left, top, right, bottom, 0x99141A20);
        context .renderOutline(left, top, right - left, bottom - top, 0xFF40506A);
    }

    private ScreenStyle() {}
}







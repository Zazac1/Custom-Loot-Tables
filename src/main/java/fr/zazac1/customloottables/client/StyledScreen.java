package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Matches Custom Recipes' background policy for editor and modal screens. */
abstract class StyledScreen extends Screen {
    protected int backgroundMouseX;
    protected int backgroundMouseY;

    protected StyledScreen(Component title) {
        super(title);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        backgroundMouseX = mouseX;
        backgroundMouseY = mouseY;
        renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
    }

    /** Compatibility overload used by the 1.2.3 screens (introduced upstream after 1.20.1). */
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
    }

    @Override
    public void renderBackground(GuiGraphics context) {
        if (usesVanillaBackground()) super.renderBackground(context);
        else ScreenStyle.background(this, context);
    }

    /** World/settings screens keep Minecraft's blur; editors draw one dark layer. */
    protected boolean usesVanillaBackground() { return false; }

    protected void clearAndInit() {
        clearWidgets();
        init();
    }

    protected void drawWrappedTooltip(GuiGraphics context, List<? extends Component> lines,
                                      int mouseX, int mouseY) {
        context.renderComponentTooltip(font, new java.util.ArrayList<>(lines), mouseX, mouseY);
    }

    protected void drawProgressiveItemTooltip(GuiGraphics context, List<? extends Component> lines,
                                              int mouseX, int mouseY) {
        drawWrappedTooltip(context, lines, mouseX, mouseY);
    }

    /** Yarn-era screens use close(); 1.20.1 invokes onClose(). */
    public void close() {
        super.onClose();
    }

    @Override
    public void onClose() {
        close();
    }
}


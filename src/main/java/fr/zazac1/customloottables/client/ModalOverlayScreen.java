package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Reusable modal shell that renders its parent inertly and never forwards input to it. */
abstract class ModalOverlayScreen extends Screen {
    private static final int INERT_POINTER = -10_000;
    protected final Screen parentScreen;
    private final int desiredPanelWidth;
    private final int panelHeight;
    private final int borderColor;

    protected ModalOverlayScreen(Screen parentScreen, Component title,
                                 int desiredPanelWidth, int panelHeight, int borderColor) {
        super(title);
        this.parentScreen = parentScreen;
        this.desiredPanelWidth = desiredPanelWidth;
        this.panelHeight = panelHeight;
        this.borderColor = borderColor;
    }

    protected final int panelWidth() { return Math.max(1, Math.min(desiredPanelWidth, width - 20)); }
    protected final int panelHeight() { return panelHeight; }
    protected final int panelX() { return width / 2 - panelWidth() / 2; }
    protected final int panelY() { return height / 2 - panelHeight / 2; }

    @Override
    public final void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderParentInertly(context, delta);
        context.nextStratum();
        super.renderBackground(context, INERT_POINTER, INERT_POINTER, delta);
        context.fill(0, 0, width, height, 0x98000000);
        context.fill(panelX(), panelY(), panelX() + panelWidth(), panelY() + panelHeight(), 0xF0181B1E);
        context.renderOutline(panelX(), panelY(), panelWidth(), panelHeight(), borderColor);
        renderPanelDecorations(context, panelX(), panelY(), panelWidth(), panelHeight());
        super.render(context, mouseX, mouseY, delta);
        renderModalText(context, panelX(), panelY(), panelWidth(), panelHeight());
    }

    void renderParentInertly(GuiGraphics context, float delta) {
        GuiEventListener focused = parentScreen.getFocused();
        boolean dragging = parentScreen.isDragging();
        try {
            parentScreen.setFocused(null);
            parentScreen.setDragging(false);
            parentScreen.render(context, INERT_POINTER, INERT_POINTER, delta);
        } finally {
            parentScreen.setDragging(dragging);
            parentScreen.setFocused(focused);
        }
    }

    protected void renderPanelDecorations(GuiGraphics context, int x, int y, int width, int height) {}
    protected abstract void renderModalText(GuiGraphics context, int x, int y, int width, int height);

    protected void cancelModal() { minecraft.setScreen(parentScreen); }

    @Override
    public final boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            cancelModal();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public final void onClose() { cancelModal(); }

    @Override
    public final void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        // render() controls parent, blur, dimming and modal strata in a fixed order.
    }

    @Override public final boolean isPauseScreen() { return true; }
}

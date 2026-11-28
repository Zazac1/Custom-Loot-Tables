package fr.zazac1.customloottables.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Shared confirmation shell that displays its parent without leaving it interactive. */
abstract class ModalScreen extends Screen {
    static final int OFFSCREEN_MOUSE = -1_000_000;
    protected final Screen returnScreen;

    protected ModalScreen(Component title, Screen returnScreen) {
        super(title);
        this.returnScreen = returnScreen;
    }

    @Override
    public final void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderParentWithoutInteraction(context, delta);
        super.renderBackground(context, OFFSCREEN_MOUSE, OFFSCREEN_MOUSE, delta);
        context.fill(0, 0, width, height, 0x98000000);
        renderModalBackground(context);
        super.render(context, mouseX, mouseY, delta);
        renderModalForeground(context);
    }

    /** Draw the modal panel below its buttons. */
    protected abstract void renderModalBackground(GuiGraphics context);

    /** Draw the modal text above its buttons. */
    protected abstract void renderModalForeground(GuiGraphics context);

    void renderParentWithoutInteraction(GuiGraphics context, float delta) {
        GuiEventListener previousFocus = returnScreen.getFocused();
        boolean previousDragging = returnScreen.isDragging();
        List<WidgetState> widgetStates = new ArrayList<>();
        for (GuiEventListener child : returnScreen.children()) {
            if (child instanceof AbstractWidget widget) {
                widgetStates.add(new WidgetState(widget, widget.active));
                widget.active = false;
            }
        }
        returnScreen.setFocused(null);
        returnScreen.setDragging(false);
        try {
            returnScreen.render(context, OFFSCREEN_MOUSE, OFFSCREEN_MOUSE, delta);
        } finally {
            for (WidgetState state : widgetStates) state.widget().active = state.active();
            returnScreen.setDragging(previousDragging);
            returnScreen.setFocused(previousFocus);
        }
    }

    protected void cancelModal() {
        minecraft.setScreen(returnScreen);
    }

    @Override
    public final void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        // render() fixes the parent, blur, dim layer and modal order.
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        super.mouseReleased(mouseX, mouseY, button);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            cancelModal();
            return true;
        }
        super.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        super.keyReleased(keyCode, scanCode, modifiers);
        return true;
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        super.charTyped(character, modifiers);
        return true;
    }

    @Override public final void onClose() { cancelModal(); }
    @Override public final boolean isPauseScreen() { return true; }

    private record WidgetState(AbstractWidget widget, boolean active) {}
}



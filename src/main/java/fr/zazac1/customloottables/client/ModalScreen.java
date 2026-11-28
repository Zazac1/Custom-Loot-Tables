package fr.zazac1.customloottables.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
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

    /** Constructor used by headless regression screens. */
    ModalScreen(Component title, Screen returnScreen, Minecraft minecraft, Font font) {
        super(minecraft, font, title);
        this.returnScreen = returnScreen;
    }

    @Override
    public final void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderParentWithoutInteraction(context, delta);
        context.nextStratum();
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
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        super.mouseClicked(event, doubled);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        super.mouseReleased(event);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        super.mouseDragged(event, deltaX, deltaY);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            cancelModal();
            return true;
        }
        super.keyPressed(event);
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        super.keyReleased(event);
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        super.charTyped(event);
        return true;
    }

    @Override public final void onClose() { cancelModal(); }
    @Override public final boolean isPauseScreen() { return true; }

    private record WidgetState(AbstractWidget widget, boolean active) {}
}


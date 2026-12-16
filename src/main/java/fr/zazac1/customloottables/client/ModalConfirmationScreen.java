package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.List;

/**
 * Reusable strict modal shell: the parent is display-only and every input event
 * is captured by this screen instead of leaking to the editor behind it.
 */
abstract class ModalConfirmationScreen extends Screen {
    private static final int INERT_MOUSE = -10_000;
    protected final Screen returnScreen;

    protected ModalConfirmationScreen(Component title, Screen returnScreen) {
        super(Minecraft.getInstance(), Minecraft.getInstance() == null ? null : Minecraft.getInstance().font, title);
        this.returnScreen = returnScreen;
    }

    /** Draws the parent without hover, tooltips or active controls, restoring all state afterwards. */
    protected final void renderInertParent(GuiGraphicsExtractor context, float delta) {
        renderInert(returnScreen.children(),
                (mouseX, mouseY) -> context.extractWithoutMouse(() -> returnScreen.extractRenderState(context)));
    }

    static void renderInert(Iterable<? extends GuiEventListener> elements, InertRenderer renderer) {
        withWidgetsDisabled(elements, () -> renderer.render(INERT_MOUSE, INERT_MOUSE));
    }

    static void withWidgetsDisabled(Iterable<? extends GuiEventListener> elements, Runnable action) {
        List<WidgetState> states = new ArrayList<>();
        for (GuiEventListener element : elements) {
            if (element instanceof AbstractWidget widget) {
                states.add(new WidgetState(widget, widget.active));
                widget.active = false;
            }
        }
        try {
            action.run();
        } finally {
            for (WidgetState state : states) state.widget().active = state.active();
        }
    }

    protected void cancelModal() {
        minecraft.gui.setScreen(returnScreen);
    }

    static boolean isCancelKey(int keyCode) {
        return keyCode == InputConstants.KEY_ESCAPE;
    }

    @Override
    public final boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        super.mouseClicked(event, doubleClick);
        return true;
    }

    @Override
    public final boolean mouseReleased(MouseButtonEvent event) {
        super.mouseReleased(event);
        return true;
    }

    @Override
    public final boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        super.mouseDragged(event, deltaX, deltaY);
        return true;
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        return true;
    }

    @Override
    public final boolean keyPressed(KeyEvent event) {
        if (isCancelKey(event.key())) cancelModal();
        else super.keyPressed(event);
        return true;
    }

    @Override
    public final boolean keyReleased(KeyEvent event) {
        super.keyReleased(event);
        return true;
    }

    @Override
    public final boolean charTyped(CharacterEvent event) {
        super.charTyped(event);
        return true;
    }

    @Override
    public final void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY);
    }

    @Override public final void onClose() { cancelModal(); }
    @Override public final boolean isPauseScreen() { return true; }

    private record WidgetState(AbstractWidget widget, boolean active) { }

    @FunctionalInterface
    interface InertRenderer {
        void render(int mouseX, int mouseY);
    }
}


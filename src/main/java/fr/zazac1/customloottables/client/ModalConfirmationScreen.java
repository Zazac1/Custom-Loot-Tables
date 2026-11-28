package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.IGuiEventListener;
import net.minecraft.client.gui.screen.Screen;
import fr.zazac1.customloottables.client.compat.LegacyScreen;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.util.text.ITextComponent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Reusable strict modal shell: the parent is display-only and every input event
 * is captured by this screen instead of leaking to the editor behind it.
 */
abstract class ModalConfirmationScreen extends LegacyScreen {
    private static final int INERT_MOUSE = -10_000;
    protected final Screen returnScreen;

    protected ModalConfirmationScreen(ITextComponent title, Screen returnScreen) {
        super(title);
        this.returnScreen = returnScreen;
    }

    /** Draws the parent without hover, tooltips or active controls, restoring all state afterwards. */
    protected final void renderInertParent(GuiGraphics context, float delta) {
        renderInert(returnScreen.children(),
                (mouseX, mouseY) -> returnScreen.render(context.pose(), mouseX, mouseY, delta));
    }

    static void renderInert(Iterable<? extends IGuiEventListener> elements, InertRenderer renderer) {
        withWidgetsDisabled(elements, () -> renderer.render(INERT_MOUSE, INERT_MOUSE));
    }

    static void withWidgetsDisabled(Iterable<? extends IGuiEventListener> elements, Runnable action) {
        List<WidgetState> states = new ArrayList<>();
        for (IGuiEventListener element : elements) {
            if (element instanceof Widget widget) {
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
        minecraft.setScreen(returnScreen);
    }

    static boolean isCancelKey(int keyCode) {
        return keyCode == GLFW.GLFW_KEY_ESCAPE;
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        return true;
    }

    @Override
    public final boolean mouseReleased(double mouseX, double mouseY, int button) {
        super.mouseReleased(mouseX, mouseY, button);
        return true;
    }

    @Override
    public final boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        return true;
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        super.mouseScrolled(mouseX, mouseY, amount);
        return true;
    }

    @Override
    public final boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (isCancelKey(keyCode)) cancelModal();
        else super.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    @Override
    public final boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        super.keyReleased(keyCode, scanCode, modifiers);
        return true;
    }

    @Override
    public final boolean charTyped(char codePoint, int modifiers) {
        super.charTyped(codePoint, modifiers);
        return true;
    }

    @Override
    public final void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY);
    }

    @Override public final void onClose() { cancelModal(); }
    @Override public final boolean isPauseScreen() { return true; }

    @com.github.bsideup.jabel.Desugar
    private record WidgetState(Widget widget, boolean active) { }

    @FunctionalInterface
    interface InertRenderer {
        void render(int mouseX, int mouseY);
    }
}

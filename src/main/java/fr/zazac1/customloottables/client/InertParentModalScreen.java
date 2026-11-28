package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.client.gui.IGuiEventListener;
import net.minecraft.client.gui.screen.Screen;
import fr.zazac1.customloottables.client.compat.LegacyScreen;
import net.minecraft.util.text.ITextComponent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Reusable modal base that can display a parent screen without leaving it interactive. */
abstract class InertParentModalScreen extends LegacyScreen {
    protected final Screen parentScreen;

    InertParentModalScreen(ITextComponent title, Screen parentScreen) {
        super(title);
        this.parentScreen = parentScreen;
    }

    protected final void renderInertParent(GuiGraphics context, float delta) {
        withInertParent(parentScreen,
                () -> parentScreen.render(context.pose(), -1_000_000, -1_000_000, delta));
    }

    static void withInertParent(Screen parent, Runnable action) {
        IGuiEventListener previousFocus = parent.getFocused();
        List<WidgetVisibility> visibility = new ArrayList<>();
        for (IGuiEventListener child : parent.children()) {
            if (child instanceof Widget widget) {
                visibility.add(new WidgetVisibility(widget, widget.visible));
                widget.visible = false;
            }
        }
        parent.setFocused(null);
        try {
            action.run();
        } finally {
            for (WidgetVisibility state : visibility) state.widget().visible = state.visible();
            parent.setFocused(previousFocus);
        }
    }

    @com.github.bsideup.jabel.Desugar
    private record WidgetVisibility(Widget widget, boolean visible) {}

    protected abstract void cancelModal();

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
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        super.mouseScrolled(mouseX, mouseY, amount);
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
    public boolean charTyped(char codePoint, int modifiers) {
        super.charTyped(codePoint, modifiers);
        return true;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY);
    }

    @Override public void onClose() { cancelModal(); }
    @Override public boolean isPauseScreen() { return true; }
}

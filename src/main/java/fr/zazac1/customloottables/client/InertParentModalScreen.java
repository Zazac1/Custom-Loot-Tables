package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.LegacyScreen;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.IGuiEventListener;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.util.text.ITextComponent;
import org.lwjgl.glfw.GLFW;

/** Shared confirmation base that renders its parent as a completely inert backdrop. */
abstract class InertParentModalScreen extends LegacyScreen {
    private static final int INERT_MOUSE = -1_000_000;
    protected final Screen parentScreen;

    InertParentModalScreen(ITextComponent title, Screen parentScreen) {
        super(title);
        this.parentScreen = parentScreen;
    }

    protected final void renderInertParent(GuiGraphics context, float delta) {
        withInertParent(parentScreen,
                () -> parentScreen.render(context.pose(), INERT_MOUSE, INERT_MOUSE, delta));
    }

    /** Package-visible for regression testing and future confirmation dialogs. */
    static void withInertParent(Screen parent, Runnable action) {
        IGuiEventListener previousFocus = parent.getFocused();
        List<WidgetState> widgetStates = new ArrayList<>();
        for (IGuiEventListener child : parent.children()) {
            if (child instanceof Widget) {
                Widget widget = (Widget) child;
                boolean focused = widget.isFocused();
                widgetStates.add(new WidgetState(widget, widget.active, widget.visible, focused));
                if (focused) widget.changeFocus(false);
                widget.active = false;
                widget.visible = false;
            }
        }
        parent.setFocused(null);
        try {
            action.run();
        } finally {
            for (WidgetState state : widgetStates) {
                state.widget.active = state.active;
                state.widget.visible = state.visible;
                if (state.focused && !state.widget.isFocused()) state.widget.changeFocus(true);
            }
            parent.setFocused(previousFocus);
        }
    }

    protected abstract void cancelModal();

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
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) cancelModal();
        else super.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    @Override
    public final boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        super.keyReleased(keyCode, scanCode, modifiers);
        return true;
    }

    @Override
    public final boolean charTyped(char character, int modifiers) {
        super.charTyped(character, modifiers);
        return true;
    }

    @Override
    public final void onClose() {
        cancelModal();
    }

    public boolean isIngameMenuScreen() {
        return true;
    }

    private static final class WidgetState {
        final Widget widget;
        final boolean active;
        final boolean visible;
        final boolean focused;

        WidgetState(Widget widget, boolean active, boolean visible, boolean focused) {
            this.widget = widget;
            this.active = active;
            this.visible = visible;
            this.focused = focused;
        }
    }
}

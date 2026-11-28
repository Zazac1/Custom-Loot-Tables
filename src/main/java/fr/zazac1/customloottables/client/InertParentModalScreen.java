package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.LegacyScreen;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Shared confirmation base that renders its parent as a completely inert backdrop. */
abstract class InertParentModalScreen extends LegacyScreen {
    private static final int INERT_MOUSE = -1_000_000;
    protected final Screen parentScreen;

    InertParentModalScreen(Component title, Screen parentScreen) {
        super(title);
        this.parentScreen = parentScreen;
    }

    protected final void renderInertParent(GuiGraphics context, float delta) {
        withInertParent(parentScreen,
                () -> parentScreen.render(context.pose(), INERT_MOUSE, INERT_MOUSE, delta));
    }

    /** Package-visible for regression testing and future confirmation dialogs. */
    static void withInertParent(Screen parent, Runnable action) {
        GuiEventListener previousFocus = parent.getFocused();
        boolean previousDragging = parent.isDragging();
        List<WidgetState> widgetStates = new ArrayList<>();
        for (GuiEventListener child : parent.children()) {
            if (child instanceof AbstractWidget widget) {
                widgetStates.add(new WidgetState(widget, widget.active));
                widget.active = false;
            }
        }
        runRestoring(() -> {
            parent.setFocused(null);
            parent.setDragging(false);
        }, action, () -> {
            for (WidgetState state : widgetStates) state.widget.active = state.active;
            parent.setDragging(previousDragging);
            parent.setFocused(previousFocus);
        });
    }

    static void runRestoring(Runnable prepare, Runnable action, Runnable restore) {
        prepare.run();
        try {
            action.run();
        } finally {
            restore.run();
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

    @Override public final void onClose() { cancelModal(); }
    @Override public final boolean isPauseScreen() { return true; }

    private static final class WidgetState {
        final AbstractWidget widget;
        final boolean active;

        WidgetState(AbstractWidget widget, boolean active) {
            this.widget = widget;
            this.active = active;
        }
    }
}

package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ModalConfirmationScreenTest {
    @Test
    void escapeIsTheOnlyCancelKey() {
        assertTrue(ModalConfirmationScreen.isCancelKey(GLFW.GLFW_KEY_ESCAPE));
        assertFalse(ModalConfirmationScreen.isCancelKey(GLFW.GLFW_KEY_ENTER));
        assertFalse(ModalConfirmationScreen.isCancelKey(GLFW.GLFW_KEY_SPACE));
    }

    @Test
    void modalConsumesEveryInputCategoryWithoutCallingTheParent() {
        CountingScreen parent = new CountingScreen();
        CountingModal modal = new CountingModal(parent);

        assertTrue(modal.mouseClicked(20, 20, 0));
        assertTrue(modal.mouseReleased(20, 20, 0));
        assertTrue(modal.mouseDragged(20, 20, 0, 3, 4));
        assertTrue(modal.mouseScrolled(20, 20, 0, 1));
        assertTrue(modal.keyPressed(GLFW.GLFW_KEY_A, 0, 0));
        assertTrue(modal.keyReleased(GLFW.GLFW_KEY_A, 0, 0));
        assertTrue(modal.charTyped('a', 0));

        assertEquals(0, parent.events);
        assertEquals(0, modal.cancels);
        assertTrue(modal.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        assertEquals(1, modal.cancels);
        assertEquals(0, parent.events);
    }

    @Test
    void parentWidgetStateIsRestoredEvenWhenRenderingFails() {
        ButtonWidget enabled = ButtonWidget.builder(Text.empty(), button -> { }).build();
        ButtonWidget disabled = ButtonWidget.builder(Text.empty(), button -> { }).build();
        disabled.active = false;

        assertThrows(IllegalStateException.class, () -> ModalConfirmationScreen.withWidgetsDisabled(
                java.util.List.of(enabled, disabled), () -> {
                    assertFalse(enabled.active);
                    assertFalse(disabled.active);
                    throw new IllegalStateException("render failure");
                }));

        assertTrue(enabled.active);
        assertFalse(disabled.active);
    }

    @Test
    void parentRenderCannotSeeTheRealHoverPositionOrExposeATooltip() {
        ButtonWidget typeButton = ButtonWidget.builder(Text.literal("Type"), button -> { })
                .dimensions(20, 20, 80, 20).build();
        int[] renderedMouse = { 40, 30 };

        ModalConfirmationScreen.renderInert(java.util.List.of(typeButton), (mouseX, mouseY) -> {
            renderedMouse[0] = mouseX;
            renderedMouse[1] = mouseY;
            assertFalse(typeButton.active, "parent controls must be inert while they render");
            assertFalse(typeButton.isMouseOver(mouseX, mouseY),
                    "neutral coordinates must prevent parent hover and tooltip eligibility");
        });

        assertTrue(renderedMouse[0] < 0);
        assertTrue(renderedMouse[1] < 0);
        assertTrue(typeButton.active, "the parent state must be restored after the modal frame");
    }

    private static final class CountingModal extends ModalConfirmationScreen {
        private int cancels;

        private CountingModal(Screen parent) {
            super(Text.empty(), parent);
        }

        @Override protected void cancelModal() { cancels++; }
    }

    private static final class CountingScreen extends Screen {
        private int events;

        private CountingScreen() { super(Text.empty()); }
        @Override public boolean mouseClicked(double x, double y, int button) { events++; return true; }
        @Override public boolean mouseReleased(double x, double y, int button) { events++; return true; }
        @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { events++; return true; }
        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) { events++; return true; }
        @Override public boolean keyPressed(int key, int scan, int modifiers) { events++; return true; }
        @Override public boolean keyReleased(int key, int scan, int modifiers) { events++; return true; }
        @Override public boolean charTyped(char chr, int modifiers) { events++; return true; }
        @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) { }
    }
}

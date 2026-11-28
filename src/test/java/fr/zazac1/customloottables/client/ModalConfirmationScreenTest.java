package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.mojang.blaze3d.matrix.MatrixStack;
import net.minecraft.client.gui.screen.Screen;
import fr.zazac1.customloottables.client.compat.Button;
import net.minecraft.util.text.ITextComponent;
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
        assertTrue(modal.mouseScrolled(20, 20, 1));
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
        Button enabled = Button.builder(new net.minecraft.util.text.StringTextComponent(""), button -> { }).build();
        Button disabled = Button.builder(new net.minecraft.util.text.StringTextComponent(""), button -> { }).build();
        disabled.active = false;

        assertThrows(IllegalStateException.class, () -> ModalConfirmationScreen.withWidgetsDisabled(
                Java8.list(enabled, disabled), () -> {
                    assertFalse(enabled.active);
                    assertFalse(disabled.active);
                    throw new IllegalStateException("render failure");
                }));

        assertTrue(enabled.active);
        assertFalse(disabled.active);
    }

    @Test
    void parentRenderCannotSeeTheRealHoverPositionOrExposeATooltip() {
        Button typeButton = Button.builder(new net.minecraft.util.text.StringTextComponent("Type"), button -> { })
                .bounds(20, 20, 80, 20).build();
        int[] renderedMouse = { 40, 30 };

        ModalConfirmationScreen.renderInert(Java8.list(typeButton), (mouseX, mouseY) -> {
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
            super(new net.minecraft.util.text.StringTextComponent(""), parent);
        }

        @Override protected void cancelModal() { cancels++; }
    }

    private static final class CountingScreen extends Screen {
        private int events;

        private CountingScreen() { super(new net.minecraft.util.text.StringTextComponent("")); }
        @Override public boolean mouseClicked(double x, double y, int button) { events++; return true; }
        @Override public boolean mouseReleased(double x, double y, int button) { events++; return true; }
        @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { events++; return true; }
        @Override public boolean mouseScrolled(double x, double y, double vertical) { events++; return true; }
        @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) { events++; return true; }
        @Override public boolean keyReleased(int keyCode, int scanCode, int modifiers) { events++; return true; }
        @Override public boolean charTyped(char codePoint, int modifiers) { events++; return true; }
        @Override public void render(MatrixStack context, int mouseX, int mouseY, float delta) { }
    }
}

package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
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

        MouseButtonEvent mouse = new MouseButtonEvent(20, 20, new MouseButtonInfo(0, 0));
        assertTrue(modal.mouseClicked(mouse, false));
        assertTrue(modal.mouseReleased(mouse));
        assertTrue(modal.mouseDragged(mouse, 3, 4));
        assertTrue(modal.mouseScrolled(20, 20, 0, 1));
        assertTrue(modal.keyPressed(new KeyEvent(GLFW.GLFW_KEY_A, 0, 0)));
        assertTrue(modal.keyReleased(new KeyEvent(GLFW.GLFW_KEY_A, 0, 0)));
        assertTrue(modal.charTyped(new CharacterEvent('a')));

        assertEquals(0, parent.events);
        assertEquals(0, modal.cancels);
        assertTrue(modal.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0)));
        assertEquals(1, modal.cancels);
        assertEquals(0, parent.events);
    }

    @Test
    void parentWidgetStateIsRestoredEvenWhenRenderingFails() {
        Button enabled = Button.builder(Component.empty(), button -> { }).build();
        Button disabled = Button.builder(Component.empty(), button -> { }).build();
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
        Button typeButton = Button.builder(Component.literal("Type"), button -> { })
                .bounds(20, 20, 80, 20).build();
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
            super(Component.empty(), parent);
        }

        @Override protected void cancelModal() { cancels++; }
    }

    private static final class CountingScreen extends Screen {
        private int events;

        private CountingScreen() { super(null, null, Component.empty()); }
        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) { events++; return true; }
        @Override public boolean mouseReleased(MouseButtonEvent event) { events++; return true; }
        @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) { events++; return true; }
        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) { events++; return true; }
        @Override public boolean keyPressed(KeyEvent event) { events++; return true; }
        @Override public boolean keyReleased(KeyEvent event) { events++; return true; }
        @Override public boolean charTyped(CharacterEvent event) { events++; return true; }
        @Override public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) { }
    }
}



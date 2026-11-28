package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.LegacyScreen;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class InertParentModalScreenTest {
    @Test
    void parentWidgetsAndFocusAreRestoredEvenWhenRenderingFails() {
        TestParent parent = new TestParent();
        Button button = parent.attachButton();
        button.changeFocus(true);
        parent.setFocused(button);

        assertThrows(IllegalStateException.class, () -> InertParentModalScreen.withInertParent(parent, () -> {
            assertFalse(button.active);
            assertFalse(button.visible);
            assertFalse(button.isFocused());
            assertEquals(null, parent.getFocused());
            throw new IllegalStateException("render failed");
        }));

        assertTrue(button.active);
        assertTrue(button.visible);
        assertTrue(button.isFocused());
        assertSame(button, parent.getFocused());
    }

    @Test
    void modalConsumesInputAndEscapeCancels() {
        TestParent parent = new TestParent();
        TestModal modal = new TestModal(parent);

        assertTrue(modal.mouseClicked(4, 4, 0));
        assertTrue(modal.mouseReleased(4, 4, 0));
        assertTrue(modal.mouseDragged(4, 4, 0, 1, 1));
        assertTrue(modal.mouseScrolled(4, 4, 1));
        assertTrue(modal.keyReleased(GLFW.GLFW_KEY_A, 0, 0));
        assertTrue(modal.charTyped('a', 0));
        assertTrue(modal.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        assertEquals(1, modal.cancels);
    }

    private static final class TestParent extends LegacyScreen {
        TestParent() {
            super(new net.minecraft.util.text.StringTextComponent("parent"));
        }

        Button attachButton() {
            return addRenderableWidget(Button.builder(new net.minecraft.util.text.StringTextComponent("button"), ignored -> {})
                    .bounds(0, 0, 20, 20).build());
        }
    }

    private static final class TestModal extends InertParentModalScreen {
        int cancels;

        TestModal(TestParent parent) {
            super(new net.minecraft.util.text.StringTextComponent("modal"), parent);
        }

        @Override protected void cancelModal() { cancels++; }

        @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {}
    }
}

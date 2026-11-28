package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.client.compat.Button;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class InertParentModalScreenTest {
    @Test
    void inertParentRenderingRestoresVisibilityAndFocusEvenAfterFailure() {
        TestParent parent = new TestParent();
        Button visible = parent.attach(true);
        Button alreadyHidden = parent.attach(false);
        parent.setFocused(visible);

        assertThrows(IllegalStateException.class, () -> InertParentModalScreen.withInertParent(parent, () -> {
            assertFalse(visible.visible);
            assertFalse(alreadyHidden.visible);
            assertNull(parent.getFocused());
            throw new IllegalStateException("render failed");
        }));

        assertTrue(visible.visible);
        assertFalse(alreadyHidden.visible);
        assertSame(visible, parent.getFocused());
    }

    @Test
    void modalConsumesEveryInputAndEscapeUsesCancel() {
        AtomicInteger cancels = new AtomicInteger();
        TestModal modal = new TestModal(new TestParent(), cancels::incrementAndGet);

        assertTrue(modal.mouseClicked(-50, -50, 0));
        assertTrue(modal.mouseReleased(-50, -50, 0));
        assertTrue(modal.mouseDragged(-50, -50, 0, 3, 4));
        assertTrue(modal.mouseScrolled(-50, -50, 1));
        assertTrue(modal.keyPressed(GLFW.GLFW_KEY_A, 0, 0));
        assertTrue(modal.keyReleased(GLFW.GLFW_KEY_A, 0, 0));
        assertTrue(modal.charTyped('a', 0));
        assertTrue(modal.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        assertEquals(1, cancels.get());
    }

    private static final class TestParent extends Screen {
        TestParent() { super(new net.minecraft.util.text.StringTextComponent("")); }

        Button attach(boolean visible) {
            Button button = Button.builder(new net.minecraft.util.text.StringTextComponent("parent"), ignored -> {})
                    .bounds(0, 0, 20, 20).build();
            button.visible = visible;
            return addButton(button);
        }
    }

    private static final class TestModal extends InertParentModalScreen {
        private final Runnable cancel;

        TestModal(Screen parent, Runnable cancel) {
            super(new net.minecraft.util.text.StringTextComponent("modal"), parent);
            this.cancel = cancel;
        }

        @Override protected void cancelModal() { cancel.run(); }
    }
}

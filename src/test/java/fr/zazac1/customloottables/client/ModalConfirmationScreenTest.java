package fr.zazac1.customloottables.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

final class ModalConfirmationScreenTest {
    @Test
    void escapeIsTheOnlyCancelKey() {
        assertTrue(ModalConfirmationScreen.isCancelKey(InputConstants.KEY_ESCAPE));
        assertFalse(ModalConfirmationScreen.isCancelKey(InputConstants.KEY_RETURN));
        assertFalse(ModalConfirmationScreen.isCancelKey(InputConstants.KEY_SPACE));
    }

    @Test
    void parentWidgetStateIsRestoredEvenWhenRenderingFails() {
        Button enabled = Button.builder(Component.empty(), button -> { }).build();
        Button disabled = Button.builder(Component.empty(), button -> { }).build();
        disabled.active = false;

        assertThrows(IllegalStateException.class, () -> ModalConfirmationScreen.withWidgetsDisabled(
                List.of(enabled, disabled), () -> {
                    assertFalse(enabled.active);
                    assertFalse(disabled.active);
                    throw new IllegalStateException("render failure");
                }));

        assertTrue(enabled.active);
        assertFalse(disabled.active);
    }

    @Test
    void inertParentRenderCannotSeeTheRealHoverPosition() {
        Button typeButton = Button.builder(Component.literal("Type"), button -> { })
                .bounds(20, 20, 80, 20).build();
        int[] renderedMouse = {40, 30};

        ModalConfirmationScreen.renderInert(List.of(typeButton), (mouseX, mouseY) -> {
            renderedMouse[0] = mouseX;
            renderedMouse[1] = mouseY;
            assertFalse(typeButton.active);
            assertFalse(typeButton.isMouseOver(mouseX, mouseY));
        });

        assertTrue(renderedMouse[0] < 0);
        assertTrue(renderedMouse[1] < 0);
        assertTrue(typeButton.active);
    }
}


package fr.zazac1.customloottables.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class InertParentModalScreenTest {
    @Test
    void parentStateIsRestoredEvenWhenRenderingFails() {
        boolean[] active = {true};
        boolean[] focused = {true};
        boolean[] dragging = {true};

        assertThrows(IllegalStateException.class, () -> InertParentModalScreen.runRestoring(() -> {
            active[0] = false;
            focused[0] = false;
            dragging[0] = false;
        }, () -> {
            assertFalse(active[0]);
            assertFalse(focused[0]);
            assertFalse(dragging[0]);
            throw new IllegalStateException("render failed");
        }, () -> {
            active[0] = true;
            focused[0] = true;
            dragging[0] = true;
        }));

        assertTrue(active[0]);
        assertTrue(focused[0]);
        assertTrue(dragging[0]);
    }
}

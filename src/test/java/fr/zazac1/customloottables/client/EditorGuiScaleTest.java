package fr.zazac1.customloottables.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EditorGuiScaleTest {
    @Test void preservesPreferredScaleWhenTheCompleteEditorFits() {
        assertEquals(3, ClientInit.automaticEditorGuiScale(1920, 1080));
        assertEquals(3, ClientInit.automaticEditorGuiScale(3840, 2160));
    }
    @Test void reservesClickableGridSpaceInRestoredWindows() {
        assertEquals(2, ClientInit.automaticEditorGuiScale(1280, 720));
        assertEquals(1, ClientInit.automaticEditorGuiScale(854, 480));
        assertEquals(1, ClientInit.automaticEditorGuiScale(640, 480));
        for (int w = 520; w <= 3840; w += 37) {
            for (int h = 360; h <= 2160; h += 29) {
                int scale = ClientInit.automaticEditorGuiScale(w, h);
                assertTrue(scale >= 1 && scale <= 3);
                assertTrue(w / scale >= 520, "Editor columns must remain accessible");
                assertTrue(h / scale >= 360, "Entry controls must not cover the grid");
            }
        }
    }
    @Test void tinyOrMinimizedWindowsNeverProduceAZeroScale() {
        assertEquals(1, ClientInit.automaticEditorGuiScale(0, 0));
        assertEquals(1, ClientInit.automaticEditorGuiScale(320, 240));
    }
}

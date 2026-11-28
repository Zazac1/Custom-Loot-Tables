package fr.zazac1.customloottables.client;

import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

final class LootNumberProviderEditorTest {
    private static final String UNIFORM = "{\"type\":\"minecraft:uniform\",\"min\":4,\"max\":10}";
    @Test void displaysAndParsesUniformRollRanges() {
        assertEquals("4\u201310", LootNumberProviderEditor.display(UNIFORM, 1));
        LootNumberProviderEditor.Parsed parsed = LootNumberProviderEditor.parse("4-10", true, 0, 64);
        assertTrue(parsed.valid()); assertEquals(4.0D, parsed.min()); assertEquals(10.0D, parsed.max()); assertTrue(parsed.json().contains("minecraft:uniform"));
    }
    @Test void rejectsInvalidRanges() {
        assertFalse(LootNumberProviderEditor.parse("10-4", true, 0, 64).valid());
        assertFalse(LootNumberProviderEditor.parse("1.5-4", true, 0, 64).valid());
        assertFalse(LootNumberProviderEditor.parse("1-65", true, 0, 64).valid());
    }
    @Test void previewSamplesInsideRange() {
        Random random = new Random(42L); Set<Integer> observed = new HashSet<>();
        for (int i = 0; i < 100; i++) { int rolls = LootNumberProviderEditor.sampleRolls(UNIFORM, 1, random); assertTrue(rolls >= 4 && rolls <= 10); observed.add(rolls); }
        assertTrue(observed.size() > 1);
    }
}

package fr.zazac1.customloottables.client;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class LootConditionDescriptionsTest {
    @Test void describesLocationAndLogicalConditions() {
        assertTrue(LootConditionDescriptions.summary(new JsonParser().parse("{\"condition\":\"minecraft:location_check\",\"predicate\":{\"dimension\":\"minecraft:the_nether\"}}").getAsJsonObject()).contains("the_nether"));
        assertTrue(LootConditionDescriptions.summary(new JsonParser().parse("{\"condition\":\"minecraft:inverted\",\"term\":{\"condition\":\"minecraft:killed_by_player\"}}").getAsJsonObject()).contains("NOT"));
    }
    @Test void preservesUnknownAndModdedJson() {
        assertEquals(2, LootConditionDescriptions.describe("[{\"condition\":\"example:custom\",\"value\":4}]").size());
    }
}

package fr.zazac1.customloottables;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Protects the 26.3 split integer/float number-provider JSON bridge. */
final class LootTableInjector26_3Test {
    @Test
    void materializedPoolKeepsIndependentRollProviderKinds() {
        LootPoolDefinition pool = new LootPoolDefinition();
        pool.raw_json = "{\"rolls\":1,\"bonus_rolls\":0.0,\"entries\":[]}";
        pool.rolls_provider_modified = true;
        pool.rolls_json = "{\"type\":\"minecraft:uniform\",\"min\":2,\"max\":5}";
        pool.bonus_rolls_provider_modified = true;
        pool.bonus_rolls_json = "{\"type\":\"minecraft:uniform\",\"min\":0.25,\"max\":1.5}";

        JsonObject json = LootTableInjector.materializePoolJson(pool);

        assertEquals(2, json.getAsJsonObject("rolls").get("min").getAsInt());
        assertEquals(5, json.getAsJsonObject("rolls").get("max").getAsInt());
        assertEquals(0.25F, json.getAsJsonObject("bonus_rolls").get("min").getAsFloat());
        assertEquals(1.5F, json.getAsJsonObject("bonus_rolls").get("max").getAsFloat());
        assertTrue(json.getAsJsonArray("entries").isEmpty());
    }
}

package fr.zazac1.customloottables;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class LootJsonCompatibilityTest {
    @Test void convertsLegacyPoolFunctionsAndConditionsWithoutChangingTheSource() {
        JsonObject original = JsonParser.parseString("""
            {"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:apple",
            "functions":[{"function":"minecraft:set_count","count":2}]}],
            "conditions":[{"condition":"minecraft:random_chance","chance":0.0}],"custom_field":42}
            """).getAsJsonObject();
        JsonObject runtime = LootJsonCompatibility.runtime(original).getAsJsonObject();
        assertEquals("minecraft:all_of", runtime.getAsJsonObject("condition").get("type").getAsString());
        assertEquals("minecraft:random_chance", runtime.getAsJsonObject("condition").getAsJsonArray("terms").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals(2, runtime.getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("modifier").get(0).getAsJsonObject().get("count").getAsInt());
        assertEquals(42, runtime.get("custom_field").getAsInt());
        assertTrue(original.has("conditions"));
        assertTrue(original.getAsJsonArray("entries").get(0).getAsJsonObject().has("functions"));
    }

    @Test void keepsModernModifiersEditableWithoutDuplicatingCountFunctions() {
        LootEntryDefinition entry = new LootEntryDefinition();
        entry.item_id = "minecraft:apple";
        entry.min_count = entry.max_count = 3;
        entry.raw_json = """
            {"type":"minecraft:item","name":"minecraft:apple","modifier":[{"type":"minecraft:set_count","count":2}]}
            """;
        JsonObject result = LootJsonCompatibility.runtime(LootTableInjector.materializeEntryJson(entry)).getAsJsonObject();
        assertEquals(1, result.getAsJsonArray("modifier").size());
        assertEquals(3, result.getAsJsonArray("modifier").get(0).getAsJsonObject().get("count").getAsInt());
    }

    @Test void preservesSequenceFunctionsAndReferencedModifiers() {
        JsonObject original = JsonParser.parseString("""
            {"entries":[],"modifier":[{"type":"minecraft:sequence","functions":[{"type":"minecraft:set_count","count":2}]},"example:modifier"]}
            """).getAsJsonObject();
        JsonObject runtime = LootJsonCompatibility.runtime(LootJsonCompatibility.editor(original)).getAsJsonObject();
        assertEquals(original, runtime);
    }
}

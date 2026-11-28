package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

final class LootConditionDescriptionsTest {
    @Test
    void exposesTheConditionTypeValuesAndRawDefinition() {
        var lines = LootConditionDescriptions.describe(
                "[{\"condition\":\"minecraft:random_chance\",\"chance\":0.17}]");

        assertEquals(2, lines.size());
        assertTrue(lines.get(0).contains("17%"));
        assertTrue(lines.get(1).contains("minecraft:random_chance"));
    }

    @Test
    void conditionEditorRoundTripPreservesUnknownModdedConditions() {
        List<JsonObject> parsed = LootConditionsEditorScreen.parse(
                "[{\"condition\":\"example:moon_phase\",\"phase\":3}]");

        String serialized = LootConditionsEditorScreen.serialize(parsed);

        assertEquals(1, parsed.size());
        assertTrue(serialized.contains("example:moon_phase"));
        assertTrue(serialized.contains("\"phase\":3"));
    }

    @Test
    void damageSourceAndBlockConditionsExposeTheirUsefulValues() {
        JsonObject killedBySkeleton = new com.google.gson.JsonParser().parse("""
                {"condition":"minecraft:damage_source_properties",
                 "predicate":{"source_entity":{"type":"minecraft:skeleton"}}}
                """).getAsJsonObject();
        JsonObject matureCrop = new com.google.gson.JsonParser().parse("""
                {"condition":"minecraft:block_state_property","block":"minecraft:wheat",
                 "properties":{"age":"7"}}
                """).getAsJsonObject();

        assertTrue(LootConditionDescriptions.summary(killedBySkeleton).contains("minecraft:skeleton"));
        assertTrue(LootConditionDescriptions.summary(matureCrop).contains("age=7"));
    }

    @Test
    void manualConditionJsonRequiresAnObjectWithAStringConditionId() {
        JsonObject parsed = LootConditionsEditorScreen.parseRawCondition(
                "{\"condition\":\"example:moon_phase\",\"phase\":3}");

        assertEquals("example:moon_phase", parsed.get("condition").getAsString());
        assertEquals(3, parsed.get("phase").getAsInt());
        assertNull(LootConditionsEditorScreen.parseRawCondition("[]"));
        assertNull(LootConditionsEditorScreen.parseRawCondition("{\"phase\":3}"));
    }

    @Test
    void registrySelectorsEncodeTagsAndDirectValuesForMinecraftHolderSets() {
        var tag = LootConditionsEditorScreen.registrySelector("#minecraft:village");
        var direct = LootConditionsEditorScreen.registrySelector("minecraft:village_plains");

        assertTrue(tag.isJsonPrimitive());
        assertEquals("#minecraft:village", tag.getAsString());
        assertTrue(direct.isJsonArray());
        assertEquals("minecraft:village_plains", direct.getAsJsonArray().get(0).getAsString());
    }

    @Test
    void locationSummariesDistinguishDimensionsAndStructures() {
        JsonObject dimension = new com.google.gson.JsonParser().parse("""
                {"condition":"minecraft:location_check","predicate":{"dimension":"minecraft:the_nether"}}
                """).getAsJsonObject();
        JsonObject structure = new com.google.gson.JsonParser().parse("""
                {"condition":"minecraft:location_check","predicate":{"structures":"#minecraft:village"}}
                """).getAsJsonObject();

        assertTrue(LootConditionDescriptions.summary(dimension).contains("dimension minecraft:the_nether"));
        assertTrue(LootConditionDescriptions.summary(structure).contains("structure #minecraft:village"));
    }

    @Test
    void customStructureAreaSummaryShowsItsSelector() {
        JsonObject structure = new com.google.gson.JsonParser().parse("""
                {"condition":"customloottables:structure_area","structures":"#minecraft:village"}
                """).getAsJsonObject();

        assertTrue(LootConditionDescriptions.summary(structure)
                .contains("structure area #minecraft:village"));
    }

    @Test
    void toolAndAttackerEnchantmentPresetsMatchVanillaComponentPredicates() {
        JsonObject tool = LootConditionsEditorScreen.toolEnchantmentCondition("minecraft:silk_touch", 1);
        JsonObject attacker = LootConditionsEditorScreen.attackerEnchantmentCondition(
                "#minecraft:smelts_loot", 1);

        assertEquals("minecraft:match_tool", tool.get("condition").getAsString());
        JsonObject toolRule = tool.getAsJsonObject("predicate").getAsJsonObject("predicates")
                .getAsJsonArray("minecraft:enchantments").get(0).getAsJsonObject();
        assertEquals("minecraft:silk_touch", toolRule.get("enchantments").getAsString());
        assertEquals(1, toolRule.getAsJsonObject("levels").get("min").getAsInt());

        assertEquals("direct_attacker", attacker.get("entity").getAsString());
        JsonObject attackerRule = attacker.getAsJsonObject("predicate").getAsJsonObject("equipment")
                .getAsJsonObject("mainhand").getAsJsonObject("predicates")
                .getAsJsonArray("minecraft:enchantments").get(0).getAsJsonObject();
        assertEquals("#minecraft:smelts_loot", attackerRule.get("enchantments").getAsString());
    }

    @Test
    void logicalOperatorsUseExplicitCheckedConditionsAndNotCanBeToggled() {
        JsonObject first = new JsonParser().parse(
                "{\"condition\":\"minecraft:killed_by_player\"}").getAsJsonObject();
        JsonObject second = new JsonParser().parse(
                "{\"condition\":\"minecraft:survives_explosion\"}").getAsJsonObject();
        JsonObject third = new JsonParser().parse(
                "{\"condition\":\"minecraft:random_chance\",\"chance\":0.5}").getAsJsonObject();
        List<JsonObject> conditions = new java.util.ArrayList<>(Java8.list(first, second, third));

        int groupedAt = LootConditionsEditorScreen.groupConditions(
                conditions, Java8.set(0, 2), "minecraft:any_of");

        assertEquals(0, groupedAt);
        assertEquals(2, conditions.size());
        assertEquals("minecraft:any_of", conditions.get(0).get("condition").getAsString());
        assertEquals(2, conditions.get(0).getAsJsonArray("terms").size());
        assertEquals(2, LootConditionsEditorScreen.ungroupCondition(conditions, 0));
        assertEquals(3, conditions.size());
        assertEquals(first, conditions.get(0));
        assertEquals(third, conditions.get(1));
        assertEquals(second, conditions.get(2));
        groupedAt = LootConditionsEditorScreen.groupConditions(
                conditions, Java8.set(0, 1), "minecraft:any_of");
        JsonObject inverted = LootConditionsEditorScreen.toggleNot(conditions.get(0));
        assertEquals("minecraft:inverted", inverted.get("condition").getAsString());
        assertEquals(conditions.get(0), LootConditionsEditorScreen.toggleNot(inverted));
    }
}

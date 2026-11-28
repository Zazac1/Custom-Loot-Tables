package fr.zazac1.customloottables.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Compact, truthful descriptions of vanilla and modded loot conditions. */
final class LootConditionDescriptions {
    static List<String> describe(String... conditionArrays) {
        List<String> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (conditionArrays == null) return result;
        for (String json : conditionArrays) {
            if (json == null || json.trim().isEmpty() || "[]".equals(json.trim())) continue;
            try {
                JsonArray conditions = new JsonParser().parse(json).getAsJsonArray();
                for (JsonElement element : conditions) if (element.isJsonObject()) {
                    String raw = element.toString();
                    if (!seen.add(raw)) continue;
                    result.add(summary(element.getAsJsonObject()));
                    result.add("JSON: " + raw);
                }
            } catch (RuntimeException ignored) {
                if (seen.add(json)) result.add("JSON: " + json);
            }
        }
        return new ArrayList<>(result);
    }

    static String summary(JsonObject condition) {
        String id = string(condition, "condition", "unknown");
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        switch (path) {
            case "random_chance": return id + " — chance " + percent(condition.get("chance"));
            case "random_chance_with_enchanted_bonus": return id + " — base chance " + percent(condition.get("unenchanted_chance"));
            case "killed_by_player": return id + " — requires a player kill";
            case "survives_explosion": return id + " — survives the explosion roll";
            case "inverted": return id + " — NOT (" + nested(condition.get("term")) + ")";
            case "any_of": case "alternative": return id + " — any nested condition may pass";
            case "all_of": return id + " — every nested condition must pass";
            case "match_tool": return id + " — tool " + nestedString(condition, "predicate", "items", "predicate");
            case "entity_properties": return id + " — checks " + string(condition, "entity", "an entity") + " type " + nestedString(condition, "predicate", "type", "predicate");
            case "entity_scores": return id + " — checks scoreboard values";
            case "location_check": return id + " — biome/location " + locationTarget(condition);
            case "structure_area": return id + " — structure area " + firstSelector(condition.get("structures"));
            case "biome_location": return id + " — biome " + firstSelector(condition.get("biomes"));
            case "block_state_property": return id + " — block " + string(condition, "block", "predicate") + propertySummary(condition);
            case "damage_source_properties": return id + " — " + damageSourceSummary(condition);
            case "weather_check": return id + " — checks the weather";
            case "time_check": return id + " — checks the world time";
            case "table_bonus": return id + " — bonus from " + string(condition, "enchantment", "an enchantment");
            case "reference": return id + " — " + string(condition, "name", "referenced predicate");
            case "value_check": return id + " — compares a generated value";
            default: return id;
        }
    }

    private static String nested(JsonElement element) { return element != null && element.isJsonObject() ? summary(element.getAsJsonObject()) : "condition"; }
    private static String percent(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) return "dynamic";
        double value = element.getAsDouble() * 100.0D;
        return (value == Math.rint(value) ? Long.toString(Math.round(value)) : Double.toString(value)) + "%";
    }
    private static String string(JsonObject object, String key, String fallback) {
        JsonElement value = object.get(key); return value != null && value.isJsonPrimitive() ? value.getAsString() : fallback;
    }
    private static String nestedString(JsonObject object, String parent, String key, String fallback) {
        JsonElement nested = object.get(parent); return nested != null && nested.isJsonObject() ? string(nested.getAsJsonObject(), key, fallback) : fallback;
    }
    private static String damageSourceSummary(JsonObject condition) {
        JsonElement element = condition.get("predicate");
        if (element == null || !element.isJsonObject()) return "checks the damage source";
        JsonObject predicate = element.getAsJsonObject();
        JsonElement source = predicate.get("source_entity");
        if (source != null && source.isJsonObject()) return "source entity " + string(source.getAsJsonObject(), "type", "predicate");
        JsonElement tags = predicate.get("tags");
        if (tags != null && tags.isJsonArray() && tags.getAsJsonArray().size() > 0) {
            JsonElement first = tags.getAsJsonArray().get(0);
            if (first.isJsonObject()) return "damage tag " + string(first.getAsJsonObject(), "id", "predicate");
        }
        return "checks the damage source";
    }
    private static String locationTarget(JsonObject condition) {
        JsonElement element = condition.get("predicate");
        if (element == null || !element.isJsonObject()) return "predicate";
        JsonObject predicate = element.getAsJsonObject();
        if (predicate.has("dimension")) return "dimension " + firstSelector(predicate.get("dimension"));
        if (predicate.has("structures")) return "structure " + firstSelector(predicate.get("structures"));
        if (predicate.has("biomes")) return "biome " + firstSelector(predicate.get("biomes"));
        return "predicate";
    }
    private static String firstSelector(JsonElement selector) {
        if (selector == null) return "predicate";
        if (selector.isJsonArray() && selector.getAsJsonArray().size() > 0) return selector.getAsJsonArray().get(0).getAsString();
        return selector.isJsonPrimitive() ? selector.getAsString() : "predicate";
    }
    private static String propertySummary(JsonObject condition) {
        JsonElement element = condition.get("properties");
        if (element == null || !element.isJsonObject() || element.getAsJsonObject().entrySet().isEmpty()) return "";
        Map.Entry<String, JsonElement> property = element.getAsJsonObject().entrySet().iterator().next();
        return " · " + property.getKey() + "=" + property.getValue().getAsString();
    }
    private LootConditionDescriptions() { }
}

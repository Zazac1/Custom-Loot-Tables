package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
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
        return Java8.listCopy(result);
    }

    static String summary(JsonObject condition) {
        String id = string(condition, "condition", "unknown");
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        return switch (path) {
            case "random_chance" -> id + " — chance " + percent(condition.get("chance"));
            case "random_chance_with_enchanted_bonus" -> id + " — base chance "
                    + percent(condition.get("unenchanted_chance"));
            case "killed_by_player" -> id + " — requires a player kill";
            case "survives_explosion" -> id + " — survives the explosion roll";
            case "inverted" -> id + " — NOT (" + nested(condition.get("term")) + ")";
            case "any_of", "alternative" -> id + " — any nested condition may pass";
            case "all_of" -> id + " — every nested condition must pass";
            case "match_tool" -> id + " — tool " + nestedString(condition, "predicate", "items", "predicate");
            case "entity_properties" -> id + " — checks " + string(condition, "entity", "an entity")
                    + " type " + nestedString(condition, "predicate", "type", "predicate");
            case "entity_scores" -> id + " — checks scoreboard values";
            case "location_check" -> id + " — biome/location " + locationTarget(condition);
            case "structure_area" -> id + " — structure area "
                    + firstSelector(condition.get("structures"));
            case "biome_location" -> id + " — biome " + firstSelector(condition.get("biomes"));
            case "block_state_property" -> id + " — block " + string(condition, "block", "predicate")
                    + propertySummary(condition);
            case "damage_source_properties" -> id + " — " + damageSourceSummary(condition);
            case "weather_check" -> id + " — checks the weather";
            case "time_check" -> id + " — checks the world time";
            case "table_bonus" -> id + " — bonus from " + string(condition, "enchantment", "an enchantment");
            case "reference" -> id + " — " + string(condition, "name", "referenced predicate");
            case "value_check" -> id + " — compares a generated value";
            default -> id;
        };
    }

    private static String nested(JsonElement element) {
        return element != null && element.isJsonObject() ? summary(element.getAsJsonObject()) : "condition";
    }

    private static String percent(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) return "dynamic";
        double value = element.getAsDouble() * 100.0D;
        return (value == Math.rint(value) ? Long.toString(Math.round(value)) : Double.toString(value)) + "%";
    }

    private static String string(JsonObject object, String key, String fallback) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : fallback;
    }

    private static String nestedString(JsonObject object, String parent, String key, String fallback) {
        JsonElement nested = object.get(parent);
        if (nested == null || !nested.isJsonObject()) return fallback;
        return string(nested.getAsJsonObject(), key, fallback);
    }

    private static String damageSourceSummary(JsonObject condition) {
        JsonElement predicateElement = condition.get("predicate");
        if (predicateElement == null || !predicateElement.isJsonObject()) return "checks the damage source";
        JsonObject predicate = predicateElement.getAsJsonObject();
        JsonElement sourceElement = predicate.get("source_entity");
        if (sourceElement != null && sourceElement.isJsonObject()) {
            return "source entity " + string(sourceElement.getAsJsonObject(), "type", "predicate");
        }
        JsonElement tagsElement = predicate.get("tags");
        if (tagsElement != null && tagsElement.isJsonArray() && tagsElement.getAsJsonArray().size() != 0) {
            JsonElement first = tagsElement.getAsJsonArray().get(0);
            if (first.isJsonObject()) return "damage tag " + string(first.getAsJsonObject(), "id", "predicate");
        }
        return "checks the damage source";
    }

    private static String locationTarget(JsonObject condition) {
        JsonElement predicateElement = condition.get("predicate");
        if (predicateElement == null || !predicateElement.isJsonObject()) return "predicate";
        JsonObject predicate = predicateElement.getAsJsonObject();
        if (predicate.has("dimension")) return "dimension " + firstSelector(predicate.get("dimension"));
        if (predicate.has("structures")) return "structure " + firstSelector(predicate.get("structures"));
        if (predicate.has("biomes")) return "biome " + firstSelector(predicate.get("biomes"));
        return "predicate";
    }

    private static String firstSelector(JsonElement selector) {
        if (selector == null) return "predicate";
        if (selector.isJsonArray() && selector.getAsJsonArray().size() != 0) {
            return selector.getAsJsonArray().get(0).getAsString();
        }
        return selector.isJsonPrimitive() ? selector.getAsString() : "predicate";
    }

    private static String propertySummary(JsonObject condition) {
        JsonElement propertiesElement = condition.get("properties");
        if (propertiesElement == null || !propertiesElement.isJsonObject()
                || propertiesElement.getAsJsonObject().entrySet().isEmpty()) return "";
        var property = propertiesElement.getAsJsonObject().entrySet().iterator().next();
        return " · " + property.getKey() + "=" + property.getValue().getAsString();
    }

    private LootConditionDescriptions() { }
}

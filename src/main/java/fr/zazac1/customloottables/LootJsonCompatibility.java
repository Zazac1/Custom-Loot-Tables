package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Keeps the editor schema stable while Minecraft 26.3 uses condition/modifier holders. */
final class LootJsonCompatibility {
    private enum Kind { CONTAINER, CONDITION, FUNCTION }

    static JsonElement editor(JsonElement source) { return convert(source, Kind.CONTAINER, false); }
    static JsonElement runtime(JsonElement source) { return convert(source, Kind.CONTAINER, true); }
    static JsonElement condition(JsonElement source) { return convert(source, Kind.CONDITION, true); }

    private static JsonElement convert(JsonElement source, Kind kind, boolean runtime) {
        if (source == null || source.isJsonNull() || source.isJsonPrimitive()) return source;
        if (source.isJsonArray()) {
            JsonArray result = new JsonArray();
            source.getAsJsonArray().forEach(child -> result.add(convert(child, kind, runtime)));
            return result;
        }
        JsonObject result = source.getAsJsonObject().deepCopy();
        String legacyId = kind == Kind.CONDITION ? "condition" : kind == Kind.FUNCTION ? "function" : null;
        if (legacyId != null) {
            String from = runtime ? legacyId : "type";
            String to = runtime ? "type" : legacyId;
            if (result.has(from) && result.get(from).isJsonPrimitive()) result.add(to, result.remove(from));
        }
        for (String key : java.util.List.copyOf(result.keySet())) {
            Kind childKind = switch (key) {
                case "conditions" -> Kind.CONDITION;
                case "functions", "modifier" -> Kind.FUNCTION;
                case "condition" -> kind == Kind.CONDITION ? Kind.CONTAINER : Kind.CONDITION;
                case "term", "terms" -> kind == Kind.CONDITION ? Kind.CONDITION : Kind.CONTAINER;
                default -> Kind.CONTAINER;
            };
            result.add(key, convert(result.get(key), childKind, runtime));
        }
        if (runtime) {
            JsonElement conditions = result.remove("conditions");
            if (conditions != null && conditions.isJsonArray() && !conditions.getAsJsonArray().isEmpty()) {
                JsonObject all = new JsonObject();
                all.addProperty("type", "minecraft:all_of");
                all.add("terms", conditions);
                result.add("condition", all);
            }
            // Sequence functions retain their own list; containers use a modifier holder.
            if (kind != Kind.FUNCTION && result.has("functions")) result.add("modifier", result.remove("functions"));
        } else {
            if (result.has("condition") && !(kind == Kind.CONDITION && result.get("condition").isJsonPrimitive())) {
                JsonArray conditions = new JsonArray();
                conditions.add(result.remove("condition"));
                result.add("conditions", conditions);
            }
            if (result.has("modifier")) {
                JsonElement modifier = result.remove("modifier");
                JsonArray functions = new JsonArray();
                if (modifier.isJsonArray()) modifier.getAsJsonArray().forEach(functions::add);
                else functions.add(modifier);
                result.add("functions", functions);
            }
        }
        return result;
    }

    private LootJsonCompatibility() { }
}

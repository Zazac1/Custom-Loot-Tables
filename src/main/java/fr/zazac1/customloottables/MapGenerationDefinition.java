package fr.zazac1.customloottables;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Editable representation of Minecraft's exploration_map loot function. */
public final class MapGenerationDefinition {
    public boolean enabled;
    public boolean modified;
    public String destination = "minecraft:on_treasure_maps";
    public String decoration = "minecraft:mansion";
    public int zoom = 2;
    public int search_radius = 50;
    public boolean skip_existing_chunks = true;
    /** Original function, retained so unknown or future properties survive an edit. */
    public String raw_json = "";

    public MapGenerationDefinition copy() {
        MapGenerationDefinition copy = new MapGenerationDefinition();
        copy.enabled = enabled;
        copy.modified = modified;
        copy.destination = destination;
        copy.decoration = decoration;
        copy.zoom = zoom;
        copy.search_radius = search_radius;
        copy.skip_existing_chunks = skip_existing_chunks;
        copy.raw_json = raw_json;
        return copy;
    }

    public static MapGenerationDefinition fromFunctions(String functionsJson) {
        MapGenerationDefinition definition = new MapGenerationDefinition();
        if (functionsJson == null || functionsJson.trim().isEmpty()) return definition;
        try {
            for (JsonElement element : new JsonParser().parse(functionsJson).getAsJsonArray()) {
                if (!element.isJsonObject()) continue;
                JsonObject function = element.getAsJsonObject();
                if (!function.has("function") || !"minecraft:exploration_map".equals(
                        function.get("function").getAsString())) continue;
                definition.enabled = true;
                definition.raw_json = function.toString();
                definition.destination = string(function, "destination", definition.destination);
                definition.decoration = string(function, "decoration", definition.decoration);
                definition.zoom = integer(function, "zoom", definition.zoom);
                definition.search_radius = integer(function, "search_radius", definition.search_radius);
                definition.skip_existing_chunks = bool(function, "skip_existing_chunks",
                        definition.skip_existing_chunks);
                break;
            }
        } catch (RuntimeException ignored) { }
        return definition;
    }

    private static String string(JsonObject object, String key, String fallback) {
        try { return object.has(key) ? object.get(key).getAsString() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static int integer(JsonObject object, String key, int fallback) {
        try { return object.has(key) ? object.get(key).getAsInt() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static boolean bool(JsonObject object, String key, boolean fallback) {
        try {
            JsonElement value = object.get(key);
            return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()
                    ? value.getAsBoolean() : fallback;
        } catch (RuntimeException ignored) { return fallback; }
    }
}

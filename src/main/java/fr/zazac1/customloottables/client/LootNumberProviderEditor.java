package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Locale;
import java.util.Random;

/** Converts the common constant/uniform number providers to an editable compact range. */
final class LootNumberProviderEditor {
    @com.github.bsideup.jabel.Desugar
    record Parsed(boolean valid, String json, double min, double max) { }

    static String display(String json, double fallback) {
        try {
            JsonElement element = new JsonParser().parse(json == null || json.trim().isEmpty()
                    ? clean(fallback) : json);
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
                return clean(element.getAsDouble());
            }
            if (element.isJsonObject()) {
                JsonObject object = element.getAsJsonObject();
                if (object.has("min") || object.has("max")) {
                    double min = number(object.get("min"), fallback);
                    double max = number(object.get("max"), min);
                    return clean(min) + "–" + clean(max);
                }
            }
        } catch (RuntimeException ignored) { }
        return clean(fallback);
    }

    static Parsed parse(String input, boolean integerOnly, double minimum, double maximum) {
        String normalized = input == null ? "" : input.trim().replace('–', '-');
        String[] parts = normalized.split("-", -1);
        if (parts.length < 1 || parts.length > 2 || parts[0].trim().isEmpty()
                || (parts.length == 2 && parts[1].trim().isEmpty())) return invalid();
        try {
            double min = Double.parseDouble(parts[0].trim());
            double max = parts.length == 2 ? Double.parseDouble(parts[1].trim()) : min;
            if (!Double.isFinite(min) || !Double.isFinite(max) || min < minimum || max > maximum
                    || max < min || (integerOnly && (min != Math.rint(min) || max != Math.rint(max)))) {
                return invalid();
            }
            if (parts.length == 1) return new Parsed(true, clean(min), min, max);
            JsonObject provider = new JsonObject();
            provider.addProperty("type", "minecraft:uniform");
            if (integerOnly) {
                provider.addProperty("min", (int) min);
                provider.addProperty("max", (int) max);
            } else {
                provider.addProperty("min", min);
                provider.addProperty("max", max);
            }
            return new Parsed(true, provider.toString(), min, max);
        } catch (RuntimeException ignored) {
            return invalid();
        }
    }

    static int sampleRolls(String json, int fallback, Random random) {
        try {
            JsonElement element = new JsonParser().parse(json == null || json.trim().isEmpty()
                    ? Integer.toString(fallback) : json);
            if (element.isJsonPrimitive()) return clampRolls((int) Math.floor(element.getAsDouble()));
            if (element.isJsonObject()) {
                JsonObject object = element.getAsJsonObject();
                if (object.has("min") || object.has("max")) {
                    int min = clampRolls((int) Math.floor(number(object.get("min"), fallback)));
                    int max = clampRolls((int) Math.floor(number(object.get("max"), min)));
                    max = Math.max(min, max);
                    return min + random.nextInt(max - min + 1);
                }
            }
        } catch (RuntimeException ignored) { }
        return clampRolls(fallback);
    }

    private static int clampRolls(int value) { return Math.max(0, Math.min(64, value)); }

    private static double number(JsonElement element, double fallback) {
        try {
            return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                    ? element.getAsDouble() : fallback;
        } catch (RuntimeException ignored) { return fallback; }
    }

    private static String clean(double value) {
        if (value == Math.rint(value)) return Long.toString(Math.round(value));
        String formatted = String.format(Locale.ROOT, "%.4f", value);
        return formatted.replaceAll("0+$", "").replaceAll("[.]$", "");
    }

    private static Parsed invalid() { return new Parsed(false, "", 0.0D, 0.0D); }

    private LootNumberProviderEditor() { }
}

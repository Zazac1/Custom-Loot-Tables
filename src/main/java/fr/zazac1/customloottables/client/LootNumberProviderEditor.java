package fr.zazac1.customloottables.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Locale;
import java.util.Random;

final class LootNumberProviderEditor {
    @com.github.bsideup.jabel.Desugar
    record Parsed(boolean valid, String json, double min, double max) { }
    static String display(String json, double fallback) {
        try {
            JsonElement element = new JsonParser().parse(json == null || json.trim().isEmpty() ? clean(fallback) : json);
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) return clean(element.getAsDouble());
            if (element.isJsonObject()) {
                JsonObject object = element.getAsJsonObject();
                if (object.has("min") || object.has("max")) return clean(number(object.get("min"), fallback)) + "–"
                        + clean(number(object.get("max"), number(object.get("min"), fallback)));
            }
        } catch (RuntimeException ignored) { }
        return clean(fallback);
    }
    static Parsed parse(String input, boolean integerOnly, double minimum, double maximum) {
        String normalized = input == null ? "" : input.trim().replace('–', '-');
        String[] parts = normalized.split("-", -1);
        if (parts.length < 1 || parts.length > 2 || parts[0].trim().isEmpty()
                || parts.length == 2 && parts[1].trim().isEmpty()) return invalid();
        try {
            double min = Double.parseDouble(parts[0].trim());
            double max = parts.length == 2 ? Double.parseDouble(parts[1].trim()) : min;
            if (Double.isNaN(min) || Double.isInfinite(min) || Double.isNaN(max) || Double.isInfinite(max)
                    || min < minimum || max > maximum || max < min
                    || integerOnly && (min != Math.rint(min) || max != Math.rint(max))) return invalid();
            if (parts.length == 1) return new Parsed(true, clean(min), min, max);
            JsonObject provider = new JsonObject();
            provider.addProperty("type", "minecraft:uniform");
            if (integerOnly) { provider.addProperty("min", (int) min); provider.addProperty("max", (int) max); }
            else { provider.addProperty("min", min); provider.addProperty("max", max); }
            return new Parsed(true, provider.toString(), min, max);
        } catch (RuntimeException ignored) { return invalid(); }
    }
    static int sampleRolls(String json, int fallback, Random random) {
        Parsed parsed = parse(display(json, fallback), true, 0, 64);
        if (!parsed.valid) return Math.max(0, Math.min(64, fallback));
        int min = (int) parsed.min, max = (int) parsed.max;
        return min + random.nextInt(max - min + 1);
    }
    private static double number(JsonElement element, double fallback) {
        try { return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                ? element.getAsDouble() : fallback; } catch (RuntimeException ignored) { return fallback; }
    }
    private static String clean(double value) {
        if (value == Math.rint(value)) return Long.toString(Math.round(value));
        return String.format(Locale.ROOT, "%.4f", value).replaceAll("0+$", "").replaceAll("[.]$", "");
    }
    private static Parsed invalid() { return new Parsed(false, "", 0, 0); }
    private LootNumberProviderEditor() { }
}

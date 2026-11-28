package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

/** Reads a loot-table document without executing context-sensitive conditions. */
public final class LootTablePreviewParser {
    public interface ResourceReader {
        Optional<String> lootTable(String id);
        Optional<String> itemTag(String id);
        default List<String> enchantmentOptions(String selector, String itemId, boolean onlyCompatible) {
            return List.of();
        }
    }

    public static LootTablePreview parse(String id, ResourceReader reader) {
        return parse(id, reader, true);
    }

    /** Keeps independent weighted alternatives for the visual chest simulation. */
    public static LootTablePreview parseForSimulation(String id, ResourceReader reader) {
        return parse(id, reader, false);
    }

    /** Parses the post-Fabric table while using its resource JSON only to classify callback additions. */
    public static LootTablePreview parseEffective(String id, String effectiveJson, ResourceReader reader,
                                                   String source) {
        return parseEffective(id, effectiveJson, reader, reader, source);
    }

    public static LootTablePreview parseEffective(String id, String effectiveJson, ResourceReader effectiveReader,
                                                   ResourceReader resourceReader, String source) {
        if (effectiveJson == null || effectiveJson.isBlank()) return LootTablePreview.unavailable(id);
        return parseDocument(id, effectiveJson, effectiveReader, true, source,
                resourceReader.lootTable(id).orElse(""));
    }

    private static LootTablePreview parse(String id, ResourceReader reader, boolean summarizeItems) {
        Optional<String> json = reader.lootTable(id);
        if (json.isEmpty()) return LootTablePreview.unavailable(id);
        return parseDocument(id, json.get(), reader, summarizeItems, "resource", json.get());
    }

    private static LootTablePreview parseDocument(String id, String json, ResourceReader reader,
                                                   boolean summarizeItems, String source, String baseJson) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            String type = string(root, "type", "generic").replace("minecraft:", "");
            List<String> rolls = new ArrayList<>();
            List<LootTablePreview.Entry> found = new ArrayList<>();
            List<LootTablePreview.Pool> pools = new ArrayList<>();
            Flags flags = new Flags();
            Map<String, Integer> resourceEntries = entryFingerprints(baseJson);
            collectRootPools(root, reader, new HashSet<>(Set.of(id)), found, rolls, pools, flags,
                    false, resourceEntries);
            List<LootTablePreview.Entry> entries = summarizeItems ? merge(found) : List.copyOf(found);
            return new LootTablePreview(id, type, List.copyOf(rolls), entries,
                    flags.conditional, flags.dynamic, true, List.copyOf(pools),
                    source == null ? "unknown" : source, json);
        } catch (RuntimeException error) {
            return LootTablePreview.unavailable(id);
        }
    }

    private static void collectRootPools(JsonObject root, ResourceReader reader, Set<String> visited,
                                         List<LootTablePreview.Entry> output, List<String> rolls,
                                         List<LootTablePreview.Pool> poolOutput, Flags flags,
                                         boolean inheritedConditional,
                                         Map<String, Integer> resourceEntries) {
        JsonArray pools = array(root, "pools");
        for (int poolIndex = 0; poolIndex < pools.size(); poolIndex++) {
            JsonElement poolElement = pools.get(poolIndex);
            if (!poolElement.isJsonObject()) continue;
            JsonObject pool = poolElement.getAsJsonObject();
            boolean conditional = inheritedConditional || hasArray(pool, "conditions");
            boolean functional = hasArray(pool, "functions");
            if (conditional) flags.conditional = true;
            String rollDescription = numberDescription(pool.get("rolls"));
            String bonusDescription = numberDescription(pool.get("bonus_rolls"), "0");
            rolls.add(rollDescription);
            List<LootTablePreview.Entry> structuralEntries = new ArrayList<>();
            for (JsonElement entry : array(pool, "entries")) if (entry.isJsonObject()) {
                collectEntry(entry.getAsJsonObject(), poolIndex, reader, visited, output,
                        structuralEntries, flags, conditional, "", resourceEntries);
            }
            poolOutput.add(new LootTablePreview.Pool(poolIndex, rollDescription, bonusDescription,
                    structuralEntries, conditional, functional,
                    array(pool, "conditions").toString(), array(pool, "functions").toString(), pool.toString()));
        }
    }

    private static void collectEntry(JsonObject entry, int pool, ResourceReader reader, Set<String> visited,
                                     List<LootTablePreview.Entry> output,
                                     List<LootTablePreview.Entry> structuralOutput, Flags flags,
                                     boolean inheritedConditional, String inheritedReference,
                                     Map<String, Integer> resourceEntries) {
        String type = string(entry, "type", "").replace("minecraft:", "");
        boolean conditional = inheritedConditional || hasArray(entry, "conditions");
        if (conditional) flags.conditional = true;
        int weight = Math.max(1, integer(entry, "weight", 1));
        int[] count = countRange(entry);
        String origin = consumeFingerprint(resourceEntries, canonical(entry)) ? "resource" : "callback";
        String conditions = array(entry, "conditions").toString();
        String functions = array(entry, "functions").toString();
        String directItem = type.equals("item") ? string(entry, "name", "") : "";
        List<String> enchantments = enchantmentFunctions(entry, reader, directItem);

        if (type.equals("item")) {
            String item = string(entry, "name", "");
            if (!item.isBlank()) {
                LootTablePreview.Entry preview = new LootTablePreview.Entry(item, weight, count[0], count[1],
                        pool, conditional, "", "", inheritedReference, type, entry.toString(),
                        conditions, functions, origin, enchantments);
                output.add(preview);
                structuralOutput.add(preview);
            }
            return;
        }
        if (type.equals("tag")) {
            String tag = string(entry, "name", "");
            structuralOutput.add(structuralEntry(type, "#" + tag, entry, pool, conditional, origin, reader));
            Set<String> items = new TreeSet<>();
            collectTag(tag, reader, items, new HashSet<>());
            for (String item : items) {
                LootTablePreview.Entry preview = new LootTablePreview.Entry(item, weight, count[0], count[1],
                        pool, conditional, "", "", "#" + tag, type, entry.toString(),
                        conditions, functions, origin, enchantments);
                output.add(preview);
            }
            if (items.isEmpty()) flags.dynamic = true;
            return;
        }
        if (type.equals("loot_table")) {
            String nestedId = nestedTableId(entry);
            structuralOutput.add(structuralEntry(type, nestedId, entry, pool, conditional, origin, reader));
            if (!nestedId.isBlank() && visited.add(nestedId)) {
                Optional<String> nestedJson = reader.lootTable(nestedId);
                if (nestedJson.isPresent()) {
                    try {
                        JsonObject nested = JsonParser.parseString(nestedJson.get()).getAsJsonObject();
                        collectNestedTable(nested, pool, reader, visited, output, new ArrayList<>(), flags,
                                conditional, nestedId, resourceEntries);
                    } catch (RuntimeException ignored) { flags.dynamic = true; }
                } else flags.dynamic = true;
                visited.remove(nestedId);
            } else flags.dynamic = true;
            return;
        }
        JsonArray children = array(entry, "children");
        if (!children.isEmpty()) {
            structuralOutput.add(structuralEntry(type, inheritedReference, entry, pool, conditional, origin, reader));
            for (JsonElement child : children) if (child.isJsonObject()) {
                collectEntry(child.getAsJsonObject(), pool, reader, visited, output, new ArrayList<>(),
                        flags, conditional, inheritedReference, resourceEntries);
            }
            return;
        }
        if (!type.equals("empty")) flags.dynamic = true;
        structuralOutput.add(structuralEntry(type, inheritedReference, entry, pool, conditional, origin, reader));
    }

    private static void collectNestedTable(JsonObject root, int parentPool, ResourceReader reader,
                                           Set<String> visited, List<LootTablePreview.Entry> output,
                                           List<LootTablePreview.Entry> structuralOutput, Flags flags,
                                           boolean inheritedConditional, String sourceReference,
                                           Map<String, Integer> resourceEntries) {
        for (JsonElement poolElement : array(root, "pools")) if (poolElement.isJsonObject()) {
            JsonObject pool = poolElement.getAsJsonObject();
            boolean conditional = inheritedConditional || hasArray(pool, "conditions");
            if (conditional) flags.conditional = true;
            for (JsonElement entry : array(pool, "entries")) if (entry.isJsonObject()) {
                collectEntry(entry.getAsJsonObject(), parentPool, reader, visited, output, structuralOutput,
                        flags, conditional, sourceReference, resourceEntries);
            }
        }
    }

    private static LootTablePreview.Entry structuralEntry(String type, String reference, JsonObject entry,
                                                            int pool, boolean conditional, String origin,
                                                            ResourceReader reader) {
        return new LootTablePreview.Entry("", Math.max(1, integer(entry, "weight", 1)), 0, 0,
                pool, conditional, "", "", reference, type.isBlank() ? "unknown" : type,
                entry.toString(), array(entry, "conditions").toString(),
                array(entry, "functions").toString(), origin,
                enchantmentFunctions(entry, reader, ""));
    }

    private static String nestedTableId(JsonObject entry) {
        JsonElement value = entry.get("value");
        if (value != null && value.isJsonPrimitive()) return value.getAsString();
        return string(entry, "name", "");
    }

    private static List<LootTablePreview.Entry> merge(List<LootTablePreview.Entry> entries) {
        Map<String, LootTablePreview.Entry> merged = new LinkedHashMap<>();
        for (LootTablePreview.Entry entry : entries) {
            String key = entry.itemId();
            LootTablePreview.Entry previous = merged.get(key);
            if (previous == null) merged.put(key, entry);
            else merged.put(key, new LootTablePreview.Entry(entry.itemId(),
                    Math.max(previous.weight(), entry.weight()),
                    Math.min(previous.minCount(), entry.minCount()),
                    Math.max(previous.maxCount(), entry.maxCount()), Math.min(previous.pool(), entry.pool()),
                    previous.conditional() || entry.conditional(),
                    previous.stackData().isBlank() ? entry.stackData() : previous.stackData(),
                    previous.customItemName().isBlank() ? entry.customItemName() : previous.customItemName(),
                    previous.sourceReference(), previous.entryType(), previous.rawJson(),
                    previous.conditionsJson(), previous.functionsJson(),
                    "callback".equals(previous.origin()) || "callback".equals(entry.origin())
                            ? "callback" : previous.origin(),
                    mergeDescriptions(previous.enchantmentFunctions(), entry.enchantmentFunctions())));
        }
        return new ArrayList<>(merged.values());
    }

    private static void collectTag(String id, ResourceReader reader, Set<String> output, Set<String> visited) {
        if (id == null || id.isBlank() || !visited.add(id)) return;
        ResourceLocation tagId = ResourceLocation.tryParse(id);
        if (tagId == null) return;
        Optional<String> suppliedTag = reader.itemTag(id);
        if (suppliedTag.isPresent()) {
            collectTagDocument(suppliedTag.get(), reader, output, visited);
            return;
        }
        try {
            for (var entry : Registry.ITEM.getTagOrEmpty(TagKey.create(Registry.ITEM_REGISTRY, tagId))) {
                output.add(Registry.ITEM.getKey(entry.value()).toString());
            }
            if (!output.isEmpty()) return;
        } catch (RuntimeException ignored) { }
    }

    private static void collectTagDocument(String json, ResourceReader reader, Set<String> output,
                                           Set<String> visited) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            for (JsonElement value : array(root, "values")) {
                String raw = value.isJsonPrimitive() ? value.getAsString()
                        : value.isJsonObject() ? string(value.getAsJsonObject(), "id", "") : "";
                if (raw.startsWith("#")) collectTag(raw.substring(1), reader, output, visited);
                else if (!raw.isBlank()) output.add(raw);
            }
        } catch (RuntimeException ignored) { }
    }

    private static int[] countRange(JsonObject entry) {
        int[] result = {1, 1};
        for (JsonElement functionElement : array(entry, "functions")) {
            if (!functionElement.isJsonObject()) continue;
            JsonObject function = functionElement.getAsJsonObject();
            if (!string(function, "function", "").endsWith(":set_count")) continue;
            JsonElement count = function.get("count");
            if (count == null) continue;
            if (count.isJsonPrimitive() && count.getAsJsonPrimitive().isNumber()) {
                int value = Math.max(0, (int) Math.floor(count.getAsDouble()));
                result[0] = value;
                result[1] = value;
            } else if (count.isJsonObject()) {
                result[0] = Math.max(0, numberValue(count.getAsJsonObject().get("min"), 1));
                result[1] = Math.max(result[0], numberValue(count.getAsJsonObject().get("max"), result[0]));
            }
        }
        return result;
    }

    private static List<String> enchantmentFunctions(JsonObject entry, ResourceReader reader, String itemId) {
        List<String> result = new ArrayList<>();
        for (JsonElement element : array(entry, "functions")) if (element.isJsonObject()) {
            JsonObject function = element.getAsJsonObject();
            String id = string(function, "function", "");
            if (id.endsWith(":enchant_randomly")) {
                String selector = optionDescription(function.get("options"));
                boolean onlyCompatible = !function.has("only_compatible")
                        || function.get("only_compatible").getAsBoolean();
                addResolvedEnchantments(result, "enchant_randomly", selector,
                        resolveFunctionOptions(function.get("options"), reader, itemId, onlyCompatible));
            }
            else if (id.endsWith(":enchant_with_levels")) {
                String selector = optionDescription(function.get("options"));
                addResolvedEnchantments(result, "enchant_with_levels "
                                + numberDescription(function.get("levels")), selector,
                        resolveFunctionOptions(function.get("options"), reader, itemId, true));
            }
            else if (id.endsWith(":set_enchantments")) {
                JsonElement values = function.get("enchantments");
                if (values != null && values.isJsonObject() && values.getAsJsonObject().size() > 0) {
                    for (String enchantmentId : new TreeSet<>(values.getAsJsonObject().keySet())) {
                        result.add("set_enchantments · " + enchantmentId);
                    }
                } else result.add("set_enchantments");
            }
            else if (id.endsWith(":weighted_enchantments")) {
                JsonArray options = array(function, "options");
                if (options.isEmpty()) result.add("weighted_enchantments");
                for (JsonElement optionElement : options) if (optionElement.isJsonObject()) {
                    JsonObject option = optionElement.getAsJsonObject();
                    StringBuilder description = new StringBuilder(string(option, "enchantment", "unknown"));
                    description.append(" · ").append(cleanNumber(numberDouble(option.get("chance"), 100))).append('%');
                    JsonArray weights = array(option, "level_weights");
                    for (int level = 0; level < weights.size(); level++) {
                        int weight = numberValue(weights.get(level), 0);
                        if (weight > 0) description.append(" · L").append(level + 1).append('×').append(weight);
                    }
                    result.add(description.toString());
                }
            }
        }
        return List.copyOf(result);
    }

    private static List<String> mergeDescriptions(List<String> first, List<String> second) {
        java.util.LinkedHashSet<String> merged = new java.util.LinkedHashSet<>();
        if (first != null) merged.addAll(first);
        if (second != null) merged.addAll(second);
        return List.copyOf(merged);
    }

    private static void addResolvedEnchantments(List<String> output, String function, String selector,
                                                List<String> enchantments) {
        String source = selector.isBlank() ? "all registry enchantments" : selector;
        output.add(function + " · " + source + " · " + enchantments.size() + " possible");
        for (int index = 0; index < enchantments.size(); index += 3) {
            output.add(String.join(" · ", enchantments.subList(index, Math.min(index + 3, enchantments.size()))));
        }
    }

    private static List<String> resolveFunctionOptions(JsonElement options, ResourceReader reader,
                                                       String itemId, boolean onlyCompatible) {
        if (options == null) return reader.enchantmentOptions("", itemId, onlyCompatible);
        if (options.isJsonPrimitive()) {
            return reader.enchantmentOptions(options.getAsString(), itemId, onlyCompatible);
        }
        if (!options.isJsonArray()) return List.of();
        Set<String> result = new TreeSet<>();
        for (JsonElement option : options.getAsJsonArray()) if (option.isJsonPrimitive()) {
            result.addAll(reader.enchantmentOptions(option.getAsString(), itemId, onlyCompatible));
        }
        return List.copyOf(result);
    }

    private static String optionDescription(JsonElement options) {
        if (options == null) return "";
        if (options.isJsonPrimitive()) return options.getAsString();
        if (options.isJsonArray()) return options.getAsJsonArray().size() + " explicit options";
        return "dynamic options";
    }

    private static Map<String, Integer> entryFingerprints(String json) {
        Map<String, Integer> result = new HashMap<>();
        if (json == null || json.isBlank()) return result;
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            for (JsonElement pool : array(root, "pools")) if (pool.isJsonObject()) {
                for (JsonElement entry : array(pool.getAsJsonObject(), "entries")) if (entry.isJsonObject()) {
                    result.merge(canonical(entry), 1, Integer::sum);
                }
            }
        } catch (RuntimeException ignored) { }
        return result;
    }

    private static boolean consumeFingerprint(Map<String, Integer> counts, String fingerprint) {
        int count = counts.getOrDefault(fingerprint, 0);
        if (count <= 0) return false;
        if (count == 1) counts.remove(fingerprint); else counts.put(fingerprint, count - 1);
        return true;
    }

    /** Stable object-key ordering makes resource/effective comparisons insensitive to JSON formatting. */
    private static String canonical(JsonElement element) {
        if (element == null || element.isJsonNull()) return "null";
        if (element.isJsonArray()) {
            StringBuilder result = new StringBuilder("[");
            boolean first = true;
            for (JsonElement child : element.getAsJsonArray()) {
                if (!first) result.append(',');
                first = false;
                result.append(canonical(child));
            }
            return result.append(']').toString();
        }
        if (element.isJsonObject()) {
            StringBuilder result = new StringBuilder("{");
            boolean first = true;
            for (String key : new TreeSet<>(element.getAsJsonObject().keySet())) {
                if (!first) result.append(',');
                first = false;
                result.append(key).append(':').append(canonical(element.getAsJsonObject().get(key)));
            }
            return result.append('}').toString();
        }
        return element.toString();
    }

    private static String numberDescription(JsonElement element) {
        return numberDescription(element, "1");
    }

    private static String numberDescription(JsonElement element, String fallback) {
        if (element == null) return fallback;
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            return cleanNumber(element.getAsDouble());
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("min") || object.has("max")) return cleanNumber(numberDouble(object.get("min"), 1))
                    + "–" + cleanNumber(numberDouble(object.get("max"), 1));
            return string(object, "type", "dynamic").replace("minecraft:", "");
        }
        return "dynamic";
    }

    private static String cleanNumber(double value) {
        return value == Math.rint(value) ? Integer.toString((int) value)
                : String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    private static int numberValue(JsonElement element, int fallback) {
        return (int) Math.floor(numberDouble(element, fallback));
    }

    private static double numberDouble(JsonElement element, double fallback) {
        try {
            return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                    ? element.getAsDouble() : fallback;
        } catch (RuntimeException ignored) { return fallback; }
    }

    private static int integer(JsonObject object, String key, int fallback) {
        try { return object.has(key) ? object.get(key).getAsInt() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static String string(JsonObject object, String key, String fallback) {
        try {
            return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : fallback;
        } catch (RuntimeException ignored) { return fallback; }
    }

    private static boolean hasArray(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonArray() && !object.getAsJsonArray(key).isEmpty();
    }

    private static JsonArray array(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonArray() ? object.getAsJsonArray(key) : new JsonArray();
    }

    private static final class Flags { boolean conditional; boolean dynamic; }

    private LootTablePreviewParser() { }
}





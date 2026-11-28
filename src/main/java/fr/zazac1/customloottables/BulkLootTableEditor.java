package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Iterator;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

/** Lossless helpers used by the bulk-removal screen. */
public final class BulkLootTableEditor {
    public static int removeItem(LootTableDefinition table, String itemId) {
        return removeItem(table, itemId, false);
    }

    /** UI-only variant which keeps a pool visible when its last entry is excluded. */
    public static int removeItemPreservingEmptyPools(LootTableDefinition table, String itemId) {
        return removeItem(table, itemId, true);
    }

    private static int removeItem(LootTableDefinition table, String itemId, boolean preserveEmptyPools) {
        if (table == null || itemId == null || itemId.trim().isEmpty()) return 0;
        int removed = 0;
        for (LootPoolDefinition pool : table.effectivePools()) {
            Iterator<LootEntryDefinition> entries = pool.entries.iterator();
            while (entries.hasNext()) {
                LootEntryDefinition entry = entries.next();
                if ("item".equals(entry.entry_type) && itemId.equals(entry.item_id)) {
                    entries.remove();
                    removed++;
                    continue;
                }
                JsonObject raw = parseObject(entry.raw_json);
                if (raw == null || "item".equals(entry.entry_type)) continue;
                int nested = removeItemFromChildren(raw, itemId);
                if (nested > 0) {
                    entry.raw_json = raw.toString();
                    removed += nested;
                }
            }
        }
        if (!preserveEmptyPools) discardEmptyPools(table);
        return removed;
    }

    /** Expands only the affected item tag, preserving its entry properties, then removes the target. */
    public static int removeItem(LootTableDefinition table, String itemId, LootTablePreview preview) {
        int expanded = expandAffectedTags(table, itemId, preview);
        return expanded + removeItem(table, itemId);
    }

    public static int removeEnchantment(LootTableDefinition table, String enchantmentId) {
        if (table == null || enchantmentId == null || enchantmentId.trim().isEmpty()) return 0;
        int removed = 0;
        for (LootPoolDefinition pool : table.effectivePools()) for (LootEntryDefinition entry : pool.entries) {
            int before = entry.enchantments.size();
            entry.enchantments.removeIf(rule -> enchantmentId.equals(rule.enchantment_id));
            removed += before - entry.enchantments.size();

            JsonObject raw = parseObject(entry.raw_json);
            if (raw == null) continue;
            int fromJson = removeEnchantmentFromEntry(raw, enchantmentId);
            if (fromJson > 0) {
                entry.raw_json = raw.toString();
                entry.functions_json = functions(raw).toString();
                removed += fromJson;
            }
        }
        return removed;
    }

    /** Replaces a resolved #enchantment selector with explicit options minus the selected enchantment. */
    public static int removeEnchantment(LootTableDefinition table, String enchantmentId,
                                         List<String> knownEnchantments) {
        int removed = removeEnchantment(table, enchantmentId);
        if (knownEnchantments == null || knownEnchantments.isEmpty()) return removed;
        for (LootPoolDefinition pool : table.effectivePools()) for (LootEntryDefinition entry : pool.entries) {
            if (entry.detected_enchantment_functions.stream().noneMatch(line -> line.contains(enchantmentId))) continue;
            Set<String> resolved = new LinkedHashSet<>();
            for (String candidate : knownEnchantments) {
                if (!candidate.equals(enchantmentId) && entry.detected_enchantment_functions.stream()
                        .anyMatch(line -> line.contains(candidate))) resolved.add(candidate);
            }
            if (resolved.isEmpty()) continue;
            JsonObject raw = parseObject(entry.raw_json);
            if (raw == null) continue;
            int expanded = expandEnchantmentSelectors(raw, resolved);
            if (expanded > 0) {
                entry.raw_json = raw.toString();
                entry.functions_json = functions(raw).toString();
                removed += expanded;
            }
        }
        return removed;
    }

    private static int expandAffectedTags(LootTableDefinition table, String itemId, LootTablePreview preview) {
        if (preview == null || !preview.available()) return 0;
        Set<String> affectedTags = new LinkedHashSet<>();
        for (LootTablePreview.Entry entry : preview.entries()) {
            if (itemId.equals(entry.itemId()) && entry.sourceReference().startsWith("#")) {
                affectedTags.add(entry.sourceReference());
            }
        }
        if (affectedTags.isEmpty()) return 0;
        int removed = 0;
        for (LootPoolDefinition pool : table.effectivePools()) {
            List<LootEntryDefinition> expandedEntries = new ArrayList<>();
            for (LootEntryDefinition entry : pool.entries) {
                String reference = entry.source_reference;
                if (!"tag".equals(entry.entry_type) || !affectedTags.contains(reference)) {
                    expandedEntries.add(entry);
                    continue;
                }
                Set<String> members = new LinkedHashSet<>();
                for (LootTablePreview.Entry possible : preview.entries()) {
                    if (reference.equals(possible.sourceReference()) && !itemId.equals(possible.itemId())
                            && !possible.itemId().trim().isEmpty()) members.add(possible.itemId());
                }
                for (String member : members) expandedEntries.add(expandTagEntry(entry, member));
                removed++;
            }
            pool.entries.clear();
            pool.entries.addAll(expandedEntries);
        }
        discardEmptyPools(table);
        return removed;
    }

    private static LootEntryDefinition expandTagEntry(LootEntryDefinition source, String itemId) {
        LootEntryDefinition copy = source.copy();
        copy.entry_type = "item";
        copy.item_id = itemId;
        JsonObject raw = parseObject(copy.raw_json);
        if (raw == null) raw = new JsonObject();
        raw.addProperty("type", "minecraft:item");
        raw.addProperty("name", itemId);
        raw.remove("expand");
        copy.raw_json = raw.toString();
        return copy;
    }

    private static int expandEnchantmentSelectors(JsonObject entry, Set<String> resolved) {
        int changed = 0;
        JsonArray functions = functions(entry);
        for (JsonElement element : functions) if (element.isJsonObject()) {
            JsonObject function = element.getAsJsonObject();
            String functionId = string(function, "function");
            if (!"minecraft:enchant_randomly".equals(functionId)
                    && !"minecraft:enchant_with_levels".equals(functionId)) continue;
            JsonElement options = function.get("options");
            boolean unrestricted = options == null || options.isJsonNull();
            boolean tagSelector = options != null && options.isJsonPrimitive()
                    && options.getAsString().startsWith("#");
            if (!unrestricted && !tagSelector) continue;
            JsonArray explicit = new JsonArray();
            resolved.forEach(explicit::add);
            function.add("options", explicit);
            changed++;
        }
        for (JsonElement child : array(entry, "children")) if (child.isJsonObject()) {
            changed += expandEnchantmentSelectors(child.getAsJsonObject(), resolved);
        }
        return changed;
    }

    private static int removeItemFromChildren(JsonObject entry, String itemId) {
        JsonArray children = array(entry, "children");
        if (children.size() == 0) return 0;
        JsonArray kept = new JsonArray();
        int removed = 0;
        for (JsonElement childElement : children) {
            if (!childElement.isJsonObject()) {
                kept.add(childElement);
                continue;
            }
            JsonObject child = childElement.getAsJsonObject();
            String type = string(child, "type").replace("minecraft:", "");
            if ("item".equals(type) && itemId.equals(string(child, "name"))) {
                removed++;
                continue;
            }
            removed += removeItemFromChildren(child, itemId);
            kept.add(child);
        }
        if (removed > 0) entry.add("children", kept);
        return removed;
    }

    private static int removeEnchantmentFromEntry(JsonObject entry, String enchantmentId) {
        int removed = removeEnchantmentFunctions(entry, enchantmentId);
        for (JsonElement child : array(entry, "children")) if (child.isJsonObject()) {
            removed += removeEnchantmentFromEntry(child.getAsJsonObject(), enchantmentId);
        }
        return removed;
    }

    private static int removeEnchantmentFunctions(JsonObject entry, String enchantmentId) {
        JsonArray source = functions(entry);
        if (source.size() == 0) return 0;
        JsonArray kept = new JsonArray();
        int removed = 0;
        for (JsonElement element : source) {
            if (!element.isJsonObject()) {
                kept.add(element);
                continue;
            }
            JsonObject function = element.getAsJsonObject();
            String id = string(function, "function");
            Removal removal = switch (id) {
                case "customloottables:weighted_enchantments" -> removeWeighted(function, enchantmentId);
                case "minecraft:enchant_randomly", "minecraft:enchant_with_levels" ->
                        removeOptions(function, enchantmentId);
                case "minecraft:set_enchantments" -> removeSetEnchantments(function, enchantmentId);
                default -> Removal.unchanged();
            };
            removed += removal.count();
            if (!removal.removeFunction()) kept.add(function);
        }
        if (removed > 0) {
            if (kept.size() == 0) entry.remove("functions"); else entry.add("functions", kept);
        }
        return removed;
    }

    private static Removal removeWeighted(JsonObject function, String enchantmentId) {
        JsonArray options = array(function, "options");
        JsonArray kept = new JsonArray();
        int removed = 0;
        for (JsonElement option : options) {
            if (option.isJsonObject() && enchantmentId.equals(string(option.getAsJsonObject(), "enchantment"))) {
                removed++;
            } else kept.add(option);
        }
        if (removed > 0) function.add("options", kept);
        return new Removal(removed, removed > 0 && kept.size() == 0);
    }

    private static Removal removeOptions(JsonObject function, String enchantmentId) {
        JsonElement options = function.get("options");
        if (options == null || options.isJsonNull()) return Removal.unchanged();
        if (options.isJsonPrimitive()) {
            return enchantmentId.equals(options.getAsString()) ? new Removal(1, true) : Removal.unchanged();
        }
        if (!options.isJsonArray()) return Removal.unchanged();
        JsonArray kept = new JsonArray();
        int removed = 0;
        for (JsonElement option : options.getAsJsonArray()) {
            if (option.isJsonPrimitive() && enchantmentId.equals(option.getAsString())) removed++;
            else kept.add(option);
        }
        if (removed > 0) function.add("options", kept);
        return new Removal(removed, removed > 0 && kept.size() == 0);
    }

    private static Removal removeSetEnchantments(JsonObject function, String enchantmentId) {
        JsonElement enchantments = function.get("enchantments");
        if (enchantments == null || !enchantments.isJsonObject()) return Removal.unchanged();
        JsonObject values = enchantments.getAsJsonObject();
        if (!values.has(enchantmentId)) return Removal.unchanged();
        values.remove(enchantmentId);
        return new Removal(1, values.size() == 0);
    }

    private static void discardEmptyPools(LootTableDefinition table) {
        if (!table.pools.isEmpty()) table.pools.removeIf(pool -> pool.entries.isEmpty());
        if (table.entryCount() == 0) {
            table.mode = "empty";
            table.entries.clear();
            table.pools.clear();
        } else table.mode = "replace";
    }

    private static JsonObject parseObject(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try { return new JsonParser().parse(json).getAsJsonObject(); }
        catch (RuntimeException ignored) { return null; }
    }

    private static JsonArray functions(JsonObject object) { return array(object, "functions"); }

    private static JsonArray array(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    @com.github.bsideup.jabel.Desugar
    private record Removal(int count, boolean removeFunction) {
        private static Removal unchanged() { return new Removal(0, false); }
    }

    private BulkLootTableEditor() { }
}


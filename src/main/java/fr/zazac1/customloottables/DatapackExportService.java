package fr.zazac1.customloottables;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLLoader;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Builds conservative vanilla datapacks without silently changing CLT behaviour. */
public final class DatapackExportService {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9/._-]+");
    private static final Set<String> LEGACY_SAFE_CONDITIONS = Java8.set(
            "minecraft:survives_explosion", "minecraft:random_chance", "minecraft:killed_by_player",
            "minecraft:weather_check", "minecraft:time_check", "minecraft:value_check",
            "minecraft:entity_scores", "minecraft:block_state_property", "minecraft:match_tool"
    );

    private enum Schema { LEGACY, MODERN, DATA_COMPONENTS_26_3 }

    @com.github.bsideup.jabel.Desugar
    public record VersionProfile(String minecraftVersion, int dataMajor, int dataMinor,
                                 boolean formatRange, String lootDirectory, Schema schema) {
        JsonElement formatValue() {
            if (dataMinor <= 0) return new com.google.gson.JsonPrimitive(dataMajor);
            JsonArray value = new JsonArray();
            value.add(dataMajor);
            value.add(dataMinor);
            return value;
        }
    }

    @com.github.bsideup.jabel.Desugar
    public record TableResult(String tableId, String zipPath, JsonObject json,
                              boolean exported, List<String> reasons) { }

    @com.github.bsideup.jabel.Desugar
    public record Analysis(VersionProfile profile, List<TableResult> tables) {
        public long exportableCount() { return tables.stream().filter(TableResult::exported).count(); }
        public long ignoredCount() { return tables.size() - exportableCount(); }
        public List<TableResult> ignored() { return tables.stream().filter(result -> !result.exported())
                .collect(java.util.stream.Collectors.toList()); }
    }

    /** Values are read from the official version metadata bundled with each maintained game JAR. */
    private static final List<VersionProfile> PROFILES = Java8.list(
            new VersionProfile("1.16.5", 6, 0, false, "loot_tables", Schema.LEGACY),
            new VersionProfile("1.18.2", 9, 0, false, "loot_tables", Schema.LEGACY),
            new VersionProfile("1.19.2", 10, 0, false, "loot_tables", Schema.LEGACY),
            new VersionProfile("1.20.1", 15, 0, false, "loot_tables", Schema.LEGACY),
            new VersionProfile("1.21.1", 48, 0, false, "loot_table", Schema.MODERN),
            new VersionProfile("1.21.8", 81, 0, false, "loot_table", Schema.MODERN),
            new VersionProfile("1.21.10", 88, 0, true, "loot_table", Schema.MODERN),
            new VersionProfile("1.21.11", 94, 1, true, "loot_table", Schema.MODERN),
            new VersionProfile("26.1.2", 101, 1, true, "loot_table", Schema.MODERN),
            new VersionProfile("26.2", 107, 1, true, "loot_table", Schema.MODERN),
            new VersionProfile("26.3", 121, 0, true, "loot_table", Schema.DATA_COMPONENTS_26_3)
    );

    public static List<VersionProfile> profiles() { return PROFILES; }

    public static VersionProfile clientProfile() {
        return profile("1.16.5");
    }

    public static VersionProfile profile(String minecraftVersion) {
        return PROFILES.stream().filter(profile -> profile.minecraftVersion().equals(minecraftVersion))
                .findFirst().orElseGet(() -> PROFILES.stream()
                        .filter(profile -> profile.minecraftVersion().equals("1.21.1")).findFirst().orElseThrow(() -> new IllegalStateException("Missing default profile")));
    }

    public static Analysis analyze(List<LootTableDefinition> tables, VersionProfile profile) {
        List<TableResult> results = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (LootTableDefinition table : tables == null ? Java8.<LootTableDefinition>list() : tables) {
            results.add(analyzeTable(table, profile, seen));
        }
        return new Analysis(profile, Java8.listCopy(results));
    }

    private static TableResult analyzeTable(LootTableDefinition table, VersionProfile profile, Set<String> seen) {
        List<String> reasons = new ArrayList<>();
        String id = table == null || table.id == null ? "<missing id>" : table.id.trim();
        String zipPath = "";
        JsonObject output = null;
        String[] parts = splitId(id);
        if (table == null) reasons.add("The table is missing.");
        else {
            if (!table.enabled) reasons.add("The table is disabled.");
            if (parts == null) reasons.add("The loot-table identifier is invalid.");
            else zipPath = "data/" + parts[0] + "/" + profile.lootDirectory() + "/" + parts[1] + ".json";
            if (!seen.add(id)) reasons.add("Another table with the same identifier is already selected.");
            if ("append".equals(table.mode)) {
                reasons.add("Append mode has no exact vanilla datapack equivalent because datapacks replace files.");
            } else if (!"replace".equals(table.mode) && !"empty".equals(table.mode)) {
                reasons.add("The table mode is not supported by vanilla datapacks.");
            }
            if (reasons.isEmpty()) {
                try {
                    output = materializeTable(table, profile, reasons);
                } catch (RuntimeException error) {
                    reasons.add("The table contains malformed preserved JSON: " + safeMessage(error));
                }
            }
        }
        return new TableResult(id, zipPath, output, reasons.isEmpty(), Java8.listCopy(reasons));
    }

    private static JsonObject materializeTable(LootTableDefinition table, VersionProfile profile,
                                               List<String> reasons) {
        JsonObject root = new JsonObject();
        root.addProperty("type", "minecraft:" + normalizedType(table.type));
        JsonArray pools = new JsonArray();
        if (!"empty".equals(table.mode)) {
            int poolIndex = 0;
            for (LootPoolDefinition pool : table.effectivePools()) {
                poolIndex++;
                JsonObject json = materializePool(pool, reasons, poolIndex);
                if (json != null) pools.add(json);
            }
        }
        root.add("pools", pools);
        inspectModel(table, root, profile, reasons);
        if (reasons.isEmpty()) adaptSchema(root, profile, reasons);
        return root;
    }

    private static JsonObject materializePool(LootPoolDefinition pool, List<String> reasons, int poolIndex) {
        JsonObject json;
        if (pool.raw_json != null && !pool.raw_json.trim().isEmpty()) {
            JsonElement parsed = new JsonParser().parse(pool.raw_json);
            if (!parsed.isJsonObject()) throw new IllegalArgumentException("Pool " + poolIndex + " is not an object");
            json = LootTableInjector.materializePoolJson(pool);
        } else {
            json = new JsonObject();
            json.add("rolls", parseProvider(pool.rolls_json, pool.rolls));
            json.add("bonus_rolls", parseProvider(pool.bonus_rolls_json, pool.bonus_rolls));
            JsonArray entries = new JsonArray();
            for (LootEntryDefinition entry : pool.entries) if (entry != null && entry.enabled) {
                entries.add(materializeEntry(entry));
            }
            json.add("entries", entries);
            addArray(json, "conditions", pool.conditions_json);
            if (hasArrayValues(pool.functions_json)) {
                reasons.add("Pool " + poolIndex + " uses detached functions that cannot be reproduced exactly.");
            }
        }
        return json;
    }

    private static JsonObject materializeEntry(LootEntryDefinition entry) {
        if (entry.raw_json != null && !entry.raw_json.trim().isEmpty()) {
            JsonElement parsed = new JsonParser().parse(entry.raw_json);
            if (!parsed.isJsonObject()) throw new IllegalArgumentException("An entry is not an object");
        }
        return LootTableInjector.materializeEntryJson(entry);
    }

    private static JsonElement parseProvider(String json, Number fallback) {
        try { return new JsonParser().parse(json == null || json.trim().isEmpty() ? fallback.toString() : json); }
        catch (RuntimeException ignored) { return new com.google.gson.JsonPrimitive(fallback); }
    }

    private static void addArray(JsonObject object, String key, String json) {
        if (!hasArrayValues(json)) return;
        JsonElement parsed = new JsonParser().parse(json);
        if (!parsed.isJsonArray()) throw new IllegalArgumentException(key + " is not an array");
        object.add(key, new JsonParser().parse(parsed.toString()));
    }

    private static boolean hasArrayValues(String json) {
        if (json == null || json.trim().isEmpty()) return false;
        JsonElement parsed = new JsonParser().parse(json);
        return !parsed.isJsonArray() || parsed.getAsJsonArray().size() != 0;
    }

    private static void inspectModel(LootTableDefinition table, JsonObject root, VersionProfile profile,
                                     List<String> reasons) {
        int poolIndex = 0;
        for (LootPoolDefinition pool : table.effectivePools()) {
            poolIndex++;
            int entryIndex = 0;
            for (LootEntryDefinition entry : pool.entries) {
                entryIndex++;
                if (entry == null || !entry.enabled) continue;
                String where = "Pool " + poolIndex + ", entry " + entryIndex + ": ";
                if (entry.stack_data != null && !entry.stack_data.trim().isEmpty()) {
                    reasons.add(where + "custom item components cannot be exported losslessly.");
                }
                if (entry.source_reference != null && !entry.source_reference.trim().isEmpty()) {
                    reasons.add(where + "the Custom Item source reference has no vanilla datapack equivalent.");
                }
                if (entry.enchantments != null && !entry.enchantments.isEmpty()) {
                    reasons.add(where + "weighted enchantments use a Custom Loot Tables-only function.");
                }
                if ("item".equals(entry.entry_type) && !isMinecraftId(entry.item_id)) {
                    reasons.add(where + "the item " + entry.item_id + " is not available to a vanilla client.");
                }
            }
        }
        inspectJson(root, reasons);
        if (profile.schema() == Schema.DATA_COMPONENTS_26_3 && containsKey(root, "conditions")) {
            reasons.add("Minecraft 26.3 changed condition composition; this table cannot be converted exactly.");
        }
    }

    private static void inspectJson(JsonElement element, List<String> reasons) {
        if (element == null || element.isJsonNull() || element.isJsonPrimitive()) return;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) inspectJson(child, reasons);
            return;
        }
        JsonObject object = element.getAsJsonObject();
        for (String control : Java8.list("condition", "function", "type")) {
            JsonElement value = object.get(control);
            if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                String id = value.getAsString();
                if (id.contains(":") && !id.startsWith("minecraft:")) {
                    reasons.add("The non-vanilla " + control + " " + id + " is not datapack-compatible.");
                }
            }
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) inspectJson(entry.getValue(), reasons);
    }

    private static void adaptSchema(JsonObject root, VersionProfile profile, List<String> reasons) {
        if (profile.schema() == Schema.LEGACY) adaptLegacyConditions(root, reasons);
        else if (profile.schema() == Schema.DATA_COMPONENTS_26_3) adapt26_3Modifiers(root);
        if ("1.16.5".equals(profile.minecraftVersion())) adaptLegacyMaps(root, reasons);
    }

    private static void adaptLegacyMaps(JsonElement root, List<String> reasons) {
        visitObjects(root, object -> {
            if (!object.has("function") || !"minecraft:exploration_map".equals(object.get("function").getAsString())) return;
            if (object.has("destination")) {
                String destination = object.get("destination").isJsonPrimitive() ? object.get("destination").getAsString() : "";
                boolean tagged = destination.startsWith("#");
                if (tagged) destination = destination.substring(1);
                switch (destination) {
                    case "minecraft:on_treasure_maps": destination = "minecraft:buried_treasure"; tagged = false; break;
                    case "minecraft:on_woodland_explorer_maps": destination = "minecraft:mansion"; tagged = false; break;
                    case "minecraft:on_ocean_explorer_maps": destination = "minecraft:monument"; tagged = false; break;
                    case "minecraft:on_jungle_explorer_maps": destination = "minecraft:jungle_pyramid"; tagged = false; break;
                    case "minecraft:on_swamp_explorer_maps": destination = "minecraft:swamp_hut"; tagged = false; break;
                    default: break;
                }
                if (tagged || !Java8.set("minecraft:buried_treasure", "minecraft:mansion", "minecraft:monument", "minecraft:jungle_pyramid",
                        "minecraft:desert_pyramid", "minecraft:swamp_hut", "minecraft:igloo", "minecraft:village", "minecraft:pillager_outpost",
                        "minecraft:mineshaft", "minecraft:ruined_portal", "minecraft:shipwreck", "minecraft:ocean_ruin", "minecraft:fortress",
                        "minecraft:bastion_remnant", "minecraft:nether_fossil", "minecraft:stronghold", "minecraft:endcity").contains(destination)) {
                    reasons.add("The exploration-map destination requires the mod's structure-tag/variant resolver and cannot be exported losslessly to vanilla 1.16.5.");
                } else object.addProperty("destination", destination.substring("minecraft:".length()));
            }
            if (object.has("decoration")) {
                String decoration = object.get("decoration").getAsString();
                try { object.addProperty("decoration", LegacyExplorationMapLootFunction.decoration(decoration).name().toLowerCase(Locale.ROOT)); }
                catch (RuntimeException error) { reasons.add("The map decoration does not exist in Minecraft 1.16.5: " + decoration); }
            }
        });
    }

    private static void adaptLegacyConditions(JsonElement element, List<String> reasons) {
        visitObjects(element, object -> {
            JsonElement conditionId = object.get("condition");
            if (conditionId == null || !conditionId.isJsonPrimitive()) return;
            String id = conditionId.getAsString();
            if (!LEGACY_SAFE_CONDITIONS.contains(id)) {
                reasons.add("Condition " + id + " cannot be converted safely to the selected older version.");
                return;
            }
            if (!"minecraft:match_tool".equals(id) || !object.has("predicate")) return;
            JsonObject predicate = object.getAsJsonObject("predicate");
            JsonObject predicates = predicate.has("predicates") && predicate.get("predicates").isJsonObject()
                    ? predicate.getAsJsonObject("predicates") : null;
            if (predicates == null || !predicates.has("minecraft:enchantments")) return;
            JsonArray legacy = new JsonArray();
            for (JsonElement item : predicates.getAsJsonArray("minecraft:enchantments")) {
                JsonObject source = item.getAsJsonObject();
                JsonObject converted = new JsonParser().parse(source.toString()).getAsJsonObject();
                if (converted.has("enchantments")) {
                    converted.add("enchantment", converted.remove("enchantments"));
                }
                legacy.add(converted);
            }
            predicate.remove("predicates");
            predicate.add("enchantments", legacy);
        });
    }

    private static void adapt26_3Modifiers(JsonElement element) {
        visitObjects(element, object -> {
            // A sequence function keeps its own function list. A sequence loot entry
            // has children and still needs its attached functions converted to a modifier.
            JsonElement kind = object.get("type");
            if (kind != null && kind.isJsonPrimitive()
                    && ("minecraft:sequence".equals(kind.getAsString()) || "sequence".equals(kind.getAsString()))
                    && !object.has("children")) return;
            JsonElement functions = object.remove("functions");
            if (functions != null && functions.isJsonArray()) {
                JsonArray modifiers = functions.getAsJsonArray();
                visitObjects(modifiers, function -> {
                    JsonElement id = function.remove("function");
                    if (id != null) function.add("type", id);
                });
                object.add("modifier", modifiers);
            }
        });
    }

    private static void visitObjects(JsonElement element, Consumer<JsonObject> visitor) {
        if (element == null || element.isJsonNull() || element.isJsonPrimitive()) return;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) visitObjects(child, visitor);
            return;
        }
        JsonObject object = element.getAsJsonObject();
        visitor.accept(object);
        for (JsonElement child : jsonValues(object)) visitObjects(child, visitor);
    }

    private static boolean containsKey(JsonElement element, String key) {
        if (element == null || element.isJsonNull() || element.isJsonPrimitive()) return false;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) if (containsKey(child, key)) return true;
            return false;
        }
        JsonObject object = element.getAsJsonObject();
        if (object.has(key)) return true;
        for (JsonElement child : jsonValues(object)) if (containsKey(child, key)) return true;
        return false;
    }

    public static void exportZip(Analysis analysis, Path selectedPath, String packName,
                                 String description) throws IOException {
        Path destination = selectedPath.toString().toLowerCase(Locale.ROOT).endsWith(".zip")
                ? selectedPath : selectedPath.resolveSibling(selectedPath.getFileName() + ".zip");
        if (destination.getParent() != null) Files.createDirectories(destination.getParent());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(destination), StandardCharsets.UTF_8)) {
            write(zip, "pack.mcmeta", GSON.toJson(packMetadata(analysis.profile(), description)));
            for (TableResult table : analysis.tables()) if (table.exported()) {
                write(zip, table.zipPath(), GSON.toJson(table.json()));
            }
            write(zip, "CREDITS.txt", credits(packName, analysis.profile()));
            write(zip, "LICENSE.txt", projectLicense());
            write(zip, "EXPORT_REPORT.txt", report(analysis, packName, description));
        }
    }

    static JsonObject packMetadata(VersionProfile profile, String description) {
        JsonObject root = new JsonObject();
        JsonObject pack = new JsonObject();
        pack.addProperty("description", description == null || description.trim().isEmpty()
                ? "Exported with Custom Loot Tables" : description.trim());
        if (profile.formatRange()) {
            pack.add("min_format", profile.formatValue());
            pack.addProperty("max_format", profile.dataMajor());
        } else pack.addProperty("pack_format", profile.dataMajor());
        root.add("pack", pack);
        return root;
    }

    public static String report(Analysis analysis, String packName, String description) {
        StringBuilder report = new StringBuilder();
        report.append("Custom Loot Tables datapack export\n")
                .append("Pack: ").append(packName).append('\n')
                .append("Description: ").append(description).append('\n')
                .append("Minecraft: ").append(analysis.profile().minecraftVersion()).append('\n')
                .append("Exported: ").append(analysis.exportableCount()).append('\n')
                .append("Ignored: ").append(analysis.ignoredCount()).append("\n\n");
        for (TableResult table : analysis.tables()) {
            report.append(table.exported() ? "[EXPORTED] " : "[IGNORED] ").append(table.tableId()).append('\n');
            for (String reason : table.reasons()) report.append("  - ").append(reason).append('\n');
        }
        return report.toString();
    }

    private static String credits(String packName, VersionProfile profile) {
        return packName + "\nGenerated by Custom Loot Tables by Zazac1.\nTarget Minecraft version: "
                + profile.minecraftVersion() + "\nhttps://github.com/Zazac1/Custom-Loot-Tables\n";
    }

    private static String projectLicense() {
        for (String name : Java8.list("LICENSE_customloottables", "LICENSE", "LICENSE.txt")) {
            try (var stream = DatapackExportService.class.getResourceAsStream("/" + name)) {
                if (stream != null) return new String(Java8.readAllBytes(stream), StandardCharsets.UTF_8);
            } catch (IOException ignored) { }
        }
        return "MIT License\n\nCopyright (c) 2026 Zazac1\n\nSee the Custom Loot Tables project for the full license.";
    }

    private static void write(ZipOutputStream zip, String name, String content) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        zip.putNextEntry(entry);
        OutputStreamWriter writer = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
        writer.write(content);
        writer.flush();
        zip.closeEntry();
    }

    public static String safeFileName(String value) {
        String safe = value == null ? "Custom-Loot-Tables" : value.trim()
                .replaceAll("[^A-Za-z0-9._-]+", "-").replaceAll("^-+|-+$", "");
        return safe.trim().isEmpty() ? "Custom-Loot-Tables" : safe;
    }

    private static String normalizedType(String type) {
        String normalized = type == null ? "generic" : type.toLowerCase(Locale.ROOT);
        return Java8.set("chest", "block", "entity", "fishing", "gift", "generic").contains(normalized)
                ? normalized : "generic";
    }

    private static String[] splitId(String id) {
        if (id == null) return null;
        int separator = id.indexOf(':');
        String namespace = separator < 0 ? "minecraft" : id.substring(0, separator);
        String path = separator < 0 ? id : id.substring(separator + 1);
        if (!NAMESPACE.matcher(namespace).matches() || !PATH.matcher(path).matches()
                || path.trim().isEmpty() || path.startsWith("/") || path.endsWith("/")
                || path.contains("..") || path.contains("//")) return null;
        return new String[]{namespace, path};
    }

    private static boolean isMinecraftId(String id) {
        return id != null && (id.startsWith("minecraft:") || !id.contains(":"));
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }

    private static List<JsonElement> jsonValues(JsonObject object) {
        List<JsonElement> values = new ArrayList<>();
        for (java.util.Map.Entry<String, JsonElement> entry : object.entrySet()) values.add(entry.getValue());
        return values;
    }

    private DatapackExportService() { }
}



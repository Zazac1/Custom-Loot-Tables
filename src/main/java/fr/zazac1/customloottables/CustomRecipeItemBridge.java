package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Optional, JSON-only bridge to Custom Recipes' saved full-stack item library. */
public final class CustomRecipeItemBridge {
    public static final String PREFIX = "customrecipe:custom_item/";
    public static final String REFERENCE_PREFIX = PREFIX;
    private static final int MAX_CONFIG_BYTES = 8 * 1024 * 1024;
    private static final Path PATH = configPath();
    private static long stamp = Long.MIN_VALUE;
    private static List<Entry> cached = List.of();

    private static Path configPath() {
        String testDirectory = System.getProperty("customloottables.testConfigDir");
        if (testDirectory != null && !testDirectory.isBlank()) {
            return Path.of(testDirectory).resolve("customrecipe.json");
        }
        return FMLPaths.CONFIGDIR.get().resolve("customrecipe.json");
    }

    public record Entry(String reference, String name, String itemId, String stackData) {}

    public record SavedItem(String sourceReference, String name, String itemId, String stackData) {
        public void copyTo(LootEntryDefinition entry) {
            entry.item_id = itemId;
            entry.stack_data = stackData;
            entry.custom_item_name = name;
            entry.source_reference = sourceReference;
        }
    }

    public static List<SavedItem> load() {
        return entries().stream().map(entry -> new SavedItem(
                entry.reference(), entry.name(), entry.itemId(), entry.stackData())).toList();
    }

    static List<SavedItem> load(Path path) {
        if (!Files.isRegularFile(path)) return List.of();
        try {
            if (Files.size(path) > MAX_CONFIG_BYTES) return List.of();
            JsonElement rootElement = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (!rootElement.isJsonObject()) return List.of();
            JsonArray items = rootElement.getAsJsonObject().getAsJsonArray("custom_items");
            if (items == null) return List.of();
            List<SavedItem> result = new ArrayList<>();
            for (JsonElement element : items) {
                if (!element.isJsonObject()) continue;
                JsonObject object = element.getAsJsonObject();
                String id = string(object, "id");
                String itemId = string(object, "item_id");
                String stackData = string(object, "stack_data");
                if (id.isBlank() || itemId.isBlank() || stackData.isBlank()) continue;
                String name = string(object, "name");
                result.add(new SavedItem(REFERENCE_PREFIX + id, name.isBlank() ? id : name, itemId, stackData));
            }
            return List.copyOf(result);
        } catch (IOException | RuntimeException ignored) {
            return List.of();
        }
    }

    public static long sourceRevision() { return modified(); }

    public static synchronized List<Entry> entries() {
        long current = modified();
        if (current == stamp) return cached;
        stamp = current;
        if (current < 0) return cached = List.of();
        List<Entry> result = new ArrayList<>();
        try {
            JsonObject root = JsonParser.parseString(Files.readString(PATH, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonElement values = root.get("custom_items");
            if (values != null && values.isJsonArray()) values.getAsJsonArray().forEach(value -> {
                if (!value.isJsonObject()) return;
                JsonObject object = value.getAsJsonObject();
                String id = string(object, "id");
                String itemId = string(object, "item_id");
                if (!id.isBlank() && ResourceLocation.tryParse(itemId) != null) {
                    result.add(new Entry(PREFIX + id, string(object, "name"), itemId, string(object, "stack_data")));
                }
            });
        } catch (Exception error) {
            CustomLootTablesMod.LOGGER.warn("Could not read optional Custom Recipes item library {}", PATH, error);
        }
        return cached = List.copyOf(result);
    }

    public static Entry find(String reference) {
        if (reference == null || !reference.startsWith(PREFIX)) return null;
        return entries().stream().filter(entry -> entry.reference().equals(reference)).findFirst().orElse(null);
    }

    public static void copyTo(Entry source, LootEntryDefinition target) {
        target.item_id = source.itemId();
        target.stack_data = source.stackData();
        target.custom_item_name = source.name();
        target.source_reference = source.reference();
    }

    public static ItemStack stack(LootEntryDefinition entry, HolderLookup.Provider registries) {
        if (entry == null) return ItemStack.EMPTY;
        ItemStack decoded = decode(entry.stack_data, registries);
        return decoded.isEmpty() ? fallback(entry.item_id) : decoded;
    }

    public static ItemStack stack(Entry entry, HolderLookup.Provider registries) {
        if (entry == null) return ItemStack.EMPTY;
        ItemStack decoded = decode(entry.stackData(), registries);
        return decoded.isEmpty() ? fallback(entry.itemId()) : decoded;
    }

    private static ItemStack decode(String data, HolderLookup.Provider registries) {
        if (data == null || data.isBlank() || registries == null) return ItemStack.EMPTY;
        try {
            return ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), JsonParser.parseString(data))
                    .result().orElse(ItemStack.EMPTY);
        } catch (RuntimeException ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static ItemStack fallback(String value) {
        ResourceLocation id = ResourceLocation.tryParse(value);
        return id != null && BuiltInRegistries.ITEM.containsKey(id) && BuiltInRegistries.ITEM.get(id) != Items.AIR
                ? new ItemStack(BuiltInRegistries.ITEM.get(id)) : ItemStack.EMPTY;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString().strip() : "";
    }

    private static long modified() {
        try { return Files.exists(PATH) ? Files.getLastModifiedTime(PATH).toMillis() : -1; }
        catch (Exception ignored) { return -1; }
    }

    private CustomRecipeItemBridge() {}
}





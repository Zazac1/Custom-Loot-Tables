package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraftforge.fml.loading.FMLPaths;

/** Optional, dependency-free reader for Custom Recipes' saved full-stack library. */
public final class CustomRecipeItemBridge {
    private static final Path PATH = resolveConfigPath();
    private static long cachedStamp = Long.MIN_VALUE;
    private static List<SavedItem> cached = Collections.emptyList();

    private static Path resolveConfigPath() {
        Path configDirectory = FMLPaths.CONFIGDIR.get();
        if (configDirectory != null) return configDirectory.resolve("customrecipe.json");
        return java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"),
                "customloottables-tests", "customrecipe.json");
    }

    public static synchronized List<SavedItem> customItems() {
        long stamp = stamp();
        if (stamp == cachedStamp) return cached;
        cachedStamp = stamp;
        cached = Collections.unmodifiableList(load());
        return cached;
    }

    private static long stamp() {
        try { return Files.exists(PATH) ? Files.getLastModifiedTime(PATH).toMillis() ^ Files.size(PATH) : -1L; }
        catch (Exception ignored) { return -1L; }
    }

    private static List<SavedItem> load() {
        List<SavedItem> result = new ArrayList<>();
        try {
            if (!Files.isRegularFile(PATH) || Files.size(PATH) > 8_000_000L) return result;
            JsonObject root = new JsonParser().parse(new String(Files.readAllBytes(PATH), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray items = root.has("custom_items") && root.get("custom_items").isJsonArray()
                    ? root.getAsJsonArray("custom_items") : new JsonArray();
            for (JsonElement element : items) {
                if (!element.isJsonObject()) continue;
                JsonObject object = element.getAsJsonObject();
                String id = string(object, "id");
                String data = string(object, "stack_data");
                String itemId = string(object, "item_id");
                ItemStack stack = decodeStack(data, itemId);
                if (stack.isEmpty()) continue;
                String name = string(object, "name");
                if (name.trim().isEmpty()) name = stack.getHoverName().getString();
                ResourceLocation resolved = Registry.ITEM.getKey(stack.getItem());
                if (resolved != null) itemId = resolved.toString();
                result.add(new SavedItem(itemId, data, name, "customrecipe:custom_item/" + id, stack));
            }
        } catch (Exception ignored) { }
        return result;
    }

    private static String string(JsonObject object, String key) {
        try { return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : ""; }
        catch (RuntimeException ignored) { return ""; }
    }

    public static ItemStack stackFor(LootEntryDefinition entry) {
        return entry == null ? ItemStack.EMPTY : decodeStack(entry.stack_data, entry.item_id);
    }

    static ItemStack decodeStack(String data, String fallbackId) {
        if (data != null && !data.trim().isEmpty()) {
            try {
                ItemStack stack = ItemStack.of(JsonToNBT.parseTag(data));
                if (!stack.isEmpty()) { stack.setCount(1); return stack; }
            } catch (Exception ignored) { }
        }
        ResourceLocation id = ResourceLocation.tryParse(fallbackId == null ? "" : fallbackId);
        if (id != null && Registry.ITEM.containsKey(id) && Registry.ITEM.get(id) != Items.AIR) {
            return new ItemStack(Registry.ITEM.get(id));
        }
        return ItemStack.EMPTY;
    }

    public static final class SavedItem {
        public final String itemId;
        public final String stackData;
        public final String name;
        public final String sourceReference;
        public final ItemStack stack;

        SavedItem(String itemId, String stackData, String name, String sourceReference, ItemStack stack) {
            this.itemId = itemId;
            this.stackData = stackData;
            this.name = name;
            this.sourceReference = sourceReference;
            this.stack = stack.copy();
        }

        public LootEntryDefinition entry() {
            LootEntryDefinition entry = new LootEntryDefinition();
            entry.item_id = itemId;
            entry.stack_data = stackData;
            entry.custom_item_name = name;
            entry.source_reference = sourceReference;
            return entry;
        }
    }

    private CustomRecipeItemBridge() { }
}

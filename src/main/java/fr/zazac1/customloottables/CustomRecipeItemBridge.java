package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Optional, file-only bridge to Custom Recipes. Keeping this adapter independent of its classes
 * lets Custom Loot Tables run normally when the other mod is absent.
 */
public final class CustomRecipeItemBridge {
    public static final String REFERENCE_PREFIX = "customrecipe:custom_item/";
    private static final int MAX_CONFIG_BYTES = 8 * 1024 * 1024;

    public record SavedItem(String sourceReference, String name, String itemId, String stackData) {
        public void copyTo(LootEntryDefinition entry) {
            entry.item_id = itemId;
            entry.stack_data = stackData;
            entry.custom_item_name = name;
            entry.source_reference = sourceReference;
        }
    }

    public static List<SavedItem> load() {
        return load(configPath());
    }

    public static long sourceRevision() {
        Path path = configPath();
        try {
            return Files.isRegularFile(path) ? Files.getLastModifiedTime(path).toMillis() ^ Files.size(path) : 0L;
        } catch (IOException ignored) {
            return 0L;
        }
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

    public static ItemStack stackFor(LootEntryDefinition entry) {
        return entry == null ? ItemStack.EMPTY : decodeStack(entry.stack_data, entry.item_id);
    }

    static ItemStack decodeStack(String data, String fallbackId) {
        if (data != null && !data.isBlank()) {
            try {
                ItemStack stack = ItemStack.of(TagParser.parseTag(data));
                if (!stack.isEmpty()) {
                    stack.setCount(1);
                    return stack;
                }
            } catch (Exception ignored) { }
        }
        ResourceLocation id = ResourceLocation.tryParse(fallbackId == null ? "" : fallbackId);
        if (id == null) return ItemStack.EMPTY;
        var item = BuiltInRegistries.ITEM.get(id);
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve("customrecipe.json");
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || !value.isJsonPrimitive() ? "" : value.getAsString().strip();
    }

    private CustomRecipeItemBridge() {}
}



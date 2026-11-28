package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraft.util.registry.Registry;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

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

    @com.github.bsideup.jabel.Desugar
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
            return Files.isRegularFile(path) ? Files.getLastModifiedTime(path).toMillis() * 31L + Files.size(path) : 0L;
        } catch (IOException ignored) {
            return 0L;
        }
    }

    static List<SavedItem> load(Path path) {
        if (!Files.isRegularFile(path)) return Java8.list();
        try {
            if (Files.size(path) > MAX_CONFIG_BYTES) return Java8.list();
            JsonElement rootElement = new JsonParser().parse(Java8.readString(path, StandardCharsets.UTF_8));
            if (!rootElement.isJsonObject()) return Java8.list();
            JsonArray items = rootElement.getAsJsonObject().getAsJsonArray("custom_items");
            if (items == null) return Java8.list();
            List<SavedItem> result = new ArrayList<>();
            for (JsonElement element : items) {
                if (!element.isJsonObject()) continue;
                JsonObject object = element.getAsJsonObject();
                String id = string(object, "id");
                String itemId = string(object, "item_id");
                String stackData = string(object, "stack_data");
                if (Java8.isBlank(id) || Java8.isBlank(itemId) || Java8.isBlank(stackData)) continue;
                String name = string(object, "name");
                result.add(new SavedItem(REFERENCE_PREFIX + id, Java8.isBlank(name) ? id : name, itemId, stackData));
            }
            return Java8.listCopy(result);
        } catch (IOException | RuntimeException ignored) {
            return Java8.list();
        }
    }

    public static ItemStack stackFor(LootEntryDefinition entry) {
        return entry == null ? ItemStack.EMPTY : decodeStack(entry.stack_data, entry.item_id);
    }

    static ItemStack decodeStack(String data, String fallbackId) {
        if (data != null && !data.trim().isEmpty()) {
            try {
                ItemStack stack = ItemStack.of(JsonToNBT.parseTag(data));
                if (!stack.isEmpty()) {
                    stack.setCount(1);
                    return stack;
                }
            } catch (Exception ignored) { }
        }
        ResourceLocation id = ResourceLocation.tryParse(fallbackId == null ? "" : fallbackId);
        if (id == null) return ItemStack.EMPTY;
        var item = Registry.ITEM.get(id);
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static Path configPath() {
        Path directory = FMLPaths.CONFIGDIR.get();
        if (directory == null) directory = java.nio.file.Paths.get(System.getProperty("customloottables.testConfigDir", System.getProperty("java.io.tmpdir")));
        return directory.resolve("customrecipe.json");
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || !value.isJsonPrimitive() ? "" : Java8.strip(value.getAsString());
    }

    private CustomRecipeItemBridge() {}
}

package fr.zazac1.customloottables;

import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.loot.Deserializers;
import net.minecraft.world.level.storage.loot.LootTable;

/** Lazily parses the authoritative server datapack resources after each reload. */
public final class LootTablePreviewService {
    private static final Gson GSON = new Gson();
    private static final Gson LOOT_GSON = Deserializers.createLootTableSerializer().create();
    private static final Map<String, LootTablePreview> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, LootTablePreview> ORIGINAL_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, String> EFFECTIVE_TABLES = new ConcurrentHashMap<>();
    private static volatile ResourceManager resources;

    public static void refresh(ResourceManager manager) {
        resources = manager;
        CACHE.clear();
        ORIGINAL_CACHE.clear();
        EFFECTIVE_TABLES.clear();
        RuntimeLootObservationService.clear();
    }

    public static void registerEffective(ResourceLocation id, LootTable table) {
        if (id == null || table == null) return;
        try {
            EFFECTIVE_TABLES.put(id.toString(), LOOT_GSON.toJson(table));
        } catch (RuntimeException error) {
            CustomLootTablesMod.LOGGER.warn("Could not serialize effective loot table {}.", id, error);
            EFFECTIVE_TABLES.remove(id.toString());
        }
        invalidate(id.toString());
        ORIGINAL_CACHE.remove(id.toString());
    }

    public static LootTablePreview preview(String id) {
        if (id == null || id.length() > 512 || ResourceLocation.tryParse(id) == null) return LootTablePreview.unavailable(id == null ? "" : id);
        return CACHE.computeIfAbsent(id, key -> LootTablePreviewParser.parse(key, new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String tableId) {
                String effective = EFFECTIVE_TABLES.get(tableId);
                return effective == null ? read(tableId, "loot_tables") : Optional.of(effective);
            }
            @Override public Optional<String> itemTag(String tagId) { return read(tagId, "tags/items"); }
        }));
    }

    public static LootTablePreview originalPreview(String id) {
        if (id == null || id.length() > 512 || ResourceLocation.tryParse(id) == null) {
            return LootTablePreview.unavailable(id == null ? "" : id);
        }
        return ORIGINAL_CACHE.computeIfAbsent(id, key -> LootTablePreviewParser.parse(key,
                new LootTablePreviewParser.ResourceReader() {
                    @Override public Optional<String> lootTable(String tableId) { return read(tableId, "loot_tables"); }
                    @Override public Optional<String> itemTag(String tagId) { return read(tagId, "tags/items"); }
                }));
    }

    public static Optional<String> effectiveJson(String id) {
        return Optional.ofNullable(id == null ? null : EFFECTIVE_TABLES.get(id));
    }

    public static void invalidate(String id) {
        if (id != null) CACHE.remove(id);
    }

    private static Optional<String> read(String id, String folder) {
        ResourceManager manager = resources;
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (manager == null || parsed == null) return Optional.empty();
        ResourceLocation resourceId = new ResourceLocation(parsed.getNamespace(), folder + "/" + parsed.getPath() + ".json");
        try {
            var resource = manager.getResource(resourceId).orElse(null);
            if (resource == null) return Optional.empty();
            try (var input = resource.open()) {
                return Optional.of(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) { return Optional.empty(); }
    }

    public static String toJson(LootTablePreview preview) { return GSON.toJson(preview); }
    public static LootTablePreview fromJson(String json) {
        try { return GSON.fromJson(json, LootTablePreview.class); }
        catch (RuntimeException ignored) { return null; }
    }
    private LootTablePreviewService() {}
}

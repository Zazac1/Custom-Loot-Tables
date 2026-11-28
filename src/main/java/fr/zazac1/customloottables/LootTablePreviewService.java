package fr.zazac1.customloottables;

import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.loot.LootSerializers;
import net.minecraft.loot.LootTable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.resources.IResourceManager;
import fr.zazac1.customloottables.client.compat.LegacyResources;

/** Lazily parses the authoritative server datapack resources after each reload. */
public final class LootTablePreviewService {
    private static final Gson GSON = new Gson();
    private static final Gson LOOT_GSON = LootSerializers.createLootTableSerializer().create();
    private static final Map<String, LootTablePreview> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, LootTablePreview> ORIGINAL_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, String> EFFECTIVE_TABLES = new ConcurrentHashMap<>();
    private static volatile IResourceManager resources;

    public static void refresh(IResourceManager manager) {
        resources = manager;
        CACHE.clear();
        ORIGINAL_CACHE.clear();
        EFFECTIVE_TABLES.clear();
        RuntimeLootObservationService.clear();
    }

    public static void registerEffective(ResourceLocation id, LootTable table) {
        if (id == null || table == null) return;
        try { EFFECTIVE_TABLES.put(id.toString(), LOOT_GSON.toJson(table)); }
        catch (RuntimeException error) { EFFECTIVE_TABLES.remove(id.toString()); }
        CACHE.remove(id.toString()); ORIGINAL_CACHE.remove(id.toString());
    }

    public static LootTablePreview preview(String id) {
        if (id == null || id.length() > 512 || ResourceLocation.tryParse(id) == null) return LootTablePreview.unavailable(id == null ? "" : id);
        return CACHE.computeIfAbsent(id, key -> {
            LootTablePreviewParser.ResourceReader reader = reader();
            String effective = EFFECTIVE_TABLES.get(key);
            LootTablePreview parsed = effective == null ? LootTablePreviewParser.parse(key, reader)
                    : LootTablePreviewParser.parseEffective(key, effective, reader, reader, "loaded");
            Set<String> represented = parsed.entries().stream().map(LootTablePreview.Entry::itemId).collect(Collectors.toSet());
            List<LootTablePreview.RuntimeEntry> runtime = RuntimeLootObservationService.observations(key).stream()
                    .map(item -> new LootTablePreview.RuntimeEntry(item.itemId(), item.observations(), item.maxCount(), represented.contains(item.itemId())))
                    .collect(Collectors.toList());
            return new LootTablePreview(parsed.tableId(), parsed.type(), parsed.poolRolls(), parsed.entries(), parsed.conditional(), parsed.dynamic(), parsed.available(), parsed.pools(), parsed.source(), parsed.rawJson(), runtime);
        });
    }

    public static LootTablePreview originalPreview(String id) {
        if (id == null || id.length() > 512 || ResourceLocation.tryParse(id) == null) return LootTablePreview.unavailable(id == null ? "" : id);
        return ORIGINAL_CACHE.computeIfAbsent(id, key -> LootTablePreviewParser.parse(key, reader()));
    }

    public static Optional<String> effectiveJson(String id) { return Optional.ofNullable(id == null ? null : EFFECTIVE_TABLES.get(id)); }
    public static void invalidate(String id) { if (id != null) CACHE.remove(id); }

    private static LootTablePreviewParser.ResourceReader reader() {
        return new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String tableId) { return read(tableId, "loot_tables"); }
            @Override public Optional<String> itemTag(String tagId) { return read(tagId, "tags/items"); }
        };
    }

    private static Optional<String> read(String id, String folder) {
        IResourceManager manager = resources;
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (manager == null || parsed == null) return Optional.empty();
        ResourceLocation resourceId = new ResourceLocation(parsed.getNamespace(), folder + "/" + parsed.getPath() + ".json");
        try {
            var resource = LegacyResources.getResource(manager, resourceId).orElse(null);
            if (resource == null) return Optional.empty();
            try (var input = resource.getInputStream()) {
                return Optional.of(new String(fr.zazac1.customloottables.Java8.readAllBytes(input), StandardCharsets.UTF_8));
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

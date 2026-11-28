package fr.zazac1.customloottables;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.ResourceLocation;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.List;
import java.util.stream.Collectors;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Lazily parses the authoritative server datapack resources after each reload. */
public final class LootTablePreviewService {
    private static final Gson GSON = new Gson();
    private static final Map<String, LootTablePreview> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, LootTablePreview> ORIGINAL_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, String> EFFECTIVE_TABLES = new ConcurrentHashMap<>();
    private static final Map<String, LootTable> EFFECTIVE_TABLE_OBJECTS = new ConcurrentHashMap<>();
    private static final Map<String, String> TABLE_SOURCES = new ConcurrentHashMap<>();
    private static volatile ResourceManager resources;
    private static volatile HolderLookup.Provider snapshotRegistries;

    public static void refresh(ResourceManager manager) {
        resources = manager;
        snapshotRegistries = null;
        EFFECTIVE_TABLES.clear();
        EFFECTIVE_TABLE_OBJECTS.clear();
        TABLE_SOURCES.clear();
        CACHE.clear();
        ORIGINAL_CACHE.clear();
        RuntimeLootObservationService.clear();
    }

    /** Captures the post-Fabric registry rather than the pre-callback datapack JSON. */
    public static void refresh(ResourceManager manager, Registry<LootTable> registry,
                               HolderLookup.Provider registries,
                               Map<String, String> tableSources) {
        resources = manager;
        snapshotRegistries = registries;
        RuntimeLootObservationService.clear();
        EFFECTIVE_TABLES.clear();
        EFFECTIVE_TABLE_OBJECTS.clear();
        TABLE_SOURCES.clear();
        if (tableSources != null) TABLE_SOURCES.putAll(tableSources);
        if (registry != null) {
            registry.entrySet().forEach(entry -> {
                String id = entry.getKey().location().toString();
                RuntimeLootObservationService.registerLoadedTable(entry.getKey().location(), entry.getValue());
                EFFECTIVE_TABLE_OBJECTS.put(id, entry.getValue());
            });
        }
        CACHE.clear();
        ORIGINAL_CACHE.clear();
    }

    public static LootTablePreview preview(String id) {
        if (id == null || id.length() > 512 || ResourceLocation.tryParse(id) == null) return LootTablePreview.unavailable(id == null ? "" : id);
        return CACHE.computeIfAbsent(id, key -> {
            LootTablePreviewParser.ResourceReader resourcesReader = resourceReader();
            String effective = encodeEffectiveTable(key).orElse(null);
            if (effective == null) return withRuntimeObservations(
                    LootTablePreviewParser.parse(key, resourcesReader));
            LootTablePreviewParser.ResourceReader effectiveReader = new LootTablePreviewParser.ResourceReader() {
                @Override public Optional<String> lootTable(String tableId) {
                    Optional<String> loaded = encodeEffectiveTable(tableId);
                    return loaded.isEmpty() ? resourcesReader.lootTable(tableId) : loaded;
                }
                @Override public Optional<String> itemTag(String tagId) { return resourcesReader.itemTag(tagId); }
                @Override public List<String> enchantmentOptions(String selector, String itemId,
                                                                  boolean onlyCompatible) {
                    return resourcesReader.enchantmentOptions(selector, itemId, onlyCompatible);
                }
            };
            return withRuntimeObservations(LootTablePreviewParser.parseEffective(key, effective,
                    effectiveReader, resourcesReader, TABLE_SOURCES.getOrDefault(key, "loaded")));
        });
    }

    /** Raw datapack/resource table before Fabric callbacks and Custom Loot Tables injection. */
    public static LootTablePreview originalPreview(String id) {
        if (id == null || id.length() > 512 || ResourceLocation.tryParse(id) == null) {
            return LootTablePreview.unavailable(id == null ? "" : id);
        }
        return ORIGINAL_CACHE.computeIfAbsent(id, key -> LootTablePreviewParser.parse(key, resourceReader()));
    }

    private static LootTablePreview withRuntimeObservations(LootTablePreview preview) {
        Set<String> represented = preview.entries().stream().map(LootTablePreview.Entry::itemId)
                .collect(Collectors.toSet());
        for (LootTableDefinition definition : ConfigLoader.effectiveTables(
                ConfigLoader.get(), WorldLootTableAssignments.activeWorldId())) {
            if (definition.enabled && preview.tableId().equals(definition.id)) {
                definition.allEntries().stream().filter(entry -> entry.enabled)
                        .map(entry -> entry.item_id).forEach(represented::add);
            }
        }
        var runtime = RuntimeLootObservationService.observations(preview.tableId()).stream()
                .map(item -> new LootTablePreview.RuntimeEntry(item.itemId(), item.observations(),
                        item.maxCount(), represented.contains(item.itemId())))
                .toList();
        return new LootTablePreview(preview.tableId(), preview.type(), preview.poolRolls(), preview.entries(),
                preview.conditional(), preview.dynamic(), preview.available(), preview.pools(), preview.source(),
                preview.rawJson(), runtime);
    }

    public static Optional<String> effectiveJson(String id) {
        return encodeEffectiveTable(id);
    }

    /** Encodes only tables that an editor preview actually requests, then reuses the result. */
    private static Optional<String> encodeEffectiveTable(String id) {
        if (id == null) return Optional.empty();
        String cached = EFFECTIVE_TABLES.get(id);
        if (cached != null) return Optional.of(cached);
        LootTable table = EFFECTIVE_TABLE_OBJECTS.get(id);
        HolderLookup.Provider registries = snapshotRegistries;
        if (table == null || registries == null) return Optional.empty();
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        var encoded = LootTable.DIRECT_CODEC.encodeStart(ops, table);
        Optional<JsonElement> result = encoded.result();
        if (result.isEmpty()) {
            encoded.error().ifPresent(error -> CustomLootTablesMod.LOGGER.warn(
                    "Could not serialize effective loot table {}: {}", id, error.message()));
            return Optional.empty();
        }
        String json = result.get().toString();
        String existing = EFFECTIVE_TABLES.putIfAbsent(id, json);
        return Optional.of(existing == null ? json : existing);
    }

    static void invalidate(String id) { if (id != null) CACHE.remove(id); }

    private static LootTablePreviewParser.ResourceReader resourceReader() {
        return new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String tableId) { return read(tableId, "loot_table"); }
            @Override public Optional<String> itemTag(String tagId) { return read(tagId, "tags/item"); }
            @Override public List<String> enchantmentOptions(String selector, String itemId,
                                                              boolean onlyCompatible) {
                return resolveEnchantments(selector, itemId, onlyCompatible);
            }
        };
    }

    private static List<String> resolveEnchantments(String selector, String itemId, boolean onlyCompatible) {
        HolderLookup.Provider registries = snapshotRegistries;
        if (registries == null) return List.of();
        HolderLookup.RegistryLookup<Enchantment> enchantments;
        try { enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT); }
        catch (RuntimeException ignored) { return List.of(); }

        java.util.stream.Stream<? extends Holder<Enchantment>> entries;
        if (selector != null && selector.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(selector.substring(1));
            if (tagId == null) return List.of();
            entries = enchantments.get(TagKey.create(Registries.ENCHANTMENT, tagId))
                    .stream().flatMap(list -> list.stream());
        } else if (selector != null && !selector.isBlank()) {
            ResourceLocation id = ResourceLocation.tryParse(selector);
            if (id == null) return List.of();
            entries = enchantments.get(ResourceKey.create(Registries.ENCHANTMENT, id)).stream();
        } else entries = enchantments.listElements();

        ResourceLocation parsedItem = ResourceLocation.tryParse(itemId);
        ItemStack resolvedStack = ItemStack.EMPTY;
        if (parsedItem != null) {
            try {
                resolvedStack = registries.lookupOrThrow(Registries.ITEM)
                        .get(ResourceKey.create(Registries.ITEM, parsedItem))
                        .map(ItemStack::new).orElse(ItemStack.EMPTY);
            } catch (RuntimeException ignored) { }
        }
        ItemStack stack = resolvedStack;
        boolean book = !stack.isEmpty()
                && (stack.getItem() == Items.BOOK || stack.getItem() == Items.ENCHANTED_BOOK);
        return entries.filter(entry -> !onlyCompatible || book || stack.isEmpty()
                        || entry.value().isSupportedItem(stack))
                .map(entry -> entry.unwrapKey().map(key -> key.location().toString()).orElse("unknown"))
                .sorted().toList();
    }

    private static Optional<String> read(String id, String folder) {
        ResourceManager manager = resources;
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (manager == null || parsed == null) return Optional.empty();
        ResourceLocation resourceId = ResourceLocation.fromNamespaceAndPath(parsed.getNamespace(), folder + "/" + parsed.getPath() + ".json");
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




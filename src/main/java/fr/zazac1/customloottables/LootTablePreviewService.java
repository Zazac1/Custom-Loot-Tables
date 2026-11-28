package fr.zazac1.customloottables;

import com.google.gson.Gson;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.Deserializers;
import net.minecraft.world.level.storage.loot.LootDataId;
import net.minecraft.world.level.storage.loot.LootDataManager;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** Parses both raw datapack resources and the post-Fabric effective tables on 1.20.1. */
public final class LootTablePreviewService {
    private static final Gson GSON = new Gson();
    private static final Gson LOOT_GSON = Deserializers.createLootTableSerializer().create();
    private static final Map<String, LootTablePreview> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, LootTablePreview> ORIGINAL_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, String> EFFECTIVE_TABLES = new ConcurrentHashMap<>();
    private static volatile ResourceManager resources;

    public static void refresh(ResourceManager manager) {
        resources = manager;
        EFFECTIVE_TABLES.clear();
        CACHE.clear();
        ORIGINAL_CACHE.clear();
        RuntimeLootObservationService.clear();
    }

    /** Captures loaded tables after every Fabric callback, including other mods' changes. */
    public static void refresh(ResourceManager manager, LootDataManager lootManager) {
        refresh(manager);
        if (lootManager == null) return;
        for (ResourceLocation id : lootManager.getKeys(LootDataType.TABLE)) {
            LootTable table = lootManager.getElement(new LootDataId<>(LootDataType.TABLE, id));
            if (table == null) continue;
            RuntimeLootObservationService.registerLoadedTable(id, table);
            try {
                EFFECTIVE_TABLES.put(id.toString(), LOOT_GSON.toJson(table, LootTable.class));
            } catch (RuntimeException error) {
                CustomLootTablesMod.LOGGER.warn("Could not serialize effective loot table {}.", id, error);
            }
        }
    }

    public static LootTablePreview preview(String id) {
        if (!valid(id)) return LootTablePreview.unavailable(id == null ? "" : id);
        return CACHE.computeIfAbsent(id, key -> {
            LootTablePreviewParser.ResourceReader raw = resourceReader();
            String effective = EFFECTIVE_TABLES.get(key);
            LootTablePreview parsed = effective == null
                    ? LootTablePreviewParser.parse(key, raw)
                    : LootTablePreviewParser.parseEffective(key, effective, effectiveReader(raw), raw, "loaded");
            return withRuntimeObservations(parsed);
        });
    }

    public static LootTablePreview originalPreview(String id) {
        if (!valid(id)) return LootTablePreview.unavailable(id == null ? "" : id);
        return ORIGINAL_CACHE.computeIfAbsent(id, key -> LootTablePreviewParser.parse(key, resourceReader()));
    }

    public static Optional<String> effectiveJson(String id) {
        return Optional.ofNullable(id == null ? null : EFFECTIVE_TABLES.get(id));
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
        List<LootTablePreview.RuntimeEntry> runtime = RuntimeLootObservationService
                .observations(preview.tableId()).stream()
                .map(item -> new LootTablePreview.RuntimeEntry(item.itemId(), item.observations(),
                        item.maxCount(), represented.contains(item.itemId())))
                .toList();
        return new LootTablePreview(preview.tableId(), preview.type(), preview.poolRolls(), preview.entries(),
                preview.conditional(), preview.dynamic(), preview.available(), preview.pools(), preview.source(),
                preview.rawJson(), runtime);
    }

    private static LootTablePreviewParser.ResourceReader effectiveReader(
            LootTablePreviewParser.ResourceReader raw) {
        return new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String tableId) {
                String effective = EFFECTIVE_TABLES.get(tableId);
                return effective == null ? raw.lootTable(tableId) : Optional.of(effective);
            }
            @Override public Optional<String> itemTag(String tagId) { return raw.itemTag(tagId); }
            @Override public List<String> enchantmentOptions(String selector, String itemId,
                                                              boolean onlyCompatible) {
                return resolveEnchantments(selector, itemId, onlyCompatible);
            }
        };
    }

    private static LootTablePreviewParser.ResourceReader resourceReader() {
        return new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String tableId) { return read(tableId, "loot_tables"); }
            @Override public Optional<String> itemTag(String tagId) { return read(tagId, "tags/items"); }
            @Override public List<String> enchantmentOptions(String selector, String itemId,
                                                              boolean onlyCompatible) {
                return resolveEnchantments(selector, itemId, onlyCompatible);
            }
        };
    }

    private static List<String> resolveEnchantments(String selector, String itemId, boolean onlyCompatible) {
        List<Enchantment> selected = new ArrayList<>();
        if (selector != null && selector.startsWith("#")) {
            ResourceLocation id = ResourceLocation.tryParse(selector.substring(1));
            if (id == null) return List.of();
            BuiltInRegistries.ENCHANTMENT.getTag(TagKey.create(
                    net.minecraft.core.registries.Registries.ENCHANTMENT, id))
                    .ifPresent(tag -> tag.forEach(holder -> selected.add(holder.value())));
        } else if (selector != null && !selector.isBlank()) {
            ResourceLocation id = ResourceLocation.tryParse(selector);
            if (id == null || !BuiltInRegistries.ENCHANTMENT.containsKey(id)) return List.of();
            selected.add(BuiltInRegistries.ENCHANTMENT.get(id));
        } else BuiltInRegistries.ENCHANTMENT.forEach(selected::add);

        ResourceLocation parsedItem = ResourceLocation.tryParse(itemId);
        ItemStack stack = parsedItem != null && BuiltInRegistries.ITEM.containsKey(parsedItem)
                ? new ItemStack(BuiltInRegistries.ITEM.get(parsedItem)) : ItemStack.EMPTY;
        boolean book = !stack.isEmpty() && (stack.is(Items.BOOK) || stack.is(Items.ENCHANTED_BOOK));
        return selected.stream()
                .filter(enchantment -> !onlyCompatible || stack.isEmpty() || book || enchantment.canEnchant(stack))
                .map(BuiltInRegistries.ENCHANTMENT::getKey).filter(java.util.Objects::nonNull)
                .map(ResourceLocation::toString).sorted().toList();
    }

    private static Optional<String> read(String id, String folder) {
        ResourceManager manager = resources;
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (manager == null || parsed == null) return Optional.empty();
        ResourceLocation resourceId = new ResourceLocation(parsed.getNamespace(),
                folder + "/" + parsed.getPath() + ".json");
        try {
            var resource = manager.getResource(resourceId).orElse(null);
            if (resource == null) return Optional.empty();
            try (var input = resource.open()) {
                return Optional.of(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) { return Optional.empty(); }
    }

    private static boolean valid(String id) {
        return id != null && id.length() <= 512 && ResourceLocation.tryParse(id) != null;
    }

    static void invalidate(String id) { if (id != null) CACHE.remove(id); }
    public static String toJson(LootTablePreview preview) { return GSON.toJson(preview); }
    public static LootTablePreview fromJson(String json) {
        try { return GSON.fromJson(json, LootTablePreview.class); }
        catch (RuntimeException ignored) { return null; }
    }
    private LootTablePreviewService() { }
}

package fr.zazac1.customloottables.client;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.zazac1.customloottables.CustomRecipeItemBridge;
import fr.zazac1.customloottables.LootEntryDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.locale.Language;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

final class ClientLootStacks {
    private static volatile List<IndexedPaletteItem> paletteIndex = List.of();
    private static volatile long paletteRevision = Long.MIN_VALUE;
    private static boolean preloadStarted;
    private static boolean builtInComponentsPrepared;

    record PaletteItem(String itemId, String name, String stackData, String customName,
                       String sourceReference, ItemStack stack, String entryType) {
        PaletteItem(String itemId, String name, String stackData, String customName,
                    String sourceReference, ItemStack stack) {
            this(itemId, name, stackData, customName, sourceReference, stack, "item");
        }

        boolean isEmptyEntry() { return "empty".equals(entryType); }

        String paletteLabel() {
            if (isEmptyEntry()) return name;
            return sourceReference == null || sourceReference.isBlank() ? itemId : sourceReference;
        }

        void copyTo(LootEntryDefinition entry) {
            entry.item_id = itemId;
            entry.stack_data = stackData;
            entry.custom_item_name = customName;
            entry.source_reference = sourceReference;
            entry.entry_type = entryType;
            if (isEmptyEntry()) {
                entry.raw_json = "{\"type\":\"minecraft:empty\",\"weight\":1}";
                entry.min_count = 0;
                entry.max_count = 0;
            }
        }
    }

    static List<PaletteItem> palette(String query) {
        String lowered = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        List<IndexedPaletteItem> index = currentIndex();
        if (lowered.isEmpty()) return index.stream().map(IndexedPaletteItem::item).toList();
        return index.stream().filter(item -> item.searchable().contains(lowered))
                .map(IndexedPaletteItem::item).toList();
    }

    static synchronized void preloadAtStartup(Minecraft minecraft) {
        if (preloadStarted || !paletteIndex.isEmpty()) return;
        prepareBuiltInComponents();
        preloadStarted = true;
        long revision = sourceRevision();
        CompletableFuture.supplyAsync(ClientLootStacks::buildIndex)
                .thenAccept(index -> minecraft.execute(() -> publishIndex(revision, index)))
                .exceptionally(error -> {
                    minecraft.execute(() -> preloadStarted = false);
                    return null;
                });
    }

    /**
     * Minecraft 26.2 defers item component binding until registry data is received
     * from a world/server. The editor is also available from the title screen, so
     * install a display-safe fallback there. Vanilla replaces these maps with
     * the complete registry-aware components as soon as a connection/world is
     * loaded.
     */
    private static synchronized void prepareBuiltInComponents() {
        if (builtInComponentsPrepared) return;
        BuiltInRegistries.ITEM.listElements().filter(holder -> !holder.areComponentsBound()).forEach(holder -> {
            Identifier id = holder.key().identifier();
            DataComponentMap components = DataComponentMap.builder()
                    .addAll(DataComponents.COMMON_ITEM_COMPONENTS)
                    .set(DataComponents.ITEM_NAME,
                            Component.translatable(holder.value().getDescriptionId()))
                    .set(DataComponents.ITEM_MODEL, id)
                    .build();
            holder.bindComponents(components);
        });
        builtInComponentsPrepared = true;
    }

    private static List<IndexedPaletteItem> currentIndex() {
        long revision = sourceRevision();
        List<IndexedPaletteItem> index = paletteIndex;
        if (!index.isEmpty() && revision == paletteRevision) return index;
        index = buildIndex();
        publishIndex(revision, index);
        return index;
    }

    private static synchronized void publishIndex(long revision, List<IndexedPaletteItem> index) {
        if (revision != sourceRevision()) {
            preloadStarted = false;
            return;
        }
        paletteIndex = List.copyOf(index);
        paletteRevision = revision;
        preloadStarted = false;
    }

    private static long sourceRevision() {
        long contentRevision = CustomRecipeItemBridge.sourceRevision() * 31L + BuiltInRegistries.ITEM.size();
        // Startup preloading can run before resource packs have installed the final
        // Language instance. Include it in the cache key so untranslated item keys
        // are discarded as soon as Minecraft publishes the loaded translations.
        return (contentRevision * 31L + System.identityHashCode(Language.getInstance())) * 31L
                + System.identityHashCode(activeRegistries());
    }

    private static List<IndexedPaletteItem> buildIndex() {
        List<IndexedPaletteItem> result = new ArrayList<>();
        String emptyName = Component.translatable("customloottables.entry.empty").getString();
        PaletteItem empty = new PaletteItem("minecraft:empty", emptyName, "", "", "",
                ItemStack.EMPTY, "empty");
        result.add(indexed(empty, "empty vide aucun objet nothing no drop"));
        for (CustomRecipeItemBridge.SavedItem saved : CustomRecipeItemBridge.load()) {
            ItemStack stack = decode(saved.itemId(), saved.stackData());
            result.add(indexed(new PaletteItem(saved.itemId(), saved.name(), saved.stackData(), saved.name(),
                    saved.sourceReference(), stack), ""));
        }
        BuiltInRegistries.ITEM.keySet().stream().filter(id -> BuiltInRegistries.ITEM.getValue(id) != Items.AIR)
                .sorted(Comparator.comparing(Identifier::toString)).forEach(id -> {
                    ItemStack stack = stack(id);
                    String name = stack.isEmpty()
                            ? Component.translatable(BuiltInRegistries.ITEM.getValue(id).getDescriptionId()).getString()
                            : stack.getHoverName().getString();
                    result.add(indexed(new PaletteItem(id.toString(), name, "", "", "", stack), ""));
                });
        return List.copyOf(result);
    }

    static ItemStack fromEntry(LootEntryDefinition entry) {
        return entry == null ? ItemStack.EMPTY : decode(entry.item_id, entry.stack_data);
    }

    static ItemStack decode(String itemId, String stackData) {
        HolderLookup.Provider registries = activeRegistries();
        if (registries != null && stackData != null && !stackData.isBlank()) {
            try {
                ItemStack decoded = ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries),
                        JsonParser.parseString(stackData)).result().orElse(ItemStack.EMPTY);
                if (!decoded.isEmpty()) return decoded;
            } catch (RuntimeException ignored) { }
        }
        Identifier id = Identifier.tryParse(itemId);
        return stack(id);
    }

    static ItemStack stack(net.minecraft.world.item.Item item) {
        return item == null ? ItemStack.EMPTY : stack(BuiltInRegistries.ITEM.getKey(item));
    }

    static ItemStack stack(Identifier id) {
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return ItemStack.EMPTY;
        HolderLookup.Provider registries = activeRegistries();
        if (registries != null) {
            try {
                return registries.lookupOrThrow(Registries.ITEM)
                        .get(ResourceKey.create(Registries.ITEM, id))
                        .filter(net.minecraft.core.Holder.Reference::areComponentsBound)
                        .map(ItemStack::new)
                        .orElse(ItemStack.EMPTY);
            } catch (RuntimeException ignored) { }
        }
        var builtInHolder = BuiltInRegistries.ITEM.get(id).orElse(null);
        return builtInHolder != null && builtInHolder.areComponentsBound()
                ? new ItemStack(builtInHolder) : ItemStack.EMPTY;
    }

    private static HolderLookup.Provider activeRegistries() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) return null;
        if (minecraft.getConnection() != null) return minecraft.getConnection().registryAccess();
        if (minecraft.getSingleplayerServer() != null) return minecraft.getSingleplayerServer().registryAccess();
        return minecraft.level == null ? null : minecraft.level.registryAccess();
    }

    private static IndexedPaletteItem indexed(PaletteItem item, String aliases) {
        String stackName = item.stack() == null || item.stack().isEmpty() ? "" : item.stack().getHoverName().getString();
        String searchable = String.join(" ", item.sourceReference(), item.name(), item.itemId(), stackName, aliases)
                .toLowerCase(Locale.ROOT);
        return new IndexedPaletteItem(item, searchable);
    }

    private record IndexedPaletteItem(PaletteItem item, String searchable) { }

    private ClientLootStacks() {}
}




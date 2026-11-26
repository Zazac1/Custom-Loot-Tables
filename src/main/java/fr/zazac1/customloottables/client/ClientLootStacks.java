package fr.zazac1.customloottables.client;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.zazac1.customloottables.CustomRecipeItemBridge;
import fr.zazac1.customloottables.LootEntryDefinition;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryOps;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

final class ClientLootStacks {
    private static volatile List<IndexedPaletteItem> paletteIndex = List.of();
    private static volatile long paletteRevision = Long.MIN_VALUE;
    private static boolean preloadStarted;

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

    static synchronized void preloadAtStartup(MinecraftClient client) {
        if (preloadStarted || !paletteIndex.isEmpty()) return;
        preloadStarted = true;
        long revision = sourceRevision();
        CompletableFuture.supplyAsync(ClientLootStacks::buildIndex)
                .thenAccept(index -> client.execute(() -> publishIndex(revision, index)))
                .exceptionally(error -> {
                    client.execute(() -> preloadStarted = false);
                    return null;
                });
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
        long contentRevision = CustomRecipeItemBridge.sourceRevision() * 31L + Registries.ITEM.size();
        // Startup preloading can run before resource packs have installed the final
        // Language instance. Include it in the cache key so untranslated item keys
        // are discarded as soon as Minecraft publishes the loaded translations.
        return contentRevision * 31L + System.identityHashCode(Language.getInstance());
    }

    private static List<IndexedPaletteItem> buildIndex() {
        List<IndexedPaletteItem> result = new ArrayList<>();
        String emptyName = Text.translatable("customloottables.entry.empty").getString();
        PaletteItem empty = new PaletteItem("minecraft:empty", emptyName, "", "", "",
                ItemStack.EMPTY, "empty");
        result.add(indexed(empty, "empty vide aucun objet nothing no drop"));
        for (CustomRecipeItemBridge.SavedItem saved : CustomRecipeItemBridge.load()) {
            ItemStack stack = decode(saved.itemId(), saved.stackData());
            result.add(indexed(new PaletteItem(saved.itemId(), saved.name(), saved.stackData(), saved.name(),
                    saved.sourceReference(), stack), ""));
        }
        Registries.ITEM.getIds().stream().filter(id -> Registries.ITEM.get(id) != Items.AIR)
                .sorted(Comparator.comparing(Identifier::toString)).forEach(id -> {
                    ItemStack stack = new ItemStack(Registries.ITEM.get(id));
                    String name = stack.getName().getString();
                    result.add(indexed(new PaletteItem(id.toString(), name, "", "", "", stack), ""));
                });
        return List.copyOf(result);
    }

    static ItemStack fromEntry(LootEntryDefinition entry) {
        return entry == null ? ItemStack.EMPTY : decode(entry.item_id, entry.stack_data);
    }

    static ItemStack decode(String itemId, String stackData) {
        RegistryWrapper.WrapperLookup registries = null;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getNetworkHandler() != null) registries = client.getNetworkHandler().getRegistryManager();
        else if (client.getServer() != null) registries = client.getServer().getRegistryManager();
        if (registries != null && stackData != null && !stackData.isBlank()) {
            try {
                ItemStack decoded = ItemStack.CODEC.parse(RegistryOps.of(JsonOps.INSTANCE, registries),
                        JsonParser.parseString(stackData)).result().orElse(ItemStack.EMPTY);
                if (!decoded.isEmpty()) return decoded;
            } catch (RuntimeException ignored) { }
        }
        Identifier id = Identifier.tryParse(itemId);
        return id != null && Registries.ITEM.containsId(id)
                ? new ItemStack(Registries.ITEM.get(id)) : ItemStack.EMPTY;
    }

    private static IndexedPaletteItem indexed(PaletteItem item, String aliases) {
        String stackName = item.stack() == null || item.stack().isEmpty() ? "" : item.stack().getName().getString();
        String searchable = String.join(" ", item.sourceReference(), item.name(), item.itemId(), stackName, aliases)
                .toLowerCase(Locale.ROOT);
        return new IndexedPaletteItem(item, searchable);
    }

    private record IndexedPaletteItem(PaletteItem item, String searchable) { }

    private ClientLootStacks() {}
}


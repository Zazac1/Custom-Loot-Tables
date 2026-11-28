package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.CustomRecipeItemBridge;
import fr.zazac1.customloottables.LootEntryDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.LanguageMap;
import net.minecraft.nbt.JsonToNBT;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

final class ClientLootStacks {
    private static volatile List<IndexedPaletteItem> paletteIndex = Java8.list();
    private static volatile long paletteRevision = Long.MIN_VALUE;
    private static boolean preloadStarted;

    @com.github.bsideup.jabel.Desugar

    record PaletteItem(String itemId, String name, String stackData, String customName,
                       String sourceReference, ItemStack stack, String entryType) {
        PaletteItem(String itemId, String name, String stackData, String customName,
                    String sourceReference, ItemStack stack) {
            this(itemId, name, stackData, customName, sourceReference, stack, "item");
        }

        boolean isEmptyEntry() { return "empty".equals(entryType); }

        String paletteLabel() {
            if (isEmptyEntry()) return name;
            return sourceReference == null || sourceReference.trim().isEmpty() ? itemId : sourceReference;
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
        String lowered = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<IndexedPaletteItem> index = currentIndex();
        if (lowered.isEmpty()) return index.stream().map(IndexedPaletteItem::item).collect(java.util.stream.Collectors.toList());
        return index.stream().filter(item -> item.searchable().contains(lowered))
                .map(IndexedPaletteItem::item).collect(java.util.stream.Collectors.toList());
    }

    static synchronized void preloadAtStartup(Minecraft minecraft) {
        if (preloadStarted || !paletteIndex.isEmpty()) return;
        preloadStarted = true;
        long revision = sourceRevision();
        CompletableFuture.supplyAsync(ClientLootStacks::buildIndex)
                .thenAccept(index -> minecraft.execute(() -> publishIndex(revision, index)))
                .exceptionally(error -> {
                    minecraft.execute(() -> preloadStarted = false);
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
        paletteIndex = Java8.listCopy(index);
        paletteRevision = revision;
        preloadStarted = false;
    }

    private static long sourceRevision() {
        long contentRevision = CustomRecipeItemBridge.sourceRevision() * 31L + Registry.ITEM.keySet().size();
        // Startup preloading can run before resource packs have installed the final
        // LanguageMap instance. Include it in the cache key so untranslated item keys
        // are discarded as soon as Minecraft publishes the loaded translations.
        return contentRevision * 31L + System.identityHashCode(LanguageMap.getInstance());
    }

    private static List<IndexedPaletteItem> buildIndex() {
        List<IndexedPaletteItem> result = new ArrayList<>();
        String emptyName = new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.empty").getString();
        PaletteItem empty = new PaletteItem("minecraft:empty", emptyName, "", "", "",
                ItemStack.EMPTY, "empty");
        result.add(indexed(empty, "empty vide aucun objet nothing no drop"));
        for (CustomRecipeItemBridge.SavedItem saved : CustomRecipeItemBridge.load()) {
            ItemStack stack = decode(saved.itemId(), saved.stackData());
            result.add(indexed(new PaletteItem(saved.itemId(), saved.name(), saved.stackData(), saved.name(),
                    saved.sourceReference(), stack), ""));
        }
        Registry.ITEM.keySet().stream().filter(id -> Registry.ITEM.get(id) != Items.AIR)
                .sorted(Comparator.comparing(ResourceLocation::toString)).forEach(id -> {
                    ItemStack stack = stack(id);
                    String name = stack.isEmpty()
                            ? new net.minecraft.util.text.TranslationTextComponent(Registry.ITEM.get(id).getDescriptionId()).getString()
                            : stack.getHoverName().getString();
                    result.add(indexed(new PaletteItem(id.toString(), name, "", "", "", stack), ""));
                });
        return Java8.listCopy(result);
    }

    static ItemStack fromEntry(LootEntryDefinition entry) {
        return entry == null ? ItemStack.EMPTY : decode(entry.item_id, entry.stack_data);
    }

    static ItemStack decode(String itemId, String stackData) {
        if (stackData != null && !stackData.trim().isEmpty()) {
            try {
                ItemStack decoded = ItemStack.of(JsonToNBT.parseTag(stackData));
                if (!decoded.isEmpty()) return decoded;
            } catch (Exception ignored) { }
        }
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        return stack(id);
    }

    static ItemStack stack(net.minecraft.item.Item item) {
        return item == null ? ItemStack.EMPTY : stack(Registry.ITEM.getKey(item));
    }

    static ItemStack stack(ResourceLocation id) {
        if (id == null || !Registry.ITEM.keySet().contains(id)) return ItemStack.EMPTY;
        return new ItemStack(Registry.ITEM.get(id));
    }

    private static IndexedPaletteItem indexed(PaletteItem item, String aliases) {
        String stackName = item.stack() == null || item.stack().isEmpty() ? "" : item.stack().getHoverName().getString();
        String searchable = String.join(" ", item.sourceReference(), item.name(), item.itemId(), stackName, aliases)
                .toLowerCase(Locale.ROOT);
        return new IndexedPaletteItem(item, searchable);
    }

    @com.github.bsideup.jabel.Desugar
    private record IndexedPaletteItem(PaletteItem item, String searchable) { }

    private ClientLootStacks() {}
}

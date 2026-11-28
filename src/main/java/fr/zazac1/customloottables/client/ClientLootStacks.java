package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.CustomRecipeItemBridge;
import fr.zazac1.customloottables.Java8;
import fr.zazac1.customloottables.LootEntryDefinition;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.TranslationTextComponent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Shared full-stack palette for the legacy client screens. */
final class ClientLootStacks {
    @com.github.bsideup.jabel.Desugar
    record PaletteItem(String itemId, String name, String stackData, String customName,
                       String sourceReference, ItemStack stack, String entryType) {
        PaletteItem(String itemId, String name, String stackData, String customName,
                    String sourceReference, ItemStack stack) {
            this(itemId, name, stackData, customName, sourceReference, stack, "item");
        }
        boolean isEmptyEntry() { return "empty".equals(entryType); }
        String paletteLabel() { return isEmptyEntry() || sourceReference == null || sourceReference.trim().isEmpty()
                ? itemId : sourceReference; }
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
        List<PaletteItem> result = new ArrayList<>();
        result.add(new PaletteItem("minecraft:empty",
                new TranslationTextComponent("customloottables.entry.empty").getString(), "", "", "",
                ItemStack.EMPTY, "empty"));
        for (CustomRecipeItemBridge.SavedItem saved : CustomRecipeItemBridge.customItems()) {
            result.add(new PaletteItem(saved.itemId, saved.name, saved.stackData, saved.name,
                    saved.sourceReference, saved.stack.copy()));
        }
        Registry.ITEM.keySet().stream().filter(id -> Registry.ITEM.get(id) != Items.AIR)
                .sorted(Comparator.comparing(ResourceLocation::toString)).forEach(id -> {
                    ItemStack stack = stack(id);
                    result.add(new PaletteItem(id.toString(), stack.getHoverName().getString(), "", "", "", stack));
                });
        if (lowered.isEmpty()) return result;
        List<PaletteItem> filtered = new ArrayList<>();
        for (PaletteItem item : result) {
            String searchable = (item.itemId + " " + item.name + " " + item.sourceReference).toLowerCase(Locale.ROOT);
            if (searchable.contains(lowered)) filtered.add(item);
        }
        return filtered;
    }

    static void preloadAtStartup(net.minecraft.client.Minecraft minecraft) { palette(""); }
    static ItemStack fromEntry(LootEntryDefinition entry) {
        return entry == null ? ItemStack.EMPTY : fr.zazac1.customloottables.CustomRecipeItemBridge.stackFor(entry);
    }
    static ItemStack decode(String itemId, String stackData) {
        LootEntryDefinition entry = new LootEntryDefinition(); entry.item_id = itemId; entry.stack_data = stackData;
        return fr.zazac1.customloottables.CustomRecipeItemBridge.stackFor(entry);
    }
    static ItemStack stack(net.minecraft.item.Item item) {
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }
    static ItemStack stack(ResourceLocation id) {
        return id == null || !Registry.ITEM.containsKey(id) || Registry.ITEM.get(id) == Items.AIR
                ? ItemStack.EMPTY : new ItemStack(Registry.ITEM.get(id));
    }
    private ClientLootStacks() { }
}

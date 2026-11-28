package fr.zazac1.customloottables.client;

import net.minecraft.network.chat.Component;

/** One shared label for non-item loot entries across the browser and editor. */
final class LootEntryDisplay {
    static Component label(String type, String itemId, String reference) {
        String normalized = type == null ? "unknown" : type.replace("minecraft:", "");
        if ("empty".equals(normalized)) return new net.minecraft.network.chat.TranslatableComponent("customloottables.preview.empty_slot");
        if (itemId != null && !itemId.isBlank()) return new net.minecraft.network.chat.TextComponent(itemId);
        String target = reference == null ? "" : reference;
        return switch (normalized) {
            case "tag" -> new net.minecraft.network.chat.TranslatableComponent("customloottables.entry.tag", target);
            case "loot_table" -> new net.minecraft.network.chat.TranslatableComponent("customloottables.entry.nested_table", target);
            case "alternatives", "group", "sequence" ->
                    new net.minecraft.network.chat.TranslatableComponent("customloottables.entry.group", normalized);
            default -> new net.minecraft.network.chat.TranslatableComponent("customloottables.entry.structural", normalized);
        };
    }

    static String symbol(String type) {
        String normalized = type == null ? "?" : type.replace("minecraft:", "");
        return switch (normalized) {
            case "empty" -> "E";
            case "tag" -> "#";
            case "loot_table" -> "↗";
            case "alternatives" -> "A";
            case "group" -> "G";
            case "sequence" -> "S";
            default -> normalized.isBlank() ? "?" : normalized.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        };
    }

    private LootEntryDisplay() { }
}







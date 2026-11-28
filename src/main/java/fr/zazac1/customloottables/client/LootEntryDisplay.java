package fr.zazac1.customloottables.client;

import net.minecraft.network.chat.Component;

/** One shared label for non-item loot entries across the browser and editor. */
final class LootEntryDisplay {
    static Component label(String type, String itemId, String reference) {
        String normalized = type == null ? "unknown" : type.replace("minecraft:", "");
        if ("empty".equals(normalized)) return Component.translatable("customloottables.preview.empty_slot");
        if (itemId != null && !itemId.isBlank()) return Component.literal(itemId);
        String target = reference == null ? "" : reference;
        return switch (normalized) {
            case "tag" -> Component.translatable("customloottables.entry.tag", target);
            case "loot_table" -> Component.translatable("customloottables.entry.nested_table", target);
            case "alternatives", "group", "sequence" ->
                    Component.translatable("customloottables.entry.group", normalized);
            default -> Component.translatable("customloottables.entry.structural", normalized);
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





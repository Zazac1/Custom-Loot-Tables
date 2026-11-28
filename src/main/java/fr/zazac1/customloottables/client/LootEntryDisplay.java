package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import net.minecraft.util.text.ITextComponent;

/** One shared label for non-item loot entries across the browser and editor. */
final class LootEntryDisplay {
    static ITextComponent label(String type, String itemId, String reference) {
        String normalized = type == null ? "unknown" : type.replace("minecraft:", "");
        if ("empty".equals(normalized)) return new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.empty_slot");
        if (itemId != null && !itemId.trim().isEmpty()) return new net.minecraft.util.text.StringTextComponent(itemId);
        String target = reference == null ? "" : reference;
        return switch (normalized) {
            case "tag" -> new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.tag", target);
            case "loot_table" -> new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.nested_table", target);
            case "alternatives", "group", "sequence" ->
                    new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.group", normalized);
            default -> new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.structural", normalized);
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
            default -> normalized.trim().isEmpty() ? "?" : normalized.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        };
    }

    private LootEntryDisplay() { }
}

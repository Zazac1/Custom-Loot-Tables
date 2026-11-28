package fr.zazac1.customloottables.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.registry.WorldGenRegistries;

/** Live, mod-aware identifiers offered by condition form fields. */
final class ConditionSuggestionCatalog {
    enum Kind { ENTITY, DAMAGE_TAG, ITEM, BLOCK, BIOME, DIMENSION, STRUCTURE, ENCHANTMENT }

    static List<String> values(Kind kind) {
        Set<String> result = new LinkedHashSet<>();
        switch (kind) {
            case ENTITY: addRegistry(result, Registry.ENTITY_TYPE); break;
            case ITEM: addRegistry(result, Registry.ITEM); break;
            case BLOCK: addRegistry(result, Registry.BLOCK); break;
            case BIOME:
                addRegistry(result, WorldGenRegistries.BIOME);
                addAll(result, "#minecraft:is_overworld", "#minecraft:is_nether", "#minecraft:is_end", "#minecraft:is_ocean");
                break;
            case STRUCTURE:
                addRegistry(result, Registry.STRUCTURE_FEATURE);
                addAll(result, "#minecraft:village", "#minecraft:ruined_portal", "#minecraft:ocean_ruin");
                break;
            case ENCHANTMENT: addRegistry(result, Registry.ENCHANTMENT); break;
            case DAMAGE_TAG:
                addAll(result, "#minecraft:is_projectile", "#minecraft:is_explosion", "#minecraft:bypasses_armor", "#minecraft:is_fire");
                break;
            case DIMENSION:
                addAll(result, "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft != null && minecraft.level != null) result.add(minecraft.level.dimension().location().toString());
                break;
            default: break;
        }
        List<String> sorted = new ArrayList<>(result);
        Collections.sort(sorted);
        return sorted;
    }

    static List<String> matches(List<String> values, String input, int limit) {
        String query = input == null ? "" : input.trim().toLowerCase(Locale.ROOT);
        if (values == null || values.isEmpty()) return new ArrayList<>();
        String pathQuery = query.startsWith("#") ? query.substring(1) : query;
        List<String> result = new ArrayList<>();
        for (String value : values) {
            String lowered = value.toLowerCase(Locale.ROOT);
            String withoutHash = lowered.startsWith("#") ? lowered.substring(1) : lowered;
            int separator = withoutHash.indexOf(':');
            String path = separator < 0 ? withoutHash : withoutHash.substring(separator + 1);
            String queryPath = pathQuery.contains(":") ? pathQuery.substring(pathQuery.indexOf(':') + 1) : pathQuery;
            if (query.isEmpty() || lowered.startsWith(query) || withoutHash.startsWith(pathQuery) || path.startsWith(queryPath)) result.add(value);
        }
        result.sort(Comparator.<String>comparingInt(value -> value.toLowerCase(Locale.ROOT).startsWith(query) ? 0 : 1)
                .thenComparing(Comparator.naturalOrder()));
        return new ArrayList<>(result.subList(0, Math.min(result.size(), Math.max(1, limit))));
    }

    private static <T> void addRegistry(Set<String> result, Registry<T> registry) {
        for (ResourceLocation id : registry.keySet()) result.add(id.toString());
    }

    private static void addAll(Set<String> result, String... values) { Collections.addAll(result, values); }
    private ConditionSuggestionCatalog() { }
}

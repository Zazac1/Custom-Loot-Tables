package fr.zazac1.customloottables.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.EnchantmentTags;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.gen.structure.StructureKeys;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Live, mod-aware identifiers offered by condition form fields. */
final class ConditionSuggestionCatalog {
    enum Kind { ENTITY, DAMAGE_TAG, ITEM, BLOCK, BIOME, DIMENSION, STRUCTURE, ENCHANTMENT }

    static List<String> values(Kind kind) {
        Set<String> result = new LinkedHashSet<>();
        switch (kind) {
            case ENTITY -> addRegistry(result, Registries.ENTITY_TYPE, true);
            case ITEM -> addRegistry(result, Registries.ITEM, true);
            case BLOCK -> addRegistry(result, Registries.BLOCK, false);
            case BIOME -> {
                addKnownRegistryKeys(result, BiomeKeys.class);
                addKnownTags(result, BiomeTags.class);
                managers().forEach(manager -> manager.getOptional(RegistryKeys.BIOME)
                        .ifPresent(registry -> addRegistry(result, registry, true)));
            }
            case STRUCTURE -> {
                addKnownRegistryKeys(result, StructureKeys.class);
                addKnownTags(result, StructureTags.class);
                managers().forEach(manager -> manager.getOptional(RegistryKeys.STRUCTURE)
                        .ifPresent(registry -> addRegistry(result, registry, true)));
            }
            case ENCHANTMENT -> {
                addKnownRegistryKeys(result, Enchantments.class);
                addKnownTags(result, EnchantmentTags.class);
                managers().forEach(manager -> manager.getOptional(RegistryKeys.ENCHANTMENT)
                        .ifPresent(registry -> addRegistry(result, registry, true)));
            }
            case DAMAGE_TAG -> {
                addKnownTags(result, DamageTypeTags.class);
                managers().forEach(manager -> manager.getOptional(RegistryKeys.DAMAGE_TYPE)
                        .ifPresent(registry -> registry.streamTagsAndEntries().forEach(pair ->
                                result.add("#" + pair.getFirst().id()))));
            }
            case DIMENSION -> addDimensions(result);
        }
        return result.stream().sorted().toList();
    }

    static List<String> matches(List<String> values, String input, int limit) {
        String query = input == null ? "" : input.strip().toLowerCase(Locale.ROOT);
        if (values == null || values.isEmpty()) return List.of();
        if (query.isEmpty()) return values.stream().sorted().limit(Math.max(1, limit)).toList();
        String pathQuery = query.startsWith("#") ? query.substring(1) : query;
        return values.stream().filter(value -> {
                    String lowered = value.toLowerCase(Locale.ROOT);
                    String withoutHash = lowered.startsWith("#") ? lowered.substring(1) : lowered;
                    int separator = withoutHash.indexOf(':');
                    String path = separator < 0 ? withoutHash : withoutHash.substring(separator + 1);
                    String queryPath = pathQuery.contains(":")
                            ? pathQuery.substring(pathQuery.indexOf(':') + 1) : pathQuery;
                    return lowered.startsWith(query) || withoutHash.startsWith(pathQuery)
                            || path.startsWith(queryPath);
                })
                .sorted(Comparator.<String>comparingInt(value ->
                                value.toLowerCase(Locale.ROOT).startsWith(query) ? 0 : 1)
                        .thenComparing(Comparator.naturalOrder()))
                .limit(Math.max(1, limit)).toList();
    }

    private static List<DynamicRegistryManager> managers() {
        MinecraftClient client = MinecraftClient.getInstance();
        List<DynamicRegistryManager> result = new ArrayList<>();
        if (client.world != null) result.add(client.world.getRegistryManager());
        if (client.getNetworkHandler() != null) result.add(client.getNetworkHandler().getRegistryManager());
        if (client.getServer() != null) result.add(client.getServer().getRegistryManager());
        return result;
    }

    private static void addDimensions(Set<String> result) {
        result.add("minecraft:overworld");
        result.add("minecraft:the_nether");
        result.add("minecraft:the_end");
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getNetworkHandler() != null) client.getNetworkHandler().getWorldKeys().stream()
                .map(key -> key.getValue().toString()).forEach(result::add);
        if (client.getServer() != null) client.getServer().getWorldRegistryKeys().stream()
                .map(key -> key.getValue().toString()).forEach(result::add);
        if (client.world != null) result.add(client.world.getRegistryKey().getValue().toString());
    }

    private static <T> void addRegistry(Set<String> result, Registry<T> registry, boolean includeTags) {
        registry.getIds().stream().map(Identifier::toString).forEach(result::add);
        if (includeTags) registry.streamTagsAndEntries().forEach(pair ->
                result.add("#" + pair.getFirst().id()));
    }

    /** Vanilla dynamic-registry tags are not always synchronized to the client registry. */
    static void addKnownTags(Set<String> result, Class<?> constantsClass) {
        for (Field field : constantsClass.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !TagKey.class.isAssignableFrom(field.getType())) continue;
            try {
                if (field.get(null) instanceof TagKey<?> tag) result.add("#" + tag.id());
            } catch (IllegalAccessException ignored) { }
        }
    }

    /** Dynamic registries may expose no entries client-side; their vanilla keys are still known. */
    static void addKnownRegistryKeys(Set<String> result, Class<?> constantsClass) {
        for (Field field : constantsClass.getFields()) {
            if (!Modifier.isStatic(field.getModifiers())
                    || !RegistryKey.class.isAssignableFrom(field.getType())) continue;
            try {
                if (field.get(null) instanceof RegistryKey<?> key) result.add(key.getValue().toString());
            } catch (IllegalAccessException ignored) { }
        }
    }

    private ConditionSuggestionCatalog() { }
}

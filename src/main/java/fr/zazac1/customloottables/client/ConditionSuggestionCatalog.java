package fr.zazac1.customloottables.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;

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
            case ENTITY -> addRegistry(result, BuiltInRegistries.ENTITY_TYPE, true);
            case ITEM -> addRegistry(result, BuiltInRegistries.ITEM, true);
            case BLOCK -> addRegistry(result, BuiltInRegistries.BLOCK, false);
            case BIOME -> {
                addKnownRegistryKeys(result, Biomes.class);
                addKnownTags(result, BiomeTags.class);
                managers().forEach(manager -> manager.lookup(Registries.BIOME)
                        .ifPresent(registry -> addLookup(result, registry, true)));
            }
            case STRUCTURE -> {
                addKnownRegistryKeys(result, BuiltinStructures.class);
                addKnownTags(result, StructureTags.class);
                managers().forEach(manager -> manager.lookup(Registries.STRUCTURE)
                        .ifPresent(registry -> addLookup(result, registry, true)));
            }
            case ENCHANTMENT -> {
                addKnownRegistryKeys(result, Enchantments.class);
                addKnownTags(result, EnchantmentTags.class);
                managers().forEach(manager -> manager.lookup(Registries.ENCHANTMENT)
                        .ifPresent(registry -> addLookup(result, registry, true)));
            }
            case DAMAGE_TAG -> {
                addKnownTags(result, DamageTypeTags.class);
                managers().forEach(manager -> manager.lookup(Registries.DAMAGE_TYPE)
                        .ifPresent(registry -> registry.listTagIds().forEach(tag ->
                                result.add("#" + tag.location()))));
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

    private static List<RegistryAccess> managers() {
        Minecraft minecraft = Minecraft.getInstance();
        List<RegistryAccess> result = new ArrayList<>();
        if (minecraft.level != null) result.add(minecraft.level.registryAccess());
        if (minecraft.getConnection() != null) result.add(minecraft.getConnection().registryAccess());
        if (minecraft.getSingleplayerServer() != null) result.add(minecraft.getSingleplayerServer().registryAccess());
        return result;
    }

    private static void addDimensions(Set<String> result) {
        result.add("minecraft:overworld");
        result.add("minecraft:the_nether");
        result.add("minecraft:the_end");
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() != null) minecraft.getConnection().levels().stream()
                .map(key -> key.location().toString()).forEach(result::add);
        if (minecraft.getSingleplayerServer() != null) minecraft.getSingleplayerServer().levelKeys().stream()
                .map(key -> key.location().toString()).forEach(result::add);
        if (minecraft.level != null) result.add(minecraft.level.dimension().location().toString());
    }

    private static <T> void addRegistry(Set<String> result, Registry<T> registry, boolean includeTags) {
        registry.keySet().stream().map(ResourceLocation::toString).forEach(result::add);
        if (includeTags) registry.getTags().forEach(tag ->
                result.add("#" + tag.getFirst().location()));
    }

    private static <T> void addLookup(Set<String> result, HolderLookup.RegistryLookup<T> registry,
                                      boolean includeTags) {
        registry.listElementIds().map(ResourceKey::location).map(ResourceLocation::toString).forEach(result::add);
        if (includeTags) registry.listTagIds().map(TagKey::location)
                .map(ResourceLocation::toString).map(value -> "#" + value).forEach(result::add);
    }

    /** Vanilla dynamic-registry tags are not always synchronized to the minecraft registry. */
    static void addKnownTags(Set<String> result, Class<?> constantsClass) {
        for (Field field : constantsClass.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !TagKey.class.isAssignableFrom(field.getType())) continue;
            try {
                if (field.get(null) instanceof TagKey<?> tag) result.add("#" + tag.location());
            } catch (IllegalAccessException ignored) { }
        }
    }

    /** Dynamic registries may expose no entries minecraft-side; their vanilla keys are still known. */
    static void addKnownRegistryKeys(Set<String> result, Class<?> constantsClass) {
        for (Field field : constantsClass.getFields()) {
            if (!Modifier.isStatic(field.getModifiers())
                    || !ResourceKey.class.isAssignableFrom(field.getType())) continue;
            try {
                if (field.get(null) instanceof ResourceKey<?> key) result.add(key.location().toString());
            } catch (IllegalAccessException ignored) { }
        }
    }

    private ConditionSuggestionCatalog() { }
}




package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.RegistryKey;

import net.minecraft.tags.ITag;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biomes;
import net.minecraft.world.gen.feature.structure.StructureFeatures;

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
            case ENTITY -> addRegistry(result, Registry.ENTITY_TYPE, true);
            case ITEM -> addRegistry(result, Registry.ITEM, true);
            case BLOCK -> addRegistry(result, Registry.BLOCK, false);
            case BIOME -> {
                addKnownRegistryKeys(result, Biomes.class);
                fr.zazac1.customloottables.LegacyWorldgenSelectors.vanillaTagIds("biome").forEach(id -> result.add("#" + id));
                ClientLootTablePreviewLoader.discoverTagIds("tags/biomes").forEach(id -> result.add("#" + id));
                managers().forEach(manager -> manager.registry(Registry.BIOME_REGISTRY)
                        .ifPresent(registry -> addRegistry(result, registry, true)));
            }
            case STRUCTURE -> {
                addRegistry(result, Registry.STRUCTURE_FEATURE, true);
                addRegistry(result, net.minecraft.util.registry.WorldGenRegistries.CONFIGURED_STRUCTURE_FEATURE, true);
                fr.zazac1.customloottables.LegacyWorldgenSelectors.vanillaTagIds("structure").forEach(id -> result.add("#" + id));
                managers().forEach(manager -> manager.registry(Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY)
                        .ifPresent(registry -> addRegistry(result, registry, true)));
            }
            case ENCHANTMENT -> {
                addKnownRegistryKeys(result, Enchantments.class);
                fr.zazac1.customloottables.LegacyWorldgenSelectors.vanillaTagIds("enchantment").forEach(id -> result.add("#" + id));
                addRegistry(result, Registry.ENCHANTMENT, true);
            }
            case DAMAGE_TAG -> {
                result.addAll(Java8.list("#minecraft:is_fire", "#minecraft:is_projectile",
                        "#minecraft:is_explosion", "#minecraft:bypasses_armor",
                        "#minecraft:bypasses_invulnerability", "#minecraft:is_fall"));
            }
            case DIMENSION -> addDimensions(result);
        }
        return result.stream().sorted().collect(java.util.stream.Collectors.toList());
    }

    static List<String> matches(List<String> values, String input, int limit) {
        String query = input == null ? "" : input.trim().toLowerCase(Locale.ROOT);
        if (values == null || values.isEmpty()) return Java8.list();
        if (query.isEmpty()) return values.stream().sorted().limit(Math.max(1, limit)).collect(java.util.stream.Collectors.toList());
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
                .limit(Math.max(1, limit)).collect(java.util.stream.Collectors.toList());
    }

    private static List<DynamicRegistries> managers() {
        Minecraft minecraft = Minecraft.getInstance();
        List<DynamicRegistries> result = new ArrayList<>();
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
        if (!includeTags) return;
        net.minecraft.tags.ITagCollectionSupplier supplier = net.minecraft.tags.TagCollectionManager.getInstance();
        net.minecraft.tags.ITagCollection<?> tags = registry == Registry.ITEM ? supplier.getItems()
                : registry == Registry.ENTITY_TYPE ? supplier.getEntityTypes()
                : registry == Registry.BLOCK ? supplier.getBlocks()
                : registry == Registry.ENCHANTMENT ? supplier.getCustomTagTypes().get(net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getRegistryName())
                : supplier.getCustomTagTypes().get(registry.key().location());
        if (tags != null) tags.getAvailableTags().forEach(id -> result.add("#" + id));
        String folder = registry == Registry.ITEM ? "tags/items" : registry == Registry.ENCHANTMENT ? "tags/enchantments" : "tags/" + registry.key().location().getPath();
        ClientLootTablePreviewLoader.discoverTagIds(folder).forEach(id -> result.add("#" + id));
    }

    /** Vanilla dynamic-registry tags are not always synchronized to the minecraft registry. */
    static void addKnownTags(Set<String> result, Class<?> constantsClass) {
        for (Field field : constantsClass.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !ITag.INamedTag.class.isAssignableFrom(field.getType())) continue;
            try {
                if (field.get(null) instanceof ITag.INamedTag<?> tag) result.add("#" + tag.getName());
            } catch (IllegalAccessException ignored) { }
        }
    }

    /** Dynamic registries may expose no entries minecraft-side; their vanilla keys are still known. */
    static void addKnownRegistryKeys(Set<String> result, Class<?> constantsClass) {
        for (Field field : constantsClass.getFields()) {
            if (!Modifier.isStatic(field.getModifiers())
                    || !(RegistryKey.class.isAssignableFrom(field.getType()) || net.minecraft.world.gen.feature.StructureFeature.class.isAssignableFrom(field.getType()))) continue;
            try {
                Object value = field.get(null);
                if (value instanceof RegistryKey<?> key) result.add(key.location().toString());
                else if (value instanceof net.minecraft.world.gen.feature.StructureFeature<?, ?> feature) {
                    ResourceLocation id = net.minecraft.util.registry.WorldGenRegistries.CONFIGURED_STRUCTURE_FEATURE.getKey(feature);
                    if (id != null) result.add(id.toString());
                }
            } catch (IllegalAccessException ignored) { }
        }
    }

    private ConditionSuggestionCatalog() { }
}

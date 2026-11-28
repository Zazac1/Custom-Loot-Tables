package fr.zazac1.customloottables;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.tags.ITag;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SharedSeedRandom;
import net.minecraft.util.math.*;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.registry.WorldGenRegistries;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.feature.StructureFeature;
import net.minecraft.world.gen.feature.structure.*;
import net.minecraft.world.gen.settings.StructureSeparationSettings;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.registries.ForgeRegistries;

/** Resolves portable selectors against the actual 1.16 registries and biome generation settings. */
public final class LegacyWorldgenSelectors {
    private static final Map<String, List<String>> TAG_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    static void clearCaches() { TAG_CACHE.clear(); }
    private static final JsonObject VANILLA_TAGS = loadVanillaTags();
    private static JsonObject loadVanillaTags() {
        try (InputStream in = LegacyWorldgenSelectors.class.getResourceAsStream("/assets/customloottables/compat/worldgen-tags.json")) {
            if (in == null) throw new IOException("Missing worldgen compatibility catalogue");
            return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException error) { throw new ExceptionInInitializerError(error); }
    }
    @SuppressWarnings("unchecked")
    public static <T> ITag<T> nativeTag(net.minecraft.tags.ITagCollectionSupplier supplier, net.minecraftforge.registries.IForgeRegistry<?> registry, ResourceLocation id) {
        if (registry == null) return null;
        net.minecraft.tags.ITagCollection<T> collection = (net.minecraft.tags.ITagCollection<T>)supplier.getCustomTagTypes().get(registry.getRegistryName());
        return collection == null ? null : collection.getTag(id);
    }
    static boolean enchantmentTagContains(net.minecraft.enchantment.Enchantment enchantment, String selector) {
        return enchantmentTagContains(enchantment, selector, new HashSet<>());
    }
    private static boolean enchantmentTagContains(net.minecraft.enchantment.Enchantment enchantment, String selector, Set<String> visited) {
        if (!selector.startsWith("#")) return Registry.ENCHANTMENT.getKey(enchantment).equals(ResourceLocation.tryParse(selector));
        ResourceLocation id = ResourceLocation.tryParse(selector.substring(1));
        if (id == null || !visited.add(id.toString())) return false;
        ITag<net.minecraft.enchantment.Enchantment> nativeTag = nativeTag(net.minecraft.tags.TagCollectionManager.getInstance(), ForgeRegistries.ENCHANTMENTS, id);
        if (nativeTag != null) return nativeTag.contains(enchantment);
        for (String value : registryTagValues("enchantment", id)) {
            if (enchantmentTagContains(enchantment, value, new HashSet<>(visited))) return true;
        }
        return false;
    }
    static boolean tagOverride(String kind, ResourceLocation id) {
        net.minecraft.resources.IResourceManager resources = LootTablePreviewService.resourceManager();
        if (resources == null) return false;
        for (String folder : Arrays.asList("tags/" + kind + "s", "tags/" + kind))
            if (resources.hasResource(new ResourceLocation(id.getNamespace(), folder + "/" + id.getPath() + ".json"))) return true;
        return false;
    }
    private static List<String> registryTagValues(String kind, ResourceLocation id) {
        net.minecraft.resources.IResourceManager resources = LootTablePreviewService.resourceManager();
        return TAG_CACHE.computeIfAbsent("registry:" + System.identityHashCode(resources) + ":" + kind + ":" + id, ignored -> {
            JsonArray entries = new JsonArray();
            JsonObject defaults = VANILLA_TAGS.getAsJsonObject(kind);
            if (defaults != null && defaults.has(id.toString())) entries = Java8.jsonCopy(defaults.get(id.toString()).getAsJsonArray());
            if (resources != null) for (String folder : Arrays.asList("tags/" + kind + "s", "tags/" + kind)) {
                try {
                    for (net.minecraft.resources.IResource resource : resources.getResources(new ResourceLocation(id.getNamespace(), folder + "/" + id.getPath() + ".json"))) {
                        try (InputStream stream = resource.getInputStream()) {
                            JsonObject tag = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                            if (tag.has("replace") && tag.get("replace").getAsBoolean()) entries = new JsonArray();
                            if (tag.has("values")) for (JsonElement value : tag.getAsJsonArray("values")) entries.add(value);
                        }
                    }
                } catch (FileNotFoundException absent) { }
                catch (IOException error) { CustomLootTablesMod.LOGGER.warn("Could not read registry tag {}", id, error); }
            }
            List<String> result = new ArrayList<>();
            for (JsonElement element : entries) result.add(element.isJsonPrimitive() ? element.getAsString() : element.getAsJsonObject().get("id").getAsString());
            return Collections.unmodifiableList(result);
        });
    }
    static boolean damageTagContains(net.minecraft.util.DamageSource source, String tag) {
        String name = source.getMsgId();
        if ("mob".equals(name)) name = "mob_attack";
        else if ("player".equals(name)) name = "player_attack";
        else if ("explosion.player".equals(name)) name = "player_explosion";
        else if ("dryout".equals(name)) name = "dry_out";
        else name = name.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        ResourceLocation id = ResourceLocation.tryParse(name);
        ResourceLocation selector = ResourceLocation.tryParse(tag);
        return id != null && selector != null && damageTagContains(id, selector, new HashSet<>());
    }
    private static boolean damageTagContains(ResourceLocation damage, ResourceLocation tag, Set<String> visited) {
        if (!visited.add(tag.toString())) return false;
        for (String value : registryTagValues("damage_type", tag)) {
            if (value.startsWith("#")) {
                ResourceLocation nested = ResourceLocation.tryParse(value.substring(1));
                if (nested != null && damageTagContains(damage, nested, new HashSet<>(visited))) return true;
            } else if (damage.equals(ResourceLocation.tryParse(value))) return true;
        }
        return false;
    }

    static JsonElement selector(String value) { return new JsonPrimitive(value == null ? "" : value.trim()); }
    static List<String> values(JsonElement value) {
        List<String> result = new ArrayList<>();
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) result.add(value.getAsString());
        else if (value != null && value.isJsonArray()) for (JsonElement entry : value.getAsJsonArray()) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) throw new JsonSyntaxException("A registry selector must contain strings");
            result.add(entry.getAsString());
        }
        else throw new JsonSyntaxException("Expected a registry identifier, tag, or list");
        return result;
    }
    public static Set<String> vanillaTagIds(String kind) {
        JsonObject tags = VANILLA_TAGS.getAsJsonObject(kind);
        return tags == null ? Collections.emptySet() : Collections.unmodifiableSet(Java8.keys(tags));
    }
    private static List<String> tagValues(ServerWorld world, String kind, ResourceLocation tag) {
        String key = System.identityHashCode(world == null ? null : world.getServer().getDataPackRegistries().getResourceManager()) + ":" + kind + ":" + tag;
        return TAG_CACHE.computeIfAbsent(key, ignored -> loadTagValues(world, kind, tag));
    }
    private static List<String> loadTagValues(ServerWorld world, String kind, ResourceLocation tag) {
        JsonArray values = new JsonArray();
        JsonObject tags = VANILLA_TAGS.getAsJsonObject(kind);
        if (tags != null && tags.has(tag.toString())) values = Java8.jsonCopy(tags.getAsJsonArray(tag.toString()));
        if (world != null) {
            ResourceLocation path = new ResourceLocation(tag.getNamespace(), "tags/worldgen/" + kind + "/" + tag.getPath() + ".json");
            try {
                for (net.minecraft.resources.IResource resource : world.getServer().getDataPackRegistries().getResourceManager().getResources(path)) {
                    try (InputStream stream = resource.getInputStream()) {
                        JsonObject json = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                        if (json.has("replace") && json.get("replace").getAsBoolean()) values = new JsonArray();
                        if (json.has("values")) for (JsonElement entry : json.getAsJsonArray("values")) values.add(entry);
                    }
                }
            } catch (FileNotFoundException ignored) { }
            catch (IOException error) { CustomLootTablesMod.LOGGER.warn("Could not read worldgen tag {}", tag, error); }
        }
        List<String> result = new ArrayList<>();
        for (JsonElement value : values) {
            if (value.isJsonPrimitive()) result.add(value.getAsString());
            else if (value.isJsonObject() && value.getAsJsonObject().has("id")) result.add(value.getAsJsonObject().get("id").getAsString());
        }
        return result;
    }
    static boolean biomeMatches(ServerWorld world, String selector, Biome biome, ResourceLocation id) {
        return biomeMatches(world, selector, biome, id, new HashSet<>());
    }
    private static boolean biomeMatches(ServerWorld world, String selector, Biome biome, ResourceLocation id, Set<String> visited) {
        if (selector == null || id == null) return false;
        if (!selector.startsWith("#")) return id.equals(ResourceLocation.tryParse(selector));
        ResourceLocation tagId = ResourceLocation.tryParse(selector.substring(1));
        if (tagId == null || !visited.add(tagId.toString())) return false;
        if (world != null) {
            ITag<Biome> tag = nativeTag(world.getServer().getTags(), ForgeRegistries.BIOMES, tagId);
            if (tag != null) return tag.contains(biome);
        }
        for (String value : tagValues(world, "biome", tagId)) if (biomeMatches(world, value, biome, id, new HashSet<>(visited))) return true;
        return false;
    }
    static List<Target> structures(ServerWorld world, JsonElement selector, boolean implicitTag) {
        Map<String, Target> result = new LinkedHashMap<>();
        for (String value : values(selector)) structures(world, value, implicitTag, new HashSet<>(), result);
        return new ArrayList<>(result.values());
    }
    private static void structures(ServerWorld world, String selector, boolean implicitTag, Set<String> visited, Map<String, Target> result) {
        boolean isTag = selector.startsWith("#");
        ResourceLocation id = ResourceLocation.tryParse(isTag ? selector.substring(1) : selector);
        if (id == null) return;
        if (isTag && "minecraft".equals(id.getNamespace())) {
            if ("villages".equals(id.getPath())) id = new ResourceLocation("minecraft:village");
            else if ("ruined_portals".equals(id.getPath())) id = new ResourceLocation("minecraft:ruined_portal");
            else if ("ocean_ruins".equals(id.getPath())) id = new ResourceLocation("minecraft:ocean_ruin");
        }
        if (isTag || (implicitTag && vanillaTagIds("structure").contains(id.toString()))) {
            if (!visited.add(id.toString())) return;
            ITag<Structure<?>> nativeTag = nativeTag(world.getServer().getTags(), ForgeRegistries.STRUCTURE_FEATURES, id);
            if (nativeTag != null) {
                for (Structure<?> feature : nativeTag.getValues()) result.put(Registry.STRUCTURE_FEATURE.getKey(feature).toString(), new Target(feature, null));
                return;
            }
            for (String value : tagValues(world, "structure", id)) structures(world, value, false, new HashSet<>(visited), result);
            return;
        }
        Structure<?> base = Registry.STRUCTURE_FEATURE.get(id);
        if (base != null) { result.put(id.toString(), new Target(base, null)); return; }
        StructureFeature<?, ?> configured = world.registryAccess().registryOrThrow(Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY).get(id);
        if (configured == null) configured = WorldGenRegistries.CONFIGURED_STRUCTURE_FEATURE.get(id);
        if (configured != null) result.put(id.toString(), new Target(configured.feature, configured));
    }
    static final class Target {
        final Structure<?> feature;
        final StructureFeature<?, ?> configured;
        Target(Structure<?> feature, StructureFeature<?, ?> configured) { this.feature = feature; this.configured = configured; }
        boolean matches(ServerWorld world, StructureStart<?> start) {
            if (configured == null) return true;
            // 1.16 stores the base feature in StructureStart; its variant comes from the start biome.
            Biome biome = world.getUncachedNoiseBiome((start.getChunkX() << 2) + 2, 0, (start.getChunkZ() << 2) + 2);
            for (java.util.function.Supplier<StructureFeature<?, ?>> supplier : biome.getGenerationSettings().structures()) {
                StructureFeature<?, ?> actual = supplier.get();
                if (actual == configured) return true;
                JsonElement desired = encoded(configured);
                if (actual.feature == feature && !desired.isJsonNull() && encoded(actual).equals(desired)) return true;
            }
            return false;
        }
        private JsonElement encoded(StructureFeature<?, ?> value) {
            return StructureFeature.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, value).result().orElse(JsonNull.INSTANCE);
        }
        StructureStart<?> nearest(ServerWorld world, BlockPos origin, int radius, boolean skip) {
            StructureSeparationSettings placement = world.getChunkSource().getGenerator().getSettings().getConfig(feature);
            if (feature == Structure.STRONGHOLD || placement == null) {
                BlockPos position = world.findNearestMapFeature(feature, origin, radius, false);
                if (position == null) return null;
                net.minecraft.world.chunk.IChunk chunk = world.getChunk(position.getX() >> 4, position.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS);
                StructureStart<?> start = world.structureFeatureManager().getStartForFeature(SectionPos.of(chunk.getPos(), 0), feature, chunk);
                return start != null && start.isValid() && (!skip || start.canBeReferenced()) && matches(world, start) ? start : null;
            }
            SharedSeedRandom random = new SharedSeedRandom();
            // The native placement spiral, with the configured-feature filter applied before selection.
            for (int ring = 0; ring <= radius; ring++) for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                if (Math.abs(dx) != ring && Math.abs(dz) != ring) continue;
                ChunkPos pos = feature.getPotentialFeatureChunk(placement, world.getSeed(), random,
                        (origin.getX() >> 4) + placement.spacing() * dx, (origin.getZ() >> 4) + placement.spacing() * dz);
                net.minecraft.world.chunk.IChunk chunk = world.getChunk(pos.x, pos.z, ChunkStatus.STRUCTURE_STARTS);
                StructureStart<?> start = world.structureFeatureManager().getStartForFeature(SectionPos.of(pos, 0), feature, chunk);
                if (start != null && start.isValid() && (!skip || start.canBeReferenced()) && matches(world, start)) return start;
            }
            return null;
        }
    }
    private LegacyWorldgenSelectors() { }
}

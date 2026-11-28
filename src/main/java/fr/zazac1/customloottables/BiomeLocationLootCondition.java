package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import net.minecraft.loot.ILootSerializer;
import net.minecraft.loot.LootConditionType;
import net.minecraft.loot.LootContext;
import net.minecraft.loot.LootParameter;
import net.minecraft.loot.LootParameters;
import net.minecraft.loot.conditions.ILootCondition;
import net.minecraft.tags.ITag;
import net.minecraft.tags.ITagCollection;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.registries.ForgeRegistries;

/** Checks the biome at the loot origin without vanilla's unrelated canSetBlock guard. */
public final class BiomeLocationLootCondition implements ILootCondition {
    private final String selector;
    public BiomeLocationLootCondition(String selector) { this.selector = selector == null ? "" : selector.trim(); }
    public String selector() { return selector; }
    @Override public LootConditionType getType() { return CustomLootTablesMod.BIOME_LOCATION_CONDITION; }
    @Override public boolean test(LootContext context) {
        // LootParameters.ORIGIN is the 1.16 MCP name of modern LootContextParameters.ORIGIN.
        Vector3d origin = context.getParamOrNull(LootParameters.ORIGIN);
        if (origin == null) return false;
        Biome biome = context.getLevel().getBiome(new BlockPos(origin));
        ResourceLocation biomeId = context.getLevel().registryAccess().registryOrThrow(Registry.BIOME_REGISTRY).getKey(biome);
        ResourceLocation dimension = context.getLevel().dimension().location();
        if (selector.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(selector.substring(1));
            if (tagId != null) {
                // ITag is the 1.16 registry-backed equivalent of modern TagKey/HolderSet membership.
                ITagCollection<Biome> biomeTags = context.getLevel().getServer().getTags()
                    .getCustomTypeCollection(ForgeRegistries.BIOMES);
                ITag<Biome> tag = biomeTags.getTag(tagId);
                if (tag != null) return tag.contains(biome);
            }
        }
        return matches(selector, biomeId, biome.getBiomeCategory(), dimension);
    }
    static boolean matches(String selector, ResourceLocation biomeId, Biome.Category category, ResourceLocation dimension) {
        if (selector == null || biomeId == null) return false;
        String cleaned = selector.trim().toLowerCase(Locale.ROOT);
        if (!cleaned.startsWith("#")) return cleaned.equals(biomeId.toString());
        String tag = cleaned.substring(1);
        if (tag.endsWith("is_overworld")) return dimension != null && "minecraft:overworld".equals(dimension.toString());
        if (tag.endsWith("is_nether")) return dimension != null && "minecraft:the_nether".equals(dimension.toString());
        if (tag.endsWith("is_end")) return dimension != null && "minecraft:the_end".equals(dimension.toString());
        if (tag.endsWith("is_ocean")) return category == Biome.Category.OCEAN;
        return false;
    }
    @Override public Set<LootParameter<?>> getReferencedContextParams() { return Collections.<LootParameter<?>>singleton(LootParameters.ORIGIN); }
    public static final class Serializer implements ILootSerializer<BiomeLocationLootCondition> {
        @Override public void serialize(JsonObject json, BiomeLocationLootCondition value, JsonSerializationContext context) {
            if (value.selector.startsWith("#")) json.addProperty("biomes", value.selector);
            else { JsonArray array = new JsonArray(); array.add(value.selector); json.add("biomes", array); }
        }
        @Override public BiomeLocationLootCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            return new BiomeLocationLootCondition(readSelector(json.get("biomes")));
        }
    }
    static String readSelector(JsonElement element) {
        if (element == null) return "";
        if (element.isJsonPrimitive()) return element.getAsString();
        if (element.isJsonArray() && element.getAsJsonArray().size() > 0) return element.getAsJsonArray().get(0).getAsString();
        return "";
    }
}

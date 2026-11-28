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
    private final JsonElement selectors;
    public BiomeLocationLootCondition(String selector) { this(LegacyWorldgenSelectors.selector(selector)); }
    private BiomeLocationLootCondition(JsonElement selectors) { LegacyWorldgenSelectors.values(selectors); this.selectors = Java8.jsonCopy(selectors); }
    public String selector() { return readSelector(selectors); }
    @Override public LootConditionType getType() { return CustomLootTablesMod.BIOME_LOCATION_CONDITION; }
    @Override public boolean test(LootContext context) {
        Vector3d origin = context.getParamOrNull(LootParameters.ORIGIN);
        if (origin == null) return false;
        Biome biome = context.getLevel().getBiome(new BlockPos(origin));
        ResourceLocation id = context.getLevel().registryAccess().registryOrThrow(Registry.BIOME_REGISTRY).getKey(biome);
        for (String selector : LegacyWorldgenSelectors.values(selectors)) {
            if (LegacyWorldgenSelectors.biomeMatches(context.getLevel(), selector, biome, id)) return true;
        }
        return false;
    }
    static boolean matches(String selector, ResourceLocation biomeId, Biome.Category category, ResourceLocation dimension) {
        return LegacyWorldgenSelectors.biomeMatches(null, selector, null, biomeId);
    }
    @Override public Set<LootParameter<?>> getReferencedContextParams() { return Collections.<LootParameter<?>>singleton(LootParameters.ORIGIN); }
    public static final class Serializer implements ILootSerializer<BiomeLocationLootCondition> {
        @Override public void serialize(JsonObject json, BiomeLocationLootCondition value, JsonSerializationContext context) {
            json.add("biomes", Java8.jsonCopy(value.selectors));
        }
        @Override public BiomeLocationLootCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            return new BiomeLocationLootCondition(json.get("biomes"));
        }
    }
    static String readSelector(JsonElement element) {
        if (element == null) return "";
        if (element.isJsonPrimitive()) return element.getAsString();
        if (element.isJsonArray() && element.getAsJsonArray().size() > 0) return element.getAsJsonArray().get(0).getAsString();
        return "";
    }
}

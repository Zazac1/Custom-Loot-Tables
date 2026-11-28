package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.Serializer;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.phys.Vec3;
import java.util.Set;

/** Checks the biome at the loot origin without vanilla's unrelated canSetBlock guard. */
public record BiomeLocationLootCondition(String selector) implements LootItemCondition {
    @Override public LootItemConditionType getType() { return CustomLootTablesMod.BIOME_LOCATION_CONDITION.get(); }

    @Override public boolean test(LootContext context) {
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null) return false;
        Holder<Biome> biome = context.getLevel().getBiome(new BlockPos(origin));
        ResourceLocation id = parseId(selector);
        if (id == null) return false;
        return selector.startsWith("#") ? biome.is(TagKey.create(Registry.BIOME_REGISTRY, id))
                : biome.is(ResourceKey.create(Registry.BIOME_REGISTRY, id));
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return Set.of(LootContextParams.ORIGIN); }

    private static ResourceLocation parseId(String value) {
        String cleaned = value == null ? "" : value.strip();
        if (cleaned.startsWith("#")) cleaned = cleaned.substring(1);
        return ResourceLocation.tryParse(cleaned);
    }

    public static final class JsonSerializer implements Serializer<BiomeLocationLootCondition> {
        @Override public void serialize(JsonObject json, BiomeLocationLootCondition value,
                                        JsonSerializationContext context) {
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
        if (element.isJsonArray() && element.getAsJsonArray().size() > 0)
            return element.getAsJsonArray().get(0).getAsString();
        return "";
    }
}

package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.feature.ConfiguredStructureFeature;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.Serializer;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.phys.Vec3;
import java.util.Set;

/** Tests the complete structure area instead of only each generated piece. */
public record StructureAreaLootCondition(String selector) implements LootItemCondition {
    @Override public LootItemConditionType getType() { return CustomLootTablesMod.STRUCTURE_AREA_CONDITION.get(); }

    @Override public boolean test(LootContext context) {
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null) return false;
        BlockPos position = new BlockPos(origin);
        if (!context.getLevel().isInWorldBounds(position)) return false;
        String cleaned = selector == null ? "" : selector.strip();
        boolean tag = cleaned.startsWith("#");
        if (tag) cleaned = cleaned.substring(1);
        ResourceLocation id = ResourceLocation.tryParse(cleaned);
        if (id == null) return false;
        Registry<ConfiguredStructureFeature<?, ?>> registry = context.getLevel().registryAccess()
                .registryOrThrow(Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY);
        java.util.function.Predicate<ConfiguredStructureFeature<?, ?>> selected;
        if (tag) {
            TagKey<ConfiguredStructureFeature<?, ?>> key = TagKey.create(
                    Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY, id);
            selected = structure -> registry.getResourceKey(structure)
                    .flatMap(registry::getHolder).map(holder -> holder.is(key)).orElse(false);
        } else {
            ConfiguredStructureFeature<?, ?> expected = registry.get(id);
            if (expected == null) return false;
            selected = structure -> structure == expected;
        }
        return context.getLevel().structureFeatureManager().startsForFeature(SectionPos.of(position), selected)
                .stream().anyMatch(start -> start.isValid() && start.getBoundingBox().isInside(position));
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return Set.of(LootContextParams.ORIGIN); }

    public static final class JsonSerializer implements Serializer<StructureAreaLootCondition> {
        @Override public void serialize(JsonObject json, StructureAreaLootCondition value, JsonSerializationContext context) {
            if (value.selector.startsWith("#")) json.addProperty("structures", value.selector);
            else { JsonArray array = new JsonArray(); array.add(value.selector); json.add("structures", array); }
        }
        @Override public StructureAreaLootCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            return new StructureAreaLootCondition(BiomeLocationLootCondition.readSelector(json.get("structures")));
        }
    }
}



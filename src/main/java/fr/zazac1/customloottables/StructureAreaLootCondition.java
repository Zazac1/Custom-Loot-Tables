package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonDeserializationContext;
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
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.SectionPos;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.gen.feature.structure.Structure;

/** Tests the complete structure area instead of only each generated piece. */
public final class StructureAreaLootCondition implements ILootCondition {
    private final JsonElement selectors;
    public StructureAreaLootCondition(String selector) { this(LegacyWorldgenSelectors.selector(selector)); }
    private StructureAreaLootCondition(JsonElement selectors) { LegacyWorldgenSelectors.values(selectors); this.selectors = Java8.jsonCopy(selectors); }
    public String selector() { return BiomeLocationLootCondition.readSelector(selectors); }
    @Override public LootConditionType getType() { return CustomLootTablesMod.STRUCTURE_AREA_CONDITION; }
    @Override public boolean test(LootContext context) {
        Vector3d origin = context.getParamOrNull(LootParameters.ORIGIN);
        if (origin == null) return false;
        BlockPos position = new BlockPos(origin);
        for (LegacyWorldgenSelectors.Target target : LegacyWorldgenSelectors.structures(context.getLevel(), selectors, false)) {
            if (context.getLevel().structureFeatureManager().startsForFeature(SectionPos.of(position), target.feature)
                    .anyMatch(start -> start.isValid() && start.getBoundingBox().isInside(position) && target.matches(context.getLevel(), start))) return true;
        }
        return false;
    }
    static String normalizedStructureId(String selector) {
        String cleaned = selector == null ? "" : selector.trim().toLowerCase(Locale.ROOT);
        if (cleaned.startsWith("#")) cleaned = cleaned.substring(1);
        if (cleaned.equals("minecraft:villages") || cleaned.equals("minecraft:village")) return "minecraft:village";
        if (cleaned.equals("minecraft:ruined_portals")) return "minecraft:ruined_portal";
        if (cleaned.equals("minecraft:ocean_ruins")) return "minecraft:ocean_ruin";
        return cleaned;
    }
    @Override public Set<LootParameter<?>> getReferencedContextParams() { return Collections.<LootParameter<?>>singleton(LootParameters.ORIGIN); }
    public static final class Serializer implements ILootSerializer<StructureAreaLootCondition> {
        @Override public void serialize(JsonObject json, StructureAreaLootCondition value, JsonSerializationContext context) {
            json.add("structures", Java8.jsonCopy(value.selectors));
        }
        @Override public StructureAreaLootCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            return new StructureAreaLootCondition(json.get("structures"));
        }
    }
}

package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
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
    private final String selector;
    public StructureAreaLootCondition(String selector) { this.selector = selector == null ? "" : selector.trim(); }
    public String selector() { return selector; }
    @Override public LootConditionType getType() { return CustomLootTablesMod.STRUCTURE_AREA_CONDITION; }
    @Override public boolean test(LootContext context) {
        // LootParameters.ORIGIN is the 1.16 MCP equivalent of modern LootContextParameters.ORIGIN.
        Vector3d origin = context.getParamOrNull(LootParameters.ORIGIN);
        if (origin == null) return false;
        BlockPos position = new BlockPos(origin);
        String cleaned = normalizedStructureId(selector);
        ResourceLocation id = ResourceLocation.tryParse(cleaned);
        if (id == null) return false;
        Structure<?> structure = Registry.STRUCTURE_FEATURE.get(id);
        if (structure == null) return false;
        return context.getLevel().structureFeatureManager().startsForFeature(SectionPos.of(position), structure)
                .anyMatch(start -> start.isValid() && start.getBoundingBox().isInside(position));
    }
    static String normalizedStructureId(String selector) {
        String cleaned = selector == null ? "" : selector.trim().toLowerCase(Locale.ROOT);
        if (cleaned.startsWith("#")) cleaned = cleaned.substring(1);
        if (cleaned.endsWith(":villages") || cleaned.endsWith(":village")) return "minecraft:village";
        if (cleaned.endsWith(":ruined_portals")) return "minecraft:ruined_portal";
        if (cleaned.endsWith(":ocean_ruins")) return "minecraft:ocean_ruin";
        return cleaned;
    }
    @Override public Set<LootParameter<?>> getReferencedContextParams() { return Collections.<LootParameter<?>>singleton(LootParameters.ORIGIN); }
    public static final class Serializer implements ILootSerializer<StructureAreaLootCondition> {
        @Override public void serialize(JsonObject json, StructureAreaLootCondition value, JsonSerializationContext context) {
            if (value.selector.startsWith("#")) json.addProperty("structures", value.selector);
            else { JsonArray array = new JsonArray(); array.add(value.selector); json.add("structures", array); }
        }
        @Override public StructureAreaLootCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            return new StructureAreaLootCondition(BiomeLocationLootCondition.readSelector(json.get("structures")));
        }
    }
}

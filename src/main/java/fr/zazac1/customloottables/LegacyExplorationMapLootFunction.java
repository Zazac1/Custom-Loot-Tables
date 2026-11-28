package fr.zazac1.customloottables;

import com.google.gson.*;
import java.util.*;
import net.minecraft.item.*;
import net.minecraft.loot.*;
import net.minecraft.loot.conditions.ILootCondition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.world.gen.feature.structure.StructureStart;
import net.minecraft.world.storage.MapData;
import net.minecraft.world.storage.MapDecoration;

/** Keeps tag destinations and namespaced decorations meaningful on the pre-tag map API. */
public final class LegacyExplorationMapLootFunction extends LootFunction {
    private final JsonElement destination;
    private final String decoration;
    private final int zoom, radius;
    private final boolean skip;
    LegacyExplorationMapLootFunction(ILootCondition[] conditions, JsonElement destination, String decoration, int zoom, int radius, boolean skip) {
        super(conditions); this.destination = Java8.jsonCopy(destination); this.decoration = decoration;
        this.zoom = zoom; this.radius = radius; this.skip = skip;
    }
    @Override public LootFunctionType getType() { return CustomLootTablesMod.EXPLORATION_MAP_FUNCTION; }
    @Override public Set<LootParameter<?>> getReferencedContextParams() { return Collections.<LootParameter<?>>singleton(LootParameters.ORIGIN); }
    static MapDecoration.Type decoration(String value) {
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null || !"minecraft".equals(id.getNamespace())) throw new JsonSyntaxException("Unknown map decoration: " + value);
        try { return MapDecoration.Type.valueOf(id.getPath().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException error) { throw new JsonSyntaxException("Unknown 1.16 map decoration: " + value); }
    }
    @Override protected ItemStack run(ItemStack stack, LootContext context) {
        Vector3d origin = context.getParamOrNull(LootParameters.ORIGIN);
        if (origin == null || stack.getItem() != Items.MAP) return stack;
        BlockPos pos = new BlockPos(origin);
        StructureStart<?> closest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (LegacyWorldgenSelectors.Target target : LegacyWorldgenSelectors.structures(context.getLevel(), destination, true)) {
            StructureStart<?> candidate = target.nearest(context.getLevel(), pos, radius, skip);
            if (candidate == null) continue;
            double current = candidate.getLocatePos().distSqr(pos);
            if (current < distance) { closest = candidate; distance = current; }
        }
        if (closest == null) return stack;
        if (skip) closest.addReference();
        BlockPos location = closest.getLocatePos();
        ItemStack map = FilledMapItem.create(context.getLevel(), location.getX(), location.getZ(), (byte)zoom, true, true);
        FilledMapItem.renderBiomePreviewMap(context.getLevel(), map);
        MapData.addTargetDecoration(map, location, "+", decoration(decoration));
        return map;
    }
    /** Only the runtime copy is adapted; portable configuration JSON remains unchanged. */
    static void adapt(JsonElement value) {
        if (value.isJsonArray()) for (JsonElement child : value.getAsJsonArray()) adapt(child);
        else if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            if (object.has("function") && ("minecraft:exploration_map".equals(object.get("function").getAsString()) || "exploration_map".equals(object.get("function").getAsString()))) {
                object.addProperty("function", "customloottables:exploration_map");
            }
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) adapt(entry.getValue());
        }
    }
    public static final class Serializer extends LootFunction.Serializer<LegacyExplorationMapLootFunction> {
        @Override public void serialize(JsonObject json, LegacyExplorationMapLootFunction value, JsonSerializationContext context) {
            super.serialize(json, value, context);
            json.addProperty("function", "minecraft:exploration_map");
            json.add("destination", Java8.jsonCopy(value.destination)); json.addProperty("decoration", value.decoration);
            json.addProperty("zoom", value.zoom); json.addProperty("search_radius", value.radius); json.addProperty("skip_existing_chunks", value.skip);
        }
        @Override public LegacyExplorationMapLootFunction deserialize(JsonObject json, JsonDeserializationContext context, ILootCondition[] conditions) {
            JsonElement destination = json.has("destination") ? json.get("destination") : new JsonPrimitive("minecraft:mansion");
            LegacyWorldgenSelectors.values(destination);
            String decoration = json.has("decoration") ? json.get("decoration").getAsString() : "minecraft:mansion";
            decoration(decoration);
            int zoom = json.has("zoom") ? json.get("zoom").getAsInt() : 2;
            int radius = json.has("search_radius") ? json.get("search_radius").getAsInt() : 50;
            if (zoom < 0 || zoom > 4 || radius < 1 || radius > 256) throw new JsonSyntaxException("Invalid exploration map zoom or search radius");
            return new LegacyExplorationMapLootFunction(conditions, destination, decoration, zoom, radius,
                    !json.has("skip_existing_chunks") || json.get("skip_existing_chunks").getAsBoolean());
        }
    }
}

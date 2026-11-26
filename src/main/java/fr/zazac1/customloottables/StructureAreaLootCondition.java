package fr.zazac1.customloottables;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.loot.condition.LootConditionType;
import net.minecraft.loot.context.LootContext;
import net.minecraft.loot.context.LootContextParameter;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.registry.RegistryCodecs;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.gen.structure.Structure;

import java.util.Set;

/** Tests the complete structure area instead of only each generated piece. */
public record StructureAreaLootCondition(RegistryEntryList<Structure> structures) implements LootCondition {
    public static final MapCodec<StructureAreaLootCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(RegistryCodecs.entryList(RegistryKeys.STRUCTURE)
                            .fieldOf("structures")
                            .forGetter(StructureAreaLootCondition::structures))
                    .apply(instance, StructureAreaLootCondition::new));

    @Override
    public LootConditionType getType() {
        return CustomLootTablesMod.STRUCTURE_AREA_CONDITION;
    }

    @Override
    public boolean test(LootContext context) {
        Vec3d origin = context.get(LootContextParameters.ORIGIN);
        if (origin == null) return false;
        BlockPos position = BlockPos.ofFloored(origin);
        if (!context.getWorld().canSetBlock(position)) return false;

        return context.getWorld().getStructureAccessor()
                .getStructureStarts(new ChunkPos(position), structure -> structures.stream()
                        .anyMatch(selected -> selected.value() == structure))
                .stream()
                .anyMatch(start -> start.hasChildren() && start.getBoundingBox().contains(position));
    }

    @Override
    public Set<LootContextParameter<?>> getRequiredParameters() {
        return Set.of(LootContextParameters.ORIGIN);
    }
}

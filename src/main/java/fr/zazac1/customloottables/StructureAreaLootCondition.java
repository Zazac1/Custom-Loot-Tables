package fr.zazac1.customloottables;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.HolderSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.Set;

/** Tests the complete structure area instead of only each generated piece. */
public record StructureAreaLootCondition(HolderSet<Structure> structures) implements LootItemCondition {
    public static final MapCodec<StructureAreaLootCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(RegistryCodecs.homogeneousList(Registries.STRUCTURE)
                            .fieldOf("structures")
                            .forGetter(StructureAreaLootCondition::structures))
                    .apply(instance, StructureAreaLootCondition::new));

    @Override
    public LootItemConditionType getType() {
        return CustomLootTablesMod.STRUCTURE_AREA_CONDITION.get();
    }

    @Override
    public boolean test(LootContext context) {
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null) return false;
        BlockPos position = BlockPos.containing(origin);
        if (!context.getLevel().isInWorldBounds(position)) return false;

        return context.getLevel().structureManager()
                .startsForStructure(new ChunkPos(position), structure -> structures.stream()
                        .anyMatch(selected -> selected.value() == structure))
                .stream()
                .anyMatch(start -> start.isValid() && start.getBoundingBox().isInside(position));
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.ORIGIN);
    }
}



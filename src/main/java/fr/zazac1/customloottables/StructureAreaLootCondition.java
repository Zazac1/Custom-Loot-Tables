package fr.zazac1.customloottables;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.HolderSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.Set;

/** Tests the complete structure area instead of only each generated piece. */
public record StructureAreaLootCondition(HolderSet<Structure> structures) implements LootItemCondition.ContextUser, net.minecraft.world.level.storage.loot.LootContextUser {
    public static final MapCodec<StructureAreaLootCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(RegistryCodecs.holderSet(Registries.STRUCTURE)
                            .fieldOf("structures")
                            .forGetter(StructureAreaLootCondition::structures))
                    .apply(instance, StructureAreaLootCondition::new));

    @Override
    public MapCodec<StructureAreaLootCondition> codec() {
        return CODEC;
    }

    @Override
    public boolean test(LootContext context) {
        Vec3 origin = context.getOptional(LootContextParams.ORIGIN);
        if (origin == null) return false;
        BlockPos position = BlockPos.containing(origin);
        if (!context.getLevel().isInWorldBounds(position)) return false;

        var start = context.getLevel().structureManager().getStructureAt(position, structures);
        return start != null && start.getBoundingBox().isInside(position);
    }

    @Override
    public Set<ContextKey<?>> requiredContextParams() {
        return Set.of(LootContextParams.ORIGIN);
    }
    @Override
    public Set<ContextKey<?>> getRequiredParams() {
        return requiredContextParams();
    }

}


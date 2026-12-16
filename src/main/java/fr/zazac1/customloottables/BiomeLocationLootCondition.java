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
import net.minecraft.world.level.biome.Biome;

import java.util.Set;

/** Checks the biome at the loot origin without vanilla's unrelated canSetBlock guard. */
public record BiomeLocationLootCondition(HolderSet<Biome> biomes) implements LootItemCondition.ContextUser, net.minecraft.world.level.storage.loot.LootContextUser {
    public static final MapCodec<BiomeLocationLootCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(RegistryCodecs.holderSet(Registries.BIOME)
                            .fieldOf("biomes")
                            .forGetter(BiomeLocationLootCondition::biomes))
                    .apply(instance, BiomeLocationLootCondition::new));

    @Override
    public MapCodec<BiomeLocationLootCondition> codec() {
        return CODEC;
    }

    @Override
    public boolean test(LootContext context) {
        Vec3 origin = context.getOptional(LootContextParams.ORIGIN);
        return origin != null && biomes.contains(context.getLevel().getBiome(BlockPos.containing(origin)));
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


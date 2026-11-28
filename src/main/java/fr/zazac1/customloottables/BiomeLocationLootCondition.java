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
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.biome.Biome;

import java.util.Set;

/** Checks the biome at the loot origin without vanilla's unrelated canSetBlock guard. */
public record BiomeLocationLootCondition(HolderSet<Biome> biomes) implements LootItemCondition {
    public static final MapCodec<BiomeLocationLootCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(RegistryCodecs.homogeneousList(Registries.BIOME)
                            .fieldOf("biomes")
                            .forGetter(BiomeLocationLootCondition::biomes))
                    .apply(instance, BiomeLocationLootCondition::new));

    @Override
    public LootItemConditionType getType() {
        return CustomLootTablesMod.BIOME_LOCATION_CONDITION.get();
    }

    @Override
    public boolean test(LootContext context) {
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        return origin != null && biomes.contains(context.getLevel().getBiome(BlockPos.containing(origin)));
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.ORIGIN);
    }
}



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
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.biome.Biome;

import java.util.Set;

/** Checks the biome at the loot origin without vanilla's unrelated canSetBlock guard. */
public record BiomeLocationLootCondition(RegistryEntryList<Biome> biomes) implements LootCondition {
    public static final MapCodec<BiomeLocationLootCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(RegistryCodecs.entryList(RegistryKeys.BIOME)
                            .fieldOf("biomes")
                            .forGetter(BiomeLocationLootCondition::biomes))
                    .apply(instance, BiomeLocationLootCondition::new));

    @Override
    public LootConditionType getType() {
        return CustomLootTablesMod.BIOME_LOCATION_CONDITION;
    }

    @Override
    public boolean test(LootContext context) {
        Vec3d origin = context.get(LootContextParameters.ORIGIN);
        return origin != null && biomes.contains(context.getWorld().getBiome(BlockPos.ofFloored(origin)));
    }

    @Override
    public Set<LootContextParameter<?>> getRequiredParameters() {
        return Set.of(LootContextParameters.ORIGIN);
    }
}

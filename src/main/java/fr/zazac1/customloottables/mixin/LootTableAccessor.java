package fr.zazac1.customloottables.mixin;

import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

@Mixin(LootTable.class)
public interface LootTableAccessor {
    @Accessor("pools")
    List<LootPool> customloottables$getPools();

    @Mutable
    @Accessor("pools")
    void customloottables$setPools(List<LootPool> pools);
    @Accessor("functions")
    LootItemFunction[] customloottables$getFunctions();

    @Accessor("randomSequence")
    ResourceLocation customloottables$getRandomSequence();

    @Invoker("<init>")
    static LootTable customloottables$create(LootContextParamSet parameters, ResourceLocation randomSequence, LootPool[] pools, LootItemFunction[] functions) {
        throw new AssertionError("Mixin constructor invoker");
    }
}

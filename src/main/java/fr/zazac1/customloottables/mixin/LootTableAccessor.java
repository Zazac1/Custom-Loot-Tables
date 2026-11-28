package fr.zazac1.customloottables.mixin;

import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(value = LootTable.class, remap = false)
public interface LootTableAccessor {
    @Accessor(value = "pools", remap = false)
    List<LootPool> customloottables$getPools();

    @Mutable
    @Accessor(value = "pools", remap = false)
    void customloottables$setPools(List<LootPool> pools);
}

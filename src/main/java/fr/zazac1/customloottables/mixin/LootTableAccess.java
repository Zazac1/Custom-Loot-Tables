package fr.zazac1.customloottables.mixin;

import java.util.List;
import net.minecraft.loot.*;
import net.minecraft.loot.functions.ILootFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Copies a frozen table without serializing away other mods' runtime functions. */
@Mixin(LootTable.class)
public interface LootTableAccess {
    @Accessor("pools") List<LootPool> customLootTables$pools();
    @Accessor("functions") ILootFunction[] customLootTables$functions();
    @Invoker("<init>") static LootTable customLootTables$create(LootParameterSet parameters, LootPool[] pools, ILootFunction[] functions) {
        throw new AssertionError("Mixin constructor invoker was not applied");
    }
}

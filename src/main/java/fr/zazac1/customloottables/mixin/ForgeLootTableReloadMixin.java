package fr.zazac1.customloottables.mixin;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import fr.zazac1.customloottables.LootTableInjector;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.LootTables;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge does not fire LootTableLoadEvent for world datapacks. Cover every decoded table. */
@Mixin(value = ForgeHooks.class, remap = false)
public abstract class ForgeLootTableReloadMixin {
    @Inject(method = "loadLootTable", at = @At("RETURN"), cancellable = true, remap = false)
    private static void customloottables$apply(Gson gson, ResourceLocation id, JsonElement json,
            boolean custom, LootTables manager, CallbackInfoReturnable<LootTable> callback) {
        callback.setReturnValue(LootTableInjector.applyOverrides(id, callback.getReturnValue()));
    }
}

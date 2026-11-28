package fr.zazac1.customloottables.mixin;

import fr.zazac1.customloottables.RuntimeLootObservationService;
import net.minecraft.inventory.IInventory;
import net.minecraft.loot.LootContext;
import net.minecraft.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observes the final inventory after table execution and same-call tail injections. */
@Mixin(value = LootTable.class, priority = 500)
public abstract class LootTableObservationMixin {
    @Inject(method = "fill", at = @At("RETURN"))
    private void customLootTables$observeFinalInventory(IInventory inventory, LootContext parameters, CallbackInfo ci) {
        LootTable table = (LootTable)(Object)this;
        RuntimeLootObservationService.Sample sample = RuntimeLootObservationService.claimSample(table);
        if (sample == null) return;
        parameters.getLevel().getServer().execute(() -> RuntimeLootObservationService.observe(sample, inventory));
    }
}

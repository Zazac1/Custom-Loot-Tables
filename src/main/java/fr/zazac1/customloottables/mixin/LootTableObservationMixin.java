package fr.zazac1.customloottables.mixin;

import fr.zazac1.customloottables.RuntimeLootObservationService;
import net.minecraft.world.Container;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.LootParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observes the final inventory after table execution and any tail injection by another mod. */
@Mixin(value = LootTable.class, priority = 500)
public abstract class LootTableObservationMixin {
    @Inject(method = "fill", at = @At("RETURN"), remap = false)
    private void customLootTables$observeFinalInventory(Container inventory,
                                                        LootParams parameters,
                                                        long seed, CallbackInfo ci) {
        LootTable table = (LootTable) (Object) this;
        RuntimeLootObservationService.Sample sample = RuntimeLootObservationService.claimSample(table);
        if (sample == null) return;
        // Deferring to the server queue guarantees every same-call tail hook has completed.
        parameters.getLevel().getServer().execute(() ->
                RuntimeLootObservationService.observe(sample, inventory));
    }
}



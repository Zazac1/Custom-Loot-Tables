package fr.zazac1.customloottables.mixin;

import fr.zazac1.customloottables.RuntimeLootObservationService;
import net.minecraft.world.Container;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observes final inventory contents after the table and every lower-priority tail hook ran. */
@Mixin(value = LootTable.class, priority = 500)
public abstract class LootTableObservationMixin {
    @Inject(method = "fill", at = @At("RETURN"))
    private void customLootTables$observeFinalInventory(Container inventory, LootContext context, CallbackInfo ci) {
        LootTable table = (LootTable) (Object) this;
        RuntimeLootObservationService.Sample sample = RuntimeLootObservationService.claimSample(table);
        if (sample == null) return;
        context.getLevel().getServer().execute(() -> RuntimeLootObservationService.observe(sample, inventory));
    }
}

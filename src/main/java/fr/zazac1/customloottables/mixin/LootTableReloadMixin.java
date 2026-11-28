package fr.zazac1.customloottables.mixin;

import com.google.gson.JsonElement;
import fr.zazac1.customloottables.LootTableInjector;
import java.util.*;
import net.minecraft.loot.*;
import net.minecraft.profiler.IProfiler;
import net.minecraft.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge skips LootTableLoadEvent for user datapacks; apply once after the complete reload instead. */
@Mixin(value = LootTableManager.class, priority = 500)
public abstract class LootTableReloadMixin {
    @Shadow private Map<ResourceLocation, LootTable> tables;
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/resources/IResourceManager;Lnet/minecraft/profiler/IProfiler;)V", at = @At("HEAD"))
    private void customLootTables$begin(Map<ResourceLocation, JsonElement> json, IResourceManager resources, IProfiler profiler, CallbackInfo callback) {
        LootTableInjector.beginReload(resources);
    }
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/resources/IResourceManager;Lnet/minecraft/profiler/IProfiler;)V", at = @At("TAIL"))
    private void customLootTables$apply(Map<ResourceLocation, JsonElement> json, IResourceManager resources, IProfiler profiler, CallbackInfo callback) {
        Map<ResourceLocation, LootTable> updated = new LinkedHashMap<>();
        tables.forEach((id, table) -> updated.put(id, LootTableInjector.applyOverrides(id, table, (LootTableManager)(Object)this)));
        tables = Collections.unmodifiableMap(updated);
    }
}

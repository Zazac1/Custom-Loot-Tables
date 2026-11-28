package fr.zazac1.customloottables;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.HolderLookup;

import java.util.Set;
import java.util.ArrayList;
import java.util.List;

/** Combines reloadable datapack registries with the built-in item/block/etc. registries. */
final class RegistryLookupSupport {
    static HolderLookup.Provider full(HolderLookup.Provider dynamic) {
        if (dynamic == null) return null;
        Set<ResourceKey<? extends Registry<?>>> dynamicKeys = dynamic.listRegistryKeys()
                .collect(java.util.stream.Collectors.toSet());
        List<HolderLookup.RegistryLookup<?>> lookups = new ArrayList<>();
        dynamic.listRegistries().forEach(lookups::add);
        BuiltInRegistries.REGISTRY.stream()
                .filter(registry -> !dynamicKeys.contains(registry.key()))
                .forEach(registry -> lookups.add((HolderLookup.RegistryLookup<?>) registry));
        return HolderLookup.Provider.create(lookups.stream());
    }

    static HolderLookup.Provider withLootTables(HolderLookup.Provider dynamic, Registry<net.minecraft.world.level.storage.loot.LootTable> tables) {
        HolderLookup.Provider combined = full(dynamic);
        if (combined == null) return null;
        return HolderLookup.Provider.create(java.util.stream.Stream.concat(
                combined.listRegistries().filter(lookup -> !lookup.key().equals(net.minecraft.core.registries.Registries.LOOT_TABLE)),
                java.util.stream.Stream.of((HolderLookup.RegistryLookup<?>) tables)));
    }

    private RegistryLookupSupport() { }
}

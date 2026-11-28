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
        Set<ResourceKey<? extends Registry<?>>> dynamicKeys = dynamic.listRegistries()
                .collect(java.util.stream.Collectors.toSet());
        List<HolderLookup.RegistryLookup<?>> lookups = new ArrayList<>();
        dynamic.listRegistries().forEach(key -> dynamic.lookup(key).ifPresent(lookups::add));
        BuiltInRegistries.REGISTRY.stream()
                .filter(registry -> !dynamicKeys.contains(registry.key()))
                .forEach(registry -> lookups.add((HolderLookup.RegistryLookup<?>) registry));
        return HolderLookup.Provider.create(lookups.stream());
    }

    private RegistryLookupSupport() { }
}



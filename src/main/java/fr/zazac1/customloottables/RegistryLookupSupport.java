package fr.zazac1.customloottables;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Combines reloadable datapack registries with the built-in item/block/etc. registries. */
final class RegistryLookupSupport {
    static RegistryWrapper.WrapperLookup full(RegistryWrapper.WrapperLookup dynamic) {
        if (dynamic == null) return null;
        Set<RegistryKey<? extends Registry<?>>> dynamicKeys = dynamic.streamAllRegistryKeys()
                .collect(Collectors.toSet());
        Stream<RegistryWrapper.Impl<?>> dynamicWrappers = dynamicKeys.stream()
                .map(key -> get(dynamic, key));
        Stream<RegistryWrapper.Impl<?>> staticWrappers = Registries.REGISTRIES.streamEntries()
                .<RegistryWrapper.Impl<?>>map(entry -> entry.value().getReadOnlyWrapper())
                .filter(wrapper -> !dynamicKeys.contains(wrapper.getRegistryKey()));
        return RegistryWrapper.WrapperLookup.of(Stream.concat(dynamicWrappers, staticWrappers));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static RegistryWrapper.Impl<?> get(RegistryWrapper.WrapperLookup lookup,
                                               RegistryKey<? extends Registry<?>> key) {
        return lookup.getWrapperOrThrow((RegistryKey) key);
    }

    private RegistryLookupSupport() { }
}

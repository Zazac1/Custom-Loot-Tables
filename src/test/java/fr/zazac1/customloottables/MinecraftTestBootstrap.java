package fr.zazac1.customloottables;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;

import java.util.List;
import java.util.Map;

/** Initializes vanilla registries for unit tests without launching a game client. */
public final class MinecraftTestBootstrap {
    private static boolean initialized;

    public static synchronized void initialize() {
        if (initialized) return;
        if (LoadingModList.get() == null) {
            LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.ITEM.freeze();
        initialized = true;
    }

    private MinecraftTestBootstrap() { }
}

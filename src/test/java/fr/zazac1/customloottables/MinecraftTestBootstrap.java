package fr.zazac1.customloottables;

import net.minecraft.util.MinecraftVersion;
import net.minecraft.util.registry.Bootstrap;

/** Initializes the 1.16 vanilla registries for unit tests without launching Forge. */
public final class MinecraftTestBootstrap {
    private static boolean initialized;

    public static synchronized void initialize() {
        if (initialized) return;
        MinecraftVersion.tryDetectVersion();
        Bootstrap.bootStrap();
        initialized = true;
    }

    private MinecraftTestBootstrap() { }
}

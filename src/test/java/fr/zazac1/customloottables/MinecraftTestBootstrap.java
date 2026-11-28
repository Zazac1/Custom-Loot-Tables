package fr.zazac1.customloottables;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;

/** Initializes vanilla registries for unit tests without launching a game client. */
public final class MinecraftTestBootstrap {
    private static boolean initialized;

    public static synchronized void initialize() {
        if (initialized) return;
        SharedConstants.tryDetectVersion();
        try {
            var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
            bootstrapped.setAccessible(true);
            bootstrapped.setBoolean(null, true);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to prepare the vanilla test bootstrap", error);
        }
        BuiltInRegistries.bootStrap();
        BuiltInRegistries.ITEM.freeze();
        initialized = true;
    }

    private MinecraftTestBootstrap() { }
}

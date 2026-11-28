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
        Bootstrap.bootStrap();
        var itemRegistry = (net.minecraft.core.MappedRegistry<net.minecraft.world.item.Item>) BuiltInRegistries.ITEM;
        itemRegistry.bindAllTagsToEmpty();
        itemRegistry.freeze();
        initialized = true;
    }

    private MinecraftTestBootstrap() { }
}




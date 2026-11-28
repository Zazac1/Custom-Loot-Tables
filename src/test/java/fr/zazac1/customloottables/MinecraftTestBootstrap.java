package fr.zazac1.customloottables;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import sun.misc.Unsafe;

/** Initializes vanilla registries for unit tests without launching a game client. */
public final class MinecraftTestBootstrap {
    private static boolean initialized;

    public static synchronized void initialize() {
        if (initialized) return;
        installMinimalFmlLoader();
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var itemRegistry = (net.minecraft.core.MappedRegistry<net.minecraft.world.item.Item>) BuiltInRegistries.ITEM;
        itemRegistry.unfreeze(false);
        itemRegistry.bindAllTagsToEmpty();
        itemRegistry.freeze();
        initialized = true;
    }

    /** NeoForge patches SharedConstants to query FMLEnvironment in plain unit tests. */
    @SuppressWarnings("unchecked")
    private static void installMinimalFmlLoader() {
        if (FMLLoader.getCurrentOrNull() != null) return;
        try {
            Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            Unsafe unsafe = (Unsafe) unsafeField.get(null);
            FMLLoader loader = (FMLLoader) unsafe.allocateInstance(FMLLoader.class);
            Field modListField = FMLLoader.class.getDeclaredField("loadingModList");
            modListField.setAccessible(true);
            modListField.set(loader, LoadingModList.of(
                    List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
            Field currentField = FMLLoader.class.getDeclaredField("current");
            currentField.setAccessible(true);
            ((AtomicReference<FMLLoader>) currentField.get(null)).set(loader);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not initialize NeoForge's unit-test environment", error);
        }
    }

    private MinecraftTestBootstrap() { }
}



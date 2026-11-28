package fr.zazac1.customloottables;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import sun.misc.Unsafe;

/** Initializes the additional holder-component binding introduced by Minecraft 26.2. */
public final class MinecraftTestBootstrap {
    private static boolean initialized;

    public static synchronized void initialize() {
        if (initialized) return;
        installMinimalFmlLoader();
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var itemRegistry = (net.minecraft.core.MappedRegistry<net.minecraft.world.item.Item>) BuiltInRegistries.ITEM;
        itemRegistry.unfreeze(false);
        // The full game loader resolves delayed components with datapack registries. Unit tests do
        // not load a world, so bind the already-built vanilla item components directly instead.
        BuiltInRegistries.ITEM.registryKeySet().forEach(key ->
                BuiltInRegistries.ITEM.get(key).ifPresent(holder -> {
                    if (holder.areComponentsBound()) return;
                    var builder = DataComponentMap.builder()
                            .set(DataComponents.MAX_STACK_SIZE, 64)
                            .set(DataComponents.ITEM_NAME,
                                    Component.translatable(holder.value().getDescriptionId()))
                            .set(DataComponents.ITEM_MODEL, key.identifier());
                    if (isTestEnchantable(key.identifier().getPath())) {
                        builder.set(DataComponents.ENCHANTABLE, new Enchantable(10));
                        builder.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
                    }
                    holder.bindComponents(builder.build());
                }));
        itemRegistry.bindAllTagsToEmpty();
        itemRegistry.freeze();
        initialized = true;
    }

    /** NeoForge patches SharedConstants to query FMLEnvironment even in plain unit tests. */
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

    private static boolean isTestEnchantable(String id) {
        return id.endsWith("_sword") || id.endsWith("_pickaxe") || id.endsWith("_axe")
                || id.endsWith("_hoe") || id.endsWith("_shovel") || id.endsWith("_helmet")
                || id.endsWith("_chestplate") || id.endsWith("_leggings") || id.endsWith("_boots")
                || id.equals("bow") || id.equals("crossbow") || id.equals("trident")
                || id.equals("mace") || id.equals("fishing_rod") || id.equals("shears")
                || id.equals("flint_and_steel") || id.equals("elytra") || id.equals("shield");
    }

    private MinecraftTestBootstrap() { }
}



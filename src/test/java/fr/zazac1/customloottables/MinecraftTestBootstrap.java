package fr.zazac1.customloottables;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** Initializes the additional holder-component binding introduced by Minecraft 26.2. */
public final class MinecraftTestBootstrap {
    private static boolean initialized;

    public static synchronized void initialize() {
        if (initialized) return;
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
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
        var itemRegistry = (net.minecraft.core.MappedRegistry<net.minecraft.world.item.Item>) BuiltInRegistries.ITEM;
        itemRegistry.bindAllTagsToEmpty();
        itemRegistry.freeze();
        initialized = true;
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


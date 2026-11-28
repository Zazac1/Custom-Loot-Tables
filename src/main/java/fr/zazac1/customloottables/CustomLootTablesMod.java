package fr.zazac1.customloottables;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(CustomLootTablesMod.MOD_ID)
public final class CustomLootTablesMod {
    public static final String MOD_ID = "customloottables";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final net.minecraft.loot.LootFunctionType WEIGHTED_ENCHANTMENTS_FUNCTION =
            net.minecraft.util.registry.Registry.register(
                    net.minecraft.util.registry.Registry.LOOT_FUNCTION_TYPE,
                    new net.minecraft.util.ResourceLocation(MOD_ID, "weighted_enchantments"),
                    new net.minecraft.loot.LootFunctionType(new WeightedEnchantmentsLootFunction.Serializer()));
    public static final net.minecraft.loot.LootFunctionType EXPLORATION_MAP_FUNCTION =
            net.minecraft.util.registry.Registry.register(net.minecraft.util.registry.Registry.LOOT_FUNCTION_TYPE,
                    new net.minecraft.util.ResourceLocation(MOD_ID, "exploration_map"),
                    new net.minecraft.loot.LootFunctionType(new LegacyExplorationMapLootFunction.Serializer()));
    public static final net.minecraft.loot.LootConditionType PORTABLE_CONDITION =
            net.minecraft.util.registry.Registry.register(net.minecraft.util.registry.Registry.LOOT_CONDITION_TYPE,
                    new net.minecraft.util.ResourceLocation(MOD_ID, "portable_condition"),
                    new net.minecraft.loot.LootConditionType(new LegacyPortableLootCondition.Serializer()));
    public static final net.minecraft.loot.LootConditionType STRUCTURE_AREA_CONDITION =
            net.minecraft.util.registry.Registry.register(
                    net.minecraft.util.registry.Registry.LOOT_CONDITION_TYPE,
                    new net.minecraft.util.ResourceLocation(MOD_ID, "structure_area"),
                    new net.minecraft.loot.LootConditionType(new StructureAreaLootCondition.Serializer()));
    public static final net.minecraft.loot.LootConditionType BIOME_LOCATION_CONDITION =
            net.minecraft.util.registry.Registry.register(
                    net.minecraft.util.registry.Registry.LOOT_CONDITION_TYPE,
                    new net.minecraft.util.ResourceLocation(MOD_ID, "biome_location"),
                    new net.minecraft.loot.LootConditionType(new BiomeLocationLootCondition.Serializer()));

    public CustomLootTablesMod() {
        ConfigLoader.get();
        WorldLootTableAssignments.initialize();
        ServerNetworking.initialize();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> fr.zazac1.customloottables.client.ClientInit.initialize());
        LOGGER.info("[Custom Loot Tables] Initialized.");
    }
}

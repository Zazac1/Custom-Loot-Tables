package fr.zazac1.customloottables;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CustomLootTablesMod implements ModInitializer {
    public static final String MOD_ID = "customloottables";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final LootItemFunctionType<WeightedEnchantmentsLootFunction> WEIGHTED_ENCHANTMENTS_FUNCTION =
            Registry.register(BuiltInRegistries.LOOT_FUNCTION_TYPE,
                    ResourceLocation.fromNamespaceAndPath(MOD_ID, "weighted_enchantments"),
                    new LootItemFunctionType<>(WeightedEnchantmentsLootFunction.CODEC));
    public static final LootItemConditionType STRUCTURE_AREA_CONDITION =
            Registry.register(BuiltInRegistries.LOOT_CONDITION_TYPE,
                    ResourceLocation.fromNamespaceAndPath(MOD_ID, "structure_area"),
                    new LootItemConditionType(StructureAreaLootCondition.CODEC));
    public static final LootItemConditionType BIOME_LOCATION_CONDITION =
            Registry.register(BuiltInRegistries.LOOT_CONDITION_TYPE,
                    ResourceLocation.fromNamespaceAndPath(MOD_ID, "biome_location"),
                    new LootItemConditionType(BiomeLocationLootCondition.CODEC));

    @Override
    public void onInitialize() {
        ConfigLoader.get();
        WorldLootTableAssignments.initialize();
        LootTableInjector.initialize();
        ServerNetworking.initialize();
        LOGGER.info("[Custom Loot Tables] Initialized.");
    }
}




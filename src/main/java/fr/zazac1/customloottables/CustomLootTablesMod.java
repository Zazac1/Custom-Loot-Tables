package fr.zazac1.customloottables;

import net.fabricmc.api.ModInitializer;
import net.minecraft.loot.condition.LootConditionType;
import net.minecraft.loot.function.LootFunctionType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CustomLootTablesMod implements ModInitializer {
    public static final String MOD_ID = "customloottables";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final LootFunctionType<WeightedEnchantmentsLootFunction> WEIGHTED_ENCHANTMENTS_FUNCTION =
            Registry.register(Registries.LOOT_FUNCTION_TYPE,
                    Identifier.of(MOD_ID, "weighted_enchantments"),
                    new LootFunctionType<>(WeightedEnchantmentsLootFunction.CODEC));
    public static final LootConditionType STRUCTURE_AREA_CONDITION =
            Registry.register(Registries.LOOT_CONDITION_TYPE,
                    Identifier.of(MOD_ID, "structure_area"),
                    new LootConditionType(StructureAreaLootCondition.CODEC));
    public static final LootConditionType BIOME_LOCATION_CONDITION =
            Registry.register(Registries.LOOT_CONDITION_TYPE,
                    Identifier.of(MOD_ID, "biome_location"),
                    new LootConditionType(BiomeLocationLootCondition.CODEC));

    @Override
    public void onInitialize() {
        ConfigLoader.get();
        WorldLootTableAssignments.initialize();
        LootTableInjector.initialize();
        ServerNetworking.initialize();
        LOGGER.info("[Custom Loot Tables] Initialized.");
    }
}

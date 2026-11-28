package fr.zazac1.customloottables;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(CustomLootTablesMod.MOD_ID)
public final class CustomLootTablesMod {
    public static final String MOD_ID = "customloottables";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final DeferredRegister<LootItemFunctionType> LOOT_FUNCTION_TYPES =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, MOD_ID);
    private static final DeferredRegister<LootItemConditionType> LOOT_CONDITION_TYPES =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, MOD_ID);
    public static final RegistryObject<LootItemFunctionType> WEIGHTED_ENCHANTMENTS_FUNCTION =
            LOOT_FUNCTION_TYPES.register("weighted_enchantments",
                    () -> new LootItemFunctionType(new WeightedEnchantmentsLootFunction.JsonSerializer()));
    public static final RegistryObject<LootItemConditionType> STRUCTURE_AREA_CONDITION =
            LOOT_CONDITION_TYPES.register("structure_area",
                    () -> new LootItemConditionType(new StructureAreaLootCondition.JsonSerializer()));
    public static final RegistryObject<LootItemConditionType> BIOME_LOCATION_CONDITION =
            LOOT_CONDITION_TYPES.register("biome_location",
                    () -> new LootItemConditionType(new BiomeLocationLootCondition.JsonSerializer()));

    public CustomLootTablesMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        LOOT_FUNCTION_TYPES.register(modBus);
        LOOT_CONDITION_TYPES.register(modBus);
        ConfigLoader.get();
        WorldLootTableAssignments.initialize();
        LootTableInjector.initialize();
        ServerNetworking.initialize();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> fr.zazac1.customloottables.client.ClientInit.initialize());
        LOGGER.info("[Custom Loot Tables] Initialized.");
    }
}

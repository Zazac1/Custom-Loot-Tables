package fr.zazac1.customloottables;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(CustomLootTablesMod.MOD_ID)
public final class CustomLootTablesMod {
    public static final String MOD_ID = "customloottables";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final DeferredRegister<LootItemFunctionType<?>> LOOT_FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, MOD_ID);
    private static final DeferredRegister<LootItemConditionType> LOOT_CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, MOD_ID);

    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<WeightedEnchantmentsLootFunction>> WEIGHTED_ENCHANTMENTS_FUNCTION;
    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> STRUCTURE_AREA_CONDITION;
    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> BIOME_LOCATION_CONDITION;

    static {
        WEIGHTED_ENCHANTMENTS_FUNCTION = LOOT_FUNCTIONS.register("weighted_enchantments", () -> new LootItemFunctionType<>(WeightedEnchantmentsLootFunction.CODEC));
        STRUCTURE_AREA_CONDITION = LOOT_CONDITIONS.register("structure_area", () -> new LootItemConditionType(StructureAreaLootCondition.CODEC));
        BIOME_LOCATION_CONDITION = LOOT_CONDITIONS.register("biome_location", () -> new LootItemConditionType(BiomeLocationLootCondition.CODEC));
    }

    public CustomLootTablesMod(IEventBus modBus, ModContainer container) {
        LOOT_FUNCTIONS.register(modBus);
        LOOT_CONDITIONS.register(modBus);
        ConfigLoader.get();
        WorldLootTableAssignments.initialize();
        LootTableInjector.initialize();
        ServerNetworking.initialize(modBus);
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            fr.zazac1.customloottables.client.ClientInit.initialize(modBus, container);
        }
        LOGGER.info("[Custom Loot Tables] NeoForge 1.21.11 initialized.");
    }
}

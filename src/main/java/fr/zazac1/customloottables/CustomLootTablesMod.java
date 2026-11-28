package fr.zazac1.customloottables;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(CustomLootTablesMod.MOD_ID)
public final class CustomLootTablesMod {
    public static final String MOD_ID = "customloottables";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final DeferredRegister<MapCodec<? extends LootItemFunction>> LOOT_FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, MOD_ID);
    private static final DeferredRegister<MapCodec<? extends LootItemCondition>> LOOT_CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, MOD_ID);

    static {
        LOOT_FUNCTIONS.register("weighted_enchantments", () -> WeightedEnchantmentsLootFunction.CODEC);
        LOOT_CONDITIONS.register("structure_area", () -> StructureAreaLootCondition.CODEC);
        LOOT_CONDITIONS.register("biome_location", () -> BiomeLocationLootCondition.CODEC);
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
        LOGGER.info("[Custom Loot Tables] NeoForge 26.1.2 initialized.");
    }
}


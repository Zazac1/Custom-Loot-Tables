package fr.zazac1.customloottables;

import com.google.gson.*;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.*;
import net.minecraft.util.*;
import net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

final class LegacyPortablePredicateTest {
    @BeforeAll static void bootstrap() { MinecraftTestBootstrap.initialize(); }
    private static JsonObject json(String text) { return new JsonParser().parse(text).getAsJsonObject(); }
    @Test void customStackNbtIsMaterializedBeforeConfiguredFunctions() throws Exception {
        LootEntryDefinition entry = new LootEntryDefinition(); entry.item_id = "minecraft:diamond_sword";
        entry.stack_data = "{id:\"minecraft:diamond_sword\",Count:1b,tag:{Damage:7,CustomLootTest:{marker:9}}}";
        entry.min_count = entry.max_count = 2;
        JsonObject materialized = LootTableInjector.materializeEntryJson(entry);
        JsonArray functions = materialized.getAsJsonArray("functions");
        assertEquals("minecraft:set_nbt", functions.get(0).getAsJsonObject().get("function").getAsString());
        net.minecraft.nbt.CompoundNBT tag = net.minecraft.nbt.JsonToNBT.parseTag(functions.get(0).getAsJsonObject().get("tag").getAsString());
        assertEquals(7, tag.getInt("Damage"));
        assertEquals(9, tag.getCompound("CustomLootTest").getInt("marker"));
        assertEquals("minecraft:set_count", functions.get(1).getAsJsonObject().get("function").getAsString());
        assertEquals(2, functions.get(1).getAsJsonObject().get("count").getAsInt());
    }
    @Test void itemSelectorsRespectEveryMemberAndRejectUnrelatedItems() {
        JsonObject predicate = json("{\"items\":[\"minecraft:apple\",\"minecraft:diamond_sword\"]}");
        assertTrue(LegacyPortableLootCondition.itemMatches(new ItemStack(Items.DIAMOND_SWORD), predicate));
        assertFalse(LegacyPortableLootCondition.itemMatches(new ItemStack(Items.DIRT), predicate));
        assertTrue(predicate.has("items"), "Matching must not modify the editor's model");
    }
    @Test void componentEnchantmentPredicatesActuallyCheckTheRequiredLevel() {
        JsonObject predicate = json("{\"predicates\":{\"minecraft:enchantments\":[{\"enchantments\":\"minecraft:sharpness\",\"levels\":{\"min\":3}}]}}");
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        assertFalse(LegacyPortableLootCondition.itemMatches(sword, predicate));
        sword.enchant(Enchantments.SHARPNESS, 2);
        assertFalse(LegacyPortableLootCondition.itemMatches(sword, predicate));
        sword.enchant(Enchantments.SHARPNESS, 3);
        assertTrue(LegacyPortableLootCondition.itemMatches(sword, predicate));
    }
    @Test void unknownTagsNeverBorrowVanillaTagSemantics() {
        ResourceLocation plains = new ResourceLocation("minecraft:plains");
        assertFalse(BiomeLocationLootCondition.matches("#example:is_overworld", plains, Biome.Category.PLAINS, new ResourceLocation("minecraft:overworld")));
        assertTrue(BiomeLocationLootCondition.matches("#minecraft:is_overworld", plains, Biome.Category.PLAINS, new ResourceLocation("minecraft:the_nether")), "Biome membership is independent of the dimension holding that biome");
        assertEquals("example:villages", StructureAreaLootCondition.normalizedStructureId("#example:villages"));
    }
    @Test void biomeAndStructureSelectorListsRoundTripWithoutTruncation() {
        JsonObject source = json("{\"biomes\":[\"minecraft:desert\",\"minecraft:plains\"]}");
        BiomeLocationLootCondition.Serializer serializer = new BiomeLocationLootCondition.Serializer();
        JsonObject output = new JsonObject(); serializer.serialize(output, serializer.deserialize(source, null), null);
        assertEquals(source, output);
        source = json("{\"structures\":[\"minecraft:monument\",\"minecraft:village_plains\"]}");
        StructureAreaLootCondition.Serializer structure = new StructureAreaLootCondition.Serializer();
        output = new JsonObject(); structure.serialize(output, structure.deserialize(source, null), null);
        assertEquals(source, output);
    }
    @Test void nativeDamageFlagsAndNamespacedMapDecorationsArePreserved() {
        assertTrue(LegacyPortableLootCondition.damageTag(DamageSource.LAVA, "minecraft:is_fire"));
        assertFalse(LegacyPortableLootCondition.damageTag(DamageSource.DROWN, "minecraft:is_fire"));
        assertTrue(LegacyPortableLootCondition.damageTag(DamageSource.LIGHTNING_BOLT, "minecraft:is_lightning"));
        assertEquals(net.minecraft.world.storage.MapDecoration.Type.RED_X, LegacyExplorationMapLootFunction.decoration("minecraft:red_x"));
        assertThrows(JsonSyntaxException.class, () -> LegacyExplorationMapLootFunction.decoration("example:monument"));
    }
    @Test void modernNumericProvidersAreAdaptedWithoutChangingTheirValue() {
        JsonObject json = json("{\"rolls\":{\"type\":\"minecraft:constant\",\"value\":5},\"count\":{\"type\":\"minecraft:uniform\",\"min\":2,\"max\":4}}");
        LegacyPortableLootCondition.adapt(json);
        assertEquals(5, json.get("rolls").getAsInt());
        assertEquals(json("{\"min\":2,\"max\":4}"), json.get("count"));
    }
}

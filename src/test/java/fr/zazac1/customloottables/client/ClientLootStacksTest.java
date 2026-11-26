package fr.zazac1.customloottables.client;

import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ClientLootStacksTest {
    @BeforeAll
    static void initializeMinecraftRegistries() {
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
    }

    @Test
    void paletteLabelUsesRegistryIdForNormalItemsAndSourceReferenceForCustomRecipes() {
        ClientLootStacks.PaletteItem normal = new ClientLootStacks.PaletteItem(
                "minecraft:acacia_boat", "Acacia Boat", "", "", "", null);
        ClientLootStacks.PaletteItem custom = new ClientLootStacks.PaletteItem(
                "minecraft:diamond_axe", "Diamond Axe", "{}", "Mending Axe",
                "customrecipe:custom_item/mending_axe", null);

        assertEquals("minecraft:acacia_boat", normal.paletteLabel());
        assertEquals("customrecipe:custom_item/mending_axe", custom.paletteLabel());
    }

    @Test
    void emptyPaletteChoiceCreatesARealWeightedEmptyEntry() {
        ClientLootStacks.PaletteItem empty = new ClientLootStacks.PaletteItem(
                "minecraft:empty", "Empty entry", "", "", "", null, "empty");
        fr.zazac1.customloottables.LootEntryDefinition entry =
                new fr.zazac1.customloottables.LootEntryDefinition();

        empty.copyTo(entry);

        assertTrue(empty.isEmptyEntry());
        assertEquals("empty", entry.entry_type);
        assertEquals(0, entry.min_count);
        assertEquals(0, entry.max_count);
        assertTrue(entry.raw_json.contains("minecraft:empty"));
    }

    @Test
    void enchantabilityWarningUsesTheItemStackCapabilityInsteadOfAnyCatalogueMatch() {
        assertTrue(EnchantmentEditorScreen.isNormallyEnchantable(new ItemStack(Items.DIAMOND_SWORD)));
        assertTrue(!EnchantmentEditorScreen.isNormallyEnchantable(new ItemStack(Items.APPLE)));
        assertTrue(!EnchantmentEditorScreen.isNormallyEnchantable(ItemStack.EMPTY));
    }

    @Test
    void offlineVanillaCompatibilityUsesRealSupportedItemTags() {
        ItemStack hoe = new ItemStack(Items.DIAMOND_HOE);
        ItemStack leggings = new ItemStack(Items.DIAMOND_LEGGINGS);

        assertTrue(EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "efficiency"), hoe));
        assertTrue(EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "fortune"), hoe));
        assertTrue(!EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "aqua_affinity"), hoe));
        assertTrue(!EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "blast_protection"), hoe));
        assertTrue(!EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "riptide"), hoe));
        assertTrue(EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "protection"), leggings));
        assertTrue(EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "unbreaking"), leggings));
        assertTrue(EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "mending"), leggings));
        assertTrue(EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "swift_sneak"), leggings));
        assertTrue(!EnchantmentEditorScreen.vanillaSupportsTarget(
                Identifier.of("minecraft", "efficiency"), leggings));
    }

    @Test
    void repeatedPaletteSearchesReuseOnePrebuiltItemCatalogue() {
        var first = ClientLootStacks.palette("diamond_sword");
        var second = ClientLootStacks.palette("Diamond Sword");

        assertTrue(first.stream().anyMatch(item -> "minecraft:diamond_sword".equals(item.itemId())));
        assertTrue(second.stream().anyMatch(item -> "minecraft:diamond_sword".equals(item.itemId())));
    }
}

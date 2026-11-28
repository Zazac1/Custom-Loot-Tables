package fr.zazac1.customloottables.client;

import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ClientLootStacksTest {
    @Test
    void paletteLabelUsesRegistryIdOrCustomRecipeReference() {
        ClientLootStacks.PaletteItem vanilla = new ClientLootStacks.PaletteItem(
                "minecraft:acacia_boat", "Acacia Boat", "", "", "", ItemStack.EMPTY);
        ClientLootStacks.PaletteItem customRecipe = new ClientLootStacks.PaletteItem(
                "minecraft:diamond_axe", "Mending Axe", "{\"id\":\"minecraft:diamond_axe\"}",
                "Mending Axe", "customrecipe:custom_item/mending_axe", ItemStack.EMPTY);

        assertEquals("minecraft:acacia_boat", vanilla.paletteLabel());
        assertEquals("customrecipe:custom_item/mending_axe", customRecipe.paletteLabel());
    }
}



package fr.zazac1.customloottables.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ClientLootTablePreviewLoaderTest {
    @Test
    void convertsModDataPackPathsToLootTableIdentifiers() {
        assertEquals("betterenchanting:enchantment_ingredient",
                ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                        "data/betterenchanting/loot_table/enchantment_ingredient.json").orElseThrow());
        assertEquals("minecraft:gameplay/piglin_bartering",
                ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                        "data\\minecraft\\loot_table\\gameplay\\piglin_bartering.json").orElseThrow());
    }

    @Test
    void ignoresNonLootTableResourcesAndInvalidIdentifiers() {
        assertTrue(ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                "data/betterenchanting/tags/item/ingredient.json").isEmpty());
        assertTrue(ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                "assets/betterenchanting/loot_table/essence.json").isEmpty());
        assertTrue(ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                "data/Bad Namespace/loot_table/essence.json").isEmpty());
    }
}







package fr.zazac1.customloottables.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ClientLootTablePreviewLoaderTest {
    @org.junit.jupiter.api.io.TempDir java.nio.file.Path temporary;

    @Test
    void discoversExplodedModTablesNestedSourcesAndItemTagsBeforeJoiningAWorld() throws Exception {
        java.nio.file.Path data = temporary.resolve("data/clt_directory/loot_tables");
        java.nio.file.Files.createDirectories(data);
        java.nio.file.Files.writeString(data.resolve("source.json"),
                "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond\"}]}]}");
        java.nio.file.Files.writeString(data.resolve("parent.json"),
                "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:loot_table\",\"name\":\"clt_directory:source\"}]}]}");
        java.nio.file.Path tag = temporary.resolve("data/clt_directory/tags/items/gems.json");
        java.nio.file.Files.createDirectories(tag.getParent());
        java.nio.file.Files.writeString(tag, "{\"values\":[\"minecraft:diamond\"]}");
        java.nio.file.Files.writeString(data.resolve("tagged.json"),
                "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:tag\",\"name\":\"clt_directory:gems\",\"expand\":true}]}]}");
        // Index the complete origin after all fixtures have been written.

        index(temporary);
        assertTrue(ClientLootTablePreviewLoader.discoverLootTableIds().contains("clt_directory:parent"));
        assertTrue(ClientLootTablePreviewLoader.load("clt_directory:parent").entries().stream()
                .anyMatch(entry -> "minecraft:diamond".equals(entry.itemId())));
        assertTrue(ClientLootTablePreviewLoader.load("clt_directory:tagged").entries().stream()
                .anyMatch(entry -> "minecraft:diamond".equals(entry.itemId())));
    }

    @Test
    void discoversAndReadsPackagedModDataWithoutMinecraftResourceReload() throws Exception {
        java.nio.file.Path archive = temporary.resolve("mod.jar");
        try (java.util.jar.JarOutputStream jar = new java.util.jar.JarOutputStream(java.nio.file.Files.newOutputStream(archive))) {
            jar.putNextEntry(new java.util.jar.JarEntry("data/clt_archive/loot_tables/gem.json"));
            jar.write("{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:emerald\"}]}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            jar.closeEntry();
        }
        index(archive);
        assertTrue(ClientLootTablePreviewLoader.discoverLootTableIds().contains("clt_archive:gem"));
        assertTrue(ClientLootTablePreviewLoader.load("clt_archive:gem").entries().stream()
                .anyMatch(entry -> "minecraft:emerald".equals(entry.itemId())));
    }

    private static void index(java.nio.file.Path path) throws Exception {
        java.lang.reflect.Method method = ClientLootTablePreviewLoader.class.getDeclaredMethod("indexOrigin", java.nio.file.Path.class);
        method.setAccessible(true); method.invoke(null, path);
    }

    @Test
    void convertsModDataPackPathsToLootTableIdentifiers() {
        assertEquals("betterenchanting:enchantment_ingredient",
                ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                        "data/betterenchanting/loot_tables/enchantment_ingredient.json").orElseThrow());
        assertEquals("minecraft:gameplay/piglin_bartering",
                ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                        "data\\minecraft\\loot_tables\\gameplay\\piglin_bartering.json").orElseThrow());
    }

    @Test
    void ignoresNonLootTableResourcesAndInvalidIdentifiers() {
        assertTrue(ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                "data/betterenchanting/tags/items/ingredient.json").isEmpty());
        assertTrue(ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                "assets/betterenchanting/loot_tables/essence.json").isEmpty());
        assertTrue(ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                "data/Bad Namespace/loot_tables/essence.json").isEmpty());
    }
}







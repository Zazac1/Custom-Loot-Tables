package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ClientLootTablePreviewLoaderTest {
    @org.junit.jupiter.api.io.TempDir java.nio.file.Path temporary;

    @Test
    void discoversExplodedModTablesNestedSourcesAndItemTagsBeforeJoiningAWorld() throws Exception {
        java.nio.file.Path data = temporary.resolve("data/clt_directory/loot_tables");
        java.nio.file.Files.createDirectories(data);
        fr.zazac1.customloottables.Java8.writeString(data.resolve("source.json"),
                "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond\"}]}]}");
        fr.zazac1.customloottables.Java8.writeString(data.resolve("parent.json"),
                "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:loot_table\",\"name\":\"clt_directory:source\"}]}]}");
        java.nio.file.Path tag = temporary.resolve("data/clt_directory/tags/items/gems.json");
        java.nio.file.Files.createDirectories(tag.getParent());
        fr.zazac1.customloottables.Java8.writeString(tag, "{\"values\":[\"minecraft:diamond\"]}");
        index(temporary);
        assertTrue(ClientLootTablePreviewLoader.discoverLootTableIds().contains("clt_directory:parent"));
        assertTrue(ClientLootTablePreviewLoader.discoverTagIds("tags/items").contains("clt_directory:gems"));
        assertTrue(ClientLootTablePreviewLoader.load("clt_directory:parent").entries().stream()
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
                        "data/betterenchanting/loot_tables/enchantment_ingredient.json").orElseThrow(IllegalStateException::new));
        assertEquals("minecraft:gameplay/piglin_bartering",
                ClientLootTablePreviewLoader.lootTableIdFromResourcePath(
                        "data\\minecraft\\loot_tables\\gameplay\\piglin_bartering.json").orElseThrow(IllegalStateException::new));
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

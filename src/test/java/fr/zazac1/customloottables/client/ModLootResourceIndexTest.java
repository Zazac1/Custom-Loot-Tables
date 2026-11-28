package fr.zazac1.customloottables.client;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

final class ModLootResourceIndexTest {
    private static final String FOLDER = "loot_tables";
    private static final String TAG_FOLDER = "tags/items";
    @TempDir Path temporary;
    private final ModLootResourceIndex index = new ModLootResourceIndex(FOLDER);
    private static String table(String id) { return "data/discovery/" + FOLDER + "/" + id + ".json"; }
    private static byte[] archive(Map<String, String> resources) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (var entry : resources.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8)); zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
    @Test void discoversArbitraryTablesAndTagsInExplodedDevelopmentRoots() throws Exception {
        Path table = temporary.resolve(table("custom/deep_chest")); Files.createDirectories(table.getParent());
        Files.writeString(table, "{\"marker\":\"development\"}");
        Path tag = temporary.resolve("data/discovery/" + TAG_FOLDER + "/gems.json"); Files.createDirectories(tag.getParent());
        Files.writeString(tag, "{\"values\":[\"minecraft:diamond\"]}");
        index.indexOrigin(temporary);
        assertEquals(List.of("discovery:custom/deep_chest"), index.lootTableIds());
        assertTrue(index.read("discovery", TAG_FOLDER + "/gems.json").orElseThrow().contains("diamond"));
        assertTrue(index.read("discovery", FOLDER + "/custom/deep_chest.json").orElseThrow().contains("development"));
    }
    @Test void discoversPackagedTablesAndReadsThemAfterTheArchiveIsClosed() throws Exception {
        Path jar = temporary.resolve("mod.JAR");
        Files.write(jar, archive(Map.of(table("a"), "{\"marker\":1}", table("nested/b"), "{\"marker\":2}",
                "assets/discovery/" + FOLDER + "/fake.json", "{}")));
        index.indexOrigin(jar);
        assertEquals(List.of("discovery:a", "discovery:nested/b"), index.lootTableIds());
        Files.delete(jar); // The index owns the selected JSON, not an open handle to the archive.
        assertEquals("{\"marker\":2}", index.read("discovery", FOLDER + "/nested/b.json").orElseThrow());
    }
    @Test void supportsNestedJarsAndVirtualRootsWithoutConvertingThemToFiles() throws Exception {
        Path outer = temporary.resolve("outer.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(outer))) {
            zip.putNextEntry(new ZipEntry("META-INF/jarjar/nested.jar")); zip.write(archive(Map.of(table("nested"), "{}"))); zip.closeEntry();
            zip.putNextEntry(new ZipEntry(table("virtual"))); zip.write("{}".getBytes(StandardCharsets.UTF_8)); zip.closeEntry();
        }
        try (FileSystem zip = FileSystems.newFileSystem(outer)) {
            index.indexOrigin(zip.getPath("/META-INF/jarjar/nested.jar"));
            index.indexOrigin(zip.getPath("/"));
            assertEquals(List.of("discovery:nested", "discovery:virtual"), index.lootTableIds());
        }
        assertTrue(index.read("discovery", FOLDER + "/nested.json").isPresent());
        assertEquals("{}", index.read("discovery", FOLDER + "/virtual.json").orElseThrow());
    }
    @Test void invalidOriginsCanBeRepairedAndRetriedWithoutLosingPublishedResources() throws Exception {
        Path jar = temporary.resolve("mod.jar"); Files.writeString(jar, "invalid archive");
        assertThrows(IOException.class, () -> index.indexOrigin(jar));
        assertTrue(index.lootTableIds().isEmpty());
        Files.write(jar, archive(Map.of(table("repaired"), "{}"))); index.indexOrigin(jar);
        index.indexOrigin(jar);
        assertEquals(List.of("discovery:repaired"), index.lootTableIds());
    }
    @Test void normalizesSeparatorsAndRejectsUnrelatedOrInvalidPaths() {
        assertEquals(Optional.of("discovery:deep/table"), index.lootTableId(table("deep/table").replace('/', '\\')));
        assertTrue(index.lootTableId("data/Bad Namespace/" + FOLDER + "/fake.json").isEmpty());
        assertTrue(index.lootTableId("data/discovery/" + FOLDER + "/.json").isEmpty());
        assertTrue(index.lootTableId("data/discovery/tags/item/a.json").isEmpty());
        assertTrue(index.lootTableId("data/discovery/" + (FOLDER.equals("loot_table") ? "loot_tables" : "loot_table") + "/a.json").isEmpty());
        assertTrue(index.lootTableId(null).isEmpty());
    }
    @Test void laterModOriginsOverrideResourcesWithoutDuplicatingIdentifiers() throws Exception {
        Path first = temporary.resolve("first.jar"), second = temporary.resolve("second.jar");
        Files.write(first, archive(Map.of(table("shared"), "first")));
        Files.write(second, archive(Map.of(table("shared"), "second")));
        index.indexOrigin(first); index.indexOrigin(second);
        assertEquals(List.of("discovery:shared"), index.lootTableIds());
        assertEquals("second", index.read("discovery", FOLDER + "/shared.json").orElseThrow());
    }
}

package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewParser;
import net.minecraftforge.fml.ModList;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraft.resources.IResource;
import fr.zazac1.customloottables.client.compat.LegacyResources;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.jar.JarFile;

/** Same title-screen resource fallback used by Custom Recipe's vanilla browser. */
final class ClientLootTablePreviewLoader {
    private static final Map<String, Optional<String>> RESOURCE_CACHE = new HashMap<>();
    private static final Set<Path> MOD_ARCHIVES = new HashSet<>();
    private static boolean archivesCollected;

    static LootTablePreview load(String id) {
        return LootTablePreviewParser.parse(id, resourceReader());
    }

    static LootTablePreview loadForSimulation(String id) {
        return LootTablePreviewParser.parseForSimulation(id, resourceReader());
    }

    private static LootTablePreviewParser.ResourceReader resourceReader() {
        return new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String tableId) { return read(tableId, "loot_tables"); }
            @Override public Optional<String> itemTag(String tagId) { return read(tagId, "tags/items"); }
        };
    }

    private static Optional<String> read(String id, String folder) {
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (parsed == null) return Optional.empty();
        String resourcePath = folder + "/" + parsed.getPath() + ".json";
        String cacheKey = parsed.getNamespace() + ":" + resourcePath;
        return RESOURCE_CACHE.computeIfAbsent(cacheKey, ignored -> readUncached(parsed.getNamespace(), resourcePath));
    }

    private static Optional<String> readUncached(String namespace, String resourcePath) {
        Minecraft client = Minecraft.getInstance();
        ResourceLocation resourceId = new ResourceLocation(namespace, resourcePath);
        try {
            IResource resource = LegacyResources.getResource(client.getResourceManager(), resourceId).orElse(null);
            if (resource != null) try (var input = resource.getInputStream()) {
                return Optional.of(new String(fr.zazac1.customloottables.Java8.readAllBytes(input), StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {}

        String jarPath = "data/" + namespace + "/" + resourcePath;
        try (JarFile jar = minecraftJar(client)) {
            Optional<String> found = readJar(jar, jarPath);
            if (found.isPresent()) return found;
        } catch (Exception ignored) {}

        collectModArchives();
        for (Path archive : MOD_ARCHIVES) try (JarFile jar = new JarFile(archive.toFile())) {
            Optional<String> found = readJar(jar, jarPath);
            if (found.isPresent()) return found;
        } catch (Exception ignored) {}
        return Optional.empty();
    }

    private static Optional<String> readJar(JarFile jar, String path) throws Exception {
        if (jar == null) return Optional.empty();
        var entry = jar.getJarEntry(path);
        if (entry == null) return Optional.empty();
        try (var input = jar.getInputStream(entry)) {
            return Optional.of(new String(fr.zazac1.customloottables.Java8.readAllBytes(input), StandardCharsets.UTF_8));
        }
    }

    private static JarFile minecraftJar(Minecraft client) throws Exception {
        var source = client.getClass().getProtectionDomain().getCodeSource();
        if (source == null) return null;
        Path path = java.nio.file.Paths.get(source.getLocation().toURI());
        return Files.isRegularFile(path) ? new JarFile(path.toFile()) : null;
    }

    private static void collectModArchives() {
        if (archivesCollected) return;
        archivesCollected = true;
        for (var modFile : ModList.get().getModFiles()) {
            try {
                Path normalized = modFile.getFile().getFilePath().toAbsolutePath().normalize();
                if (Files.isRegularFile(normalized) && normalized.getFileName().toString().endsWith(".jar")) {
                    MOD_ARCHIVES.add(normalized);
                }
            } catch (RuntimeException ignored) {
                // A synthetic development mod may not be backed by one archive.
            }
        }
    }

    private ClientLootTablePreviewLoader() {}
}

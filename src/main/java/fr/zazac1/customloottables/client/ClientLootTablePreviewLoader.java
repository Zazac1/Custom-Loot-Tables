package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarFile;

/** Same title-screen resource fallback used by Custom Recipe's vanilla browser. */
final class ClientLootTablePreviewLoader {
    private static final Map<String, Optional<String>> RESOURCE_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> DISCOVERED_LOOT_TABLE_IDS = ConcurrentHashMap.newKeySet();
    private static final Set<Path> INDEXED_ORIGINS = ConcurrentHashMap.newKeySet();
    private static final Map<String, Path> ARCHIVE_RESOURCES = new ConcurrentHashMap<>();
    private static final Map<String, Path> DIRECTORY_RESOURCES = new ConcurrentHashMap<>();
    private static volatile boolean resourcesCollected;

    static LootTablePreview load(String id) {
        return LootTablePreviewParser.parse(id, resourceReader());
    }

    static LootTablePreview loadForSimulation(String id) {
        return LootTablePreviewParser.parseForSimulation(id, resourceReader());
    }

    /**
     * Discovers mod-provided data-pack loot tables without waiting for a world reload.
     * Minecraft's dynamic loot-table registry does not exist on the title screen, but
     * Fabric already knows every loaded mod origin at that point.
     */
    static List<String> discoverLootTableIds() {
        collectModResources();
        return DISCOVERED_LOOT_TABLE_IDS.stream().sorted().toList();
    }

    private static void indexOrigin(Path origin) {
        if (!INDEXED_ORIGINS.add(origin)) return;
        if (Files.isDirectory(origin)) {
            Path data = origin.resolve("data");
            if (!Files.isDirectory(data)) return;
            try (var files = Files.walk(data)) {
                files.filter(Files::isRegularFile)
                        .forEach(file -> indexResource(origin.relativize(file).toString(), file, null));
            } catch (Exception ignored) {}
            return;
        }
        if (!Files.isRegularFile(origin) || !origin.getFileName().toString().endsWith(".jar")) return;
        try (JarFile jar = new JarFile(origin.toFile())) {
            jar.stream().filter(entry -> !entry.isDirectory())
                    .map(java.util.jar.JarEntry::getName)
                    .forEach(path -> indexResource(path, null, origin));
        } catch (Exception ignored) {}
    }

    private static void indexResource(String path, Path file, Path archive) {
        if (path == null) return;
        String normalized = path.replace('\\', '/');
        if (!isPreviewResource(normalized)) return;
        if (file != null) DIRECTORY_RESOURCES.put(normalized, file);
        if (archive != null) ARCHIVE_RESOURCES.put(normalized, archive);
        lootTableIdFromResourcePath(normalized).ifPresent(DISCOVERED_LOOT_TABLE_IDS::add);
    }

    private static boolean isPreviewResource(String path) {
        return path.startsWith("data/") && path.endsWith(".json")
                && (path.contains("/loot_table/") || path.contains("/tags/item/"));
    }

    static Optional<String> lootTableIdFromResourcePath(String path) {
        if (path == null) return Optional.empty();
        String normalized = path.replace('\\', '/');
        String[] parts = normalized.split("/");
        if (parts.length < 4 || !"data".equals(parts[0]) || !"loot_table".equals(parts[2])
                || !normalized.endsWith(".json")) return Optional.empty();
        String namespace = parts[1];
        int prefixLength = "data/".length() + namespace.length() + "/loot_table/".length();
        String tablePath = normalized.substring(prefixLength, normalized.length() - ".json".length());
        ResourceLocation id = ResourceLocation.tryParse(namespace + ":" + tablePath);
        return id == null ? Optional.empty() : Optional.of(id.toString());
    }

    private static LootTablePreviewParser.ResourceReader resourceReader() {
        return new LootTablePreviewParser.ResourceReader() {
            @Override public Optional<String> lootTable(String tableId) { return read(tableId, "loot_table"); }
            @Override public Optional<String> itemTag(String tagId) { return read(tagId, "tags/item"); }
            @Override public List<String> enchantmentOptions(String selector, String itemId,
                                                              boolean onlyCompatible) {
                return EnchantmentEditorScreen.lootFunctionEnchantments(selector, itemId, onlyCompatible);
            }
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
        Minecraft minecraft = Minecraft.getInstance();
        ResourceLocation resourceId = ResourceLocation.fromNamespaceAndPath(namespace, resourcePath);
        try {
            Resource resource = minecraft.getResourceManager().getResource(resourceId).orElse(null);
            if (resource != null) try (var input = resource.open()) {
                return Optional.of(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {}

        String jarPath = "data/" + namespace + "/" + resourcePath;
        collectModResources();
        Path file = DIRECTORY_RESOURCES.get(jarPath);
        if (file != null) try {
            return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
        } catch (Exception ignored) {}

        Path archive = ARCHIVE_RESOURCES.get(jarPath);
        if (archive != null) try (JarFile jar = new JarFile(archive.toFile())) {
            Optional<String> found = readJar(jar, jarPath);
            if (found.isPresent()) return found;
        } catch (Exception ignored) {}

        if ("minecraft".equals(namespace)) try (JarFile jar = minecraftJar(minecraft)) {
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
            return Optional.of(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static JarFile minecraftJar(Minecraft minecraft) throws Exception {
        var source = minecraft.getClass().getProtectionDomain().getCodeSource();
        if (source == null) return null;
        Path path = Path.of(source.getLocation().toURI());
        return Files.isRegularFile(path) ? new JarFile(path.toFile()) : null;
    }

    private static void collectModResources() {
        if (resourcesCollected) return;
        synchronized (ClientLootTablePreviewLoader.class) {
            if (resourcesCollected) return;
            for (var mod : FabricLoader.getInstance().getAllMods()) {
                List<Path> paths;
                try { paths = mod.getOrigin().getPaths(); }
                catch (RuntimeException ignored) { continue; }
                for (Path path : paths) {
                    indexOrigin(path.toAbsolutePath().normalize());
                }
            }
            resourcesCollected = true;
        }
    }

    private ClientLootTablePreviewLoader() {}
}




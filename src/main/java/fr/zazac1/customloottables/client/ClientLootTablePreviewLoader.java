package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewParser;
import net.neoforged.fml.ModList;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;
import fr.zazac1.customloottables.CustomLootTablesMod;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.jar.JarFile;

/** Same title-screen resource fallback used by Custom Recipe's vanilla browser. */
final class ClientLootTablePreviewLoader {
    private static final Map<String, Optional<String>> RESOURCE_CACHE = new ConcurrentHashMap<>();
    private static final ModLootResourceIndex MOD_RESOURCES = new ModLootResourceIndex("loot_table");
    private static volatile boolean resourcesCollected;

    static LootTablePreview load(String id) {
        return LootTablePreviewParser.parse(id, resourceReader());
    }

    static LootTablePreview loadForSimulation(String id) {
        return LootTablePreviewParser.parseForSimulation(id, resourceReader());
    }

    static Optional<String> lootTableIdFromResourcePath(String path) { return MOD_RESOURCES.lootTableId(path); }

    static List<String> discoverLootTableIds() {
        collectModResources(true);
        return MOD_RESOURCES.lootTableIds();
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
        collectModResources();
        String cacheKey = parsed.getNamespace() + ":" + resourcePath;
        return RESOURCE_CACHE.computeIfAbsent(cacheKey, ignored -> readUncached(parsed.getNamespace(), resourcePath));
    }

    private static Optional<String> readUncached(String namespace, String resourcePath) {
        Minecraft client = Minecraft.getInstance();
        ResourceLocation resourceId = ResourceLocation.fromNamespaceAndPath(namespace, resourcePath);
        try {
            Resource resource = client.getResourceManager().getResource(resourceId).orElse(null);
            if (resource != null) try (var input = resource.open()) {
                return Optional.of(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {}

        try {
            Optional<String> indexed = MOD_RESOURCES.read(namespace, resourcePath);
            if (indexed.isPresent()) return indexed;
        } catch (java.io.IOException error) {
            CustomLootTablesMod.LOGGER.warn("Could not read mod loot resource {}:{}", namespace, resourcePath, error);
        }
        if ("minecraft".equals(namespace)) try (JarFile jar = minecraftJar(client)) {
            return readJar(jar, "data/" + namespace + "/" + resourcePath);
        } catch (Exception ignored) { }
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

    private static JarFile minecraftJar(Minecraft client) throws Exception {
        var source = client.getClass().getProtectionDomain().getCodeSource();
        if (source == null) return null;
        Path path = Path.of(source.getLocation().toURI());
        return Files.isRegularFile(path) ? new JarFile(path.toFile()) : null;
    }

    private static void collectModResources() { collectModResources(false); }

    private static synchronized void collectModResources(boolean retryFailedOrigins) {
        if (resourcesCollected && !retryFailedOrigins) return;
        ModList mods = ModList.get();
        if (mods == null) return;
        for (var mod : mods.getMods()) {
            try {
                Path origin = mod.getOwningFile().getFile().getFilePath();
                MOD_RESOURCES.indexOrigin(origin);
            } catch (java.io.IOException | RuntimeException error) {
                CustomLootTablesMod.LOGGER.warn("Could not index a mod's pre-world loot resources", error);
            }
        }
        RESOURCE_CACHE.clear();
        resourcesCollected = true;
    }

    private ClientLootTablePreviewLoader() {}
}

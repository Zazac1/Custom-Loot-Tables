package fr.zazac1.customloottables.client;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Immutable resource snapshots support physical archives, nested archives and virtual mod roots. */
final class ModLootResourceIndex {
    private final String tableFolder;
    private final Set<Path> indexedOrigins = new HashSet<>();
    private volatile Map<String, Source> resources = Map.of();

    ModLootResourceIndex(String tableFolder) { this.tableFolder = tableFolder; }

    synchronized void indexOrigin(Path origin) throws IOException {
        Path normalized = origin.toAbsolutePath().normalize();
        if (indexedOrigins.contains(normalized)) return;
        Map<String, Source> additions = new LinkedHashMap<>();
        if (Files.isDirectory(normalized)) {
            Path data = normalized.resolve("data");
            if (Files.isDirectory(data)) try (var files = Files.walk(data)) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    String name = normalized.relativize(file).toString().replace('\\', '/');
                    if (isResource(name)) additions.put(name, file.getFileSystem().equals(java.nio.file.FileSystems.getDefault())
                            ? new Source(file, null) : new Source(null, Files.readString(file, StandardCharsets.UTF_8)));
                }
            }
        } else if (normalized.getFileSystem().equals(java.nio.file.FileSystems.getDefault())) {
            // A central-directory scan avoids decompressing unrelated textures/sounds in normal mod JARs.
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(normalized.toFile())) {
                for (var entries = zip.entries(); entries.hasMoreElements();) {
                    ZipEntry entry = entries.nextElement(); String name = entry.getName().replace('\\', '/');
                    if (!entry.isDirectory() && isResource(name)) try (InputStream input = zip.getInputStream(entry)) {
                        additions.put(name, new Source(null, new String(input.readAllBytes(), StandardCharsets.UTF_8)));
                    }
                }
            }
        } else {
            // Files.newInputStream also works for a jar nested inside a loader-owned ZIP filesystem.
            try (BufferedInputStream input = new BufferedInputStream(Files.newInputStream(normalized))) {
                input.mark(4);
                byte[] signature = input.readNBytes(4); input.reset();
                if (signature.length != 4 || signature[0] != 'P' || signature[1] != 'K'
                        || !((signature[2] == 3 && signature[3] == 4) || (signature[2] == 5 && signature[3] == 6)))
                    throw new IOException("Not a ZIP/JAR mod archive: " + normalized);
                try (ZipInputStream zip = new ZipInputStream(input)) {
                    for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                        String name = entry.getName().replace('\\', '/');
                        if (!entry.isDirectory() && isResource(name))
                            additions.put(name, new Source(null, new String(zip.readAllBytes(), StandardCharsets.UTF_8)));
                    }
                }
            }
        }
        Map<String, Source> updated = new LinkedHashMap<>(resources);
        updated.putAll(additions);
        resources = Collections.unmodifiableMap(updated);
        // Failed origins never poison the cache; a repaired/mounted origin can be retried.
        indexedOrigins.add(normalized);
    }

    List<String> lootTableIds() {
        return resources.keySet().stream().map(this::lootTableId).flatMap(Optional::stream).distinct().sorted().toList();
    }

    Optional<String> read(String namespace, String resourcePath) throws IOException {
        Source source = resources.get("data/" + namespace + "/" + resourcePath);
        if (source == null) return Optional.empty();
        return Optional.of(source.file == null ? source.content : Files.readString(source.file, StandardCharsets.UTF_8));
    }

    Optional<String> lootTableId(String path) {
        if (path == null) return Optional.empty();
        String[] parts = path.replace('\\', '/').split("/", 4);
        if (parts.length != 4 || !parts[0].equals("data") || !parts[2].equals(tableFolder)
                || !parts[1].matches("[a-z0-9_.-]+") || !parts[3].endsWith(".json")) return Optional.empty();
        String id = parts[3].substring(0, parts[3].length() - 5);
        return id.matches("[a-z0-9/._-]+") ? Optional.of(parts[1] + ":" + id) : Optional.empty();
    }

    private boolean isResource(String path) {
        if (lootTableId(path).isPresent()) return true;
        String[] parts = path.split("/", 4);
        return parts.length == 4 && parts[0].equals("data") && parts[1].matches("[a-z0-9_.-]+")
                && parts[2].equals("tags") && parts[3].endsWith(".json");
    }

    private record Source(Path file, String content) { }
}

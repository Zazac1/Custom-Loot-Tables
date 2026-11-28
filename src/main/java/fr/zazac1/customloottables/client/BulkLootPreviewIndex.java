package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.LootTablePreview;
import fr.zazac1.customloottables.LootTablePreviewService;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One asynchronous pass shared by every item/enchantment lookup in the bulk editor. */
final class BulkLootPreviewIndex {
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final ExecutorService PRELOAD_EXECUTOR = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Custom Loot Tables preview index");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY + 1);
        return thread;
    });

    private static volatile Map<String, LootTablePreview> previews = java.util.Collections.emptyMap();
    private static volatile Map<String, Set<String>> itemTables = java.util.Collections.emptyMap();
    private static volatile Map<String, Set<String>> enchantmentTables = java.util.Collections.emptyMap();
    private static volatile List<String> tableIds = Java8.list();
    private static volatile String signature = "";
    private static volatile int generation;
    private static volatile int progress;
    private static volatile int total;
    private static volatile boolean loading;

    static synchronized void prepare(Minecraft minecraft, List<String> ids, String contextKey,
                                     boolean preferEffectiveTables) {
        List<String> normalized = ids == null ? Java8.list() : ids.stream().distinct().sorted().collect(java.util.stream.Collectors.toList());
        String nextSignature = (contextKey == null ? "" : contextKey) + '\u0000'
                + preferEffectiveTables + '\u0000' + normalized.hashCode();
        if (nextSignature.equals(signature) && normalized.equals(tableIds) && (loading || ready())) return;

        int requestedGeneration = ++generation;
        signature = nextSignature;
        tableIds = normalized;
        progress = 0;
        total = normalized.size();
        loading = true;
        boolean useEffectiveTables = preferEffectiveTables && minecraft != null && minecraft.getSingleplayerServer() != null;

        CompletableFuture.supplyAsync(
                        () -> build(normalized, useEffectiveTables, requestedGeneration), PRELOAD_EXECUTOR)
                .thenAccept(index -> {
                    if (index == null || minecraft == null) return;
                    minecraft.execute(() -> publish(requestedGeneration, index));
                })
                .exceptionally(error -> {
                    if (minecraft != null) minecraft.execute(() -> fail(requestedGeneration));
                    return null;
                });
    }

    static synchronized void cancel() {
        generation++;
        signature = "";
        tableIds = Java8.list();
        previews = java.util.Collections.emptyMap();
        itemTables = java.util.Collections.emptyMap();
        enchantmentTables = java.util.Collections.emptyMap();
        progress = 0;
        total = 0;
        loading = false;
    }

    private static IndexData build(List<String> ids, boolean useEffectiveTables, int requestedGeneration) {
        Map<String, LootTablePreview> builtPreviews = new LinkedHashMap<>();
        Map<String, Set<String>> builtItems = new LinkedHashMap<>();
        Map<String, Set<String>> builtEnchantments = new LinkedHashMap<>();
        for (int index = 0; index < ids.size(); index++) {
            if (requestedGeneration != generation) return null;
            String id = ids.get(index);
            LootTablePreview preview;
            try {
                preview = useEffectiveTables ? LootTablePreviewService.preview(id) : null;
                if (preview == null || !preview.available()) preview = ClientLootTablePreviewLoader.load(id);
            } catch (RuntimeException ignored) {
                preview = LootTablePreview.unavailable(id);
            }
            if (preview == null) preview = LootTablePreview.unavailable(id);
            builtPreviews.put(id, preview);
            index(preview, builtItems, builtEnchantments);
            if (requestedGeneration == generation) progress = index + 1;
        }
        return new IndexData(Java8.mapCopy(builtPreviews), freeze(builtItems), freeze(builtEnchantments));
    }

    private static synchronized void publish(int requestedGeneration, IndexData index) {
        if (requestedGeneration != generation) return;
        previews = index.previews();
        itemTables = index.itemTables();
        enchantmentTables = index.enchantmentTables();
        progress = total;
        loading = false;
    }

    private static synchronized void fail(int requestedGeneration) {
        if (requestedGeneration != generation) return;
        progress = total;
        loading = false;
    }

    private static void index(LootTablePreview preview, Map<String, Set<String>> items,
                              Map<String, Set<String>> enchantments) {
        if (preview == null || !preview.available()) return;
        for (LootTablePreview.Entry entry : preview.entries()) {
            String editableTable = editableTableId(preview.tableId(), entry.sourceReference());
            if (!entry.itemId().trim().isEmpty()) add(items, entry.itemId(), editableTable);
            for (String rule : entry.enchantmentFunctions()) {
                Matcher matcher = IDENTIFIER.matcher(rule);
                while (matcher.find()) add(enchantments, matcher.group(), editableTable);
            }
        }
    }

    /** Nested results belong to their referenced table; tags remain editable in the parent table. */
    static String editableTableId(String previewTableId, String sourceReference) {
        if (sourceReference == null || sourceReference.trim().isEmpty() || sourceReference.startsWith("#")) {
            return previewTableId;
        }
        return IDENTIFIER.matcher(sourceReference).matches() ? sourceReference : previewTableId;
    }

    private static Map<String, Set<String>> freeze(Map<String, Set<String>> source) {
        Map<String, Set<String>> frozen = new LinkedHashMap<>();
        source.forEach((key, value) -> frozen.put(key,
                Collections.unmodifiableSet(new LinkedHashSet<>(value))));
        return Collections.unmodifiableMap(frozen);
    }

    private static void add(Map<String, Set<String>> index, String value, String tableId) {
        index.computeIfAbsent(value, ignored -> new LinkedHashSet<>()).add(tableId);
    }

    static List<String> matchingItems(String itemId) { return matches(itemTables, itemId); }
    static List<String> matchingEnchantments(String enchantmentId) {
        return matches(enchantmentTables, enchantmentId);
    }

    private static List<String> matches(Map<String, Set<String>> index, String value) {
        return new ArrayList<>(index.getOrDefault(value, Java8.set()));
    }

    static LootTablePreview preview(String tableId) { return previews.get(tableId); }
    static boolean ready() { return !loading && progress >= total; }
    static int progress() { return progress; }
    static int total() { return total; }

    static List<String> identifiers(String text) {
        List<String> result = new ArrayList<>();
        if (text == null) return result;
        Matcher matcher = IDENTIFIER.matcher(text);
        while (matcher.find()) result.add(matcher.group());
        return Java8.listCopy(result);
    }

    @com.github.bsideup.jabel.Desugar
    private record IndexData(Map<String, LootTablePreview> previews,
                             Map<String, Set<String>> itemTables,
                             Map<String, Set<String>> enchantmentTables) { }

    private BulkLootPreviewIndex() { }
}

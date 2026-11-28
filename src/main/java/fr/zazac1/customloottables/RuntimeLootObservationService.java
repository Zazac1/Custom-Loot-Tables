package fr.zazac1.customloottables;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Records final container contents without pretending observations are static loot-pool entries. */
public final class RuntimeLootObservationService {
    private static final int MAX_SAMPLES_PER_TABLE = 32;
    private static final Map<String, Map<String, Observation>> OBSERVATIONS = new ConcurrentHashMap<>();
    private static final Map<String, AtomicInteger> SAMPLE_COUNTS = new ConcurrentHashMap<>();
    private static final Map<LootTable, ResourceLocation> TABLE_IDS = java.util.Collections.synchronizedMap(
            new java.util.IdentityHashMap<>());

    public static void registerLoadedTable(ResourceLocation id, LootTable table) {
        if (id != null && table != null) TABLE_IDS.put(table, id);
    }

    public static void observe(LootTable table, Container inventory) {
        ResourceLocation id = TABLE_IDS.get(table);
        if (id != null) observe(id, inventory);
    }

    /**
     * Reserves one of a small number of useful runtime samples.  Loot generation is a hot path;
     * after the preview has enough evidence, it must return to being effectively free.
     */
    public static Sample claimSample(LootTable table) {
        ResourceLocation id = TABLE_IDS.get(table);
        if (id == null) return null;
        AtomicInteger counter = SAMPLE_COUNTS.computeIfAbsent(id.toString(), ignored -> new AtomicInteger());
        while (true) {
            int current = counter.get();
            if (current >= MAX_SAMPLES_PER_TABLE) return null;
            if (counter.compareAndSet(current, current + 1)) return new Sample(id, current + 1);
        }
    }

    public static void observe(Sample sample, Container inventory) {
        if (sample != null) observe(sample.tableId(), inventory, sample.number());
    }

    public static void observe(ResourceLocation tableId, Container inventory) {
        observe(tableId, inventory, 1);
    }

    private static void observe(ResourceLocation tableId, Container inventory, int sampleNumber) {
        if (tableId == null || inventory == null) return;
        Map<String, Integer> contents = new java.util.HashMap<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            contents.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        }
        Map<String, Observation> table = OBSERVATIONS.computeIfAbsent(tableId.toString(),
                ignored -> new ConcurrentHashMap<>());
        boolean[] discoveryChanged = {false};
        contents.forEach((itemId, count) -> table.compute(itemId, (ignored, previous) -> {
            if (previous == null || count > previous.maxCount) discoveryChanged[0] = true;
            return previous == null ? new Observation(1, count) : new Observation(previous.occurrences + 1,
                    Math.max(previous.maxCount, count));
        }));
        // Counts are refreshed at exponentially spaced samples. New items and larger stacks remain immediate.
        if (!contents.isEmpty() && (discoveryChanged[0] || (sampleNumber & (sampleNumber - 1)) == 0)) {
            LootTablePreviewService.invalidate(tableId.toString());
        }
    }

    public static List<ObservedItem> observations(String tableId) {
        Map<String, Observation> table = OBSERVATIONS.get(tableId);
        if (table == null) return List.of();
        List<ObservedItem> result = new ArrayList<>();
        table.forEach((itemId, observation) -> result.add(new ObservedItem(itemId,
                observation.occurrences, observation.maxCount)));
        result.sort(Comparator.comparing(ObservedItem::itemId));
        return List.copyOf(result);
    }

    public static void clear() {
        OBSERVATIONS.clear();
        SAMPLE_COUNTS.clear();
        TABLE_IDS.clear();
    }

    public record ObservedItem(String itemId, int observations, int maxCount) { }
    public record Sample(ResourceLocation tableId, int number) { }
    private record Observation(int occurrences, int maxCount) { }
    private RuntimeLootObservationService() { }
}





package fr.zazac1.customloottables;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.LootTable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;

/** Records final container contents without pretending observations are static pool entries. */
public final class RuntimeLootObservationService {
    private static final int MAX_SAMPLES_PER_TABLE = 32;
    private static final Map<String, Map<String, Observation>> OBSERVATIONS = new ConcurrentHashMap<>();
    private static final Map<String, AtomicInteger> SAMPLE_COUNTS = new ConcurrentHashMap<>();
    private static final Map<LootTable, ResourceLocation> TABLE_IDS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    public static void registerLoadedTable(ResourceLocation id, LootTable table) { if (id != null && table != null) TABLE_IDS.put(table, id); }
    public static void observe(LootTable table, IInventory inventory) {
        ResourceLocation id = TABLE_IDS.get(table);
        if (id != null) observe(id, inventory);
    }
    public static void observe(ResourceLocation id, IInventory inventory) { observe(id, inventory, 1); }
    public static Sample claimSample(LootTable table) {
        ResourceLocation id = TABLE_IDS.get(table); if (id == null) return null;
        AtomicInteger counter = SAMPLE_COUNTS.computeIfAbsent(id.toString(), ignored -> new AtomicInteger());
        while (true) { int current = counter.get(); if (current >= MAX_SAMPLES_PER_TABLE) return null;
            if (counter.compareAndSet(current, current + 1)) return new Sample(id, current + 1); }
    }
    public static void observe(Sample sample, IInventory inventory) { if (sample != null) observe(sample.tableId(), inventory, sample.number()); }
    private static void observe(ResourceLocation tableId, IInventory inventory, int sampleNumber) {
        if (tableId == null || inventory == null) return;
        Map<String, Integer> contents = new java.util.HashMap<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot); if (stack.isEmpty()) continue;
            contents.merge(Registry.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        }
        Map<String, Observation> table = OBSERVATIONS.computeIfAbsent(tableId.toString(), ignored -> new ConcurrentHashMap<>());
        boolean[] changed = {false};
        contents.forEach((itemId, count) -> table.compute(itemId, (ignored, previous) -> {
            if (previous == null || count > previous.maxCount) changed[0] = true;
            return previous == null ? new Observation(1, count) : new Observation(previous.occurrences + 1, Math.max(previous.maxCount, count));
        }));
        if (!contents.isEmpty() && (changed[0] || (sampleNumber & (sampleNumber - 1)) == 0)) LootTablePreviewService.invalidate(tableId.toString());
    }
    public static List<ObservedItem> observations(String tableId) {
        Map<String, Observation> table = OBSERVATIONS.get(tableId); if (table == null) return new ArrayList<>();
        List<ObservedItem> result = new ArrayList<>();
        table.forEach((itemId, observation) -> result.add(new ObservedItem(itemId, observation.occurrences, observation.maxCount)));
        result.sort(Comparator.comparing(ObservedItem::itemId)); return result;
    }
    public static void clear() { OBSERVATIONS.clear(); SAMPLE_COUNTS.clear(); TABLE_IDS.clear(); }
    @com.github.bsideup.jabel.Desugar public record ObservedItem(String itemId, int observations, int maxCount) { }
    @com.github.bsideup.jabel.Desugar public record Sample(ResourceLocation tableId, int number) { }
    @com.github.bsideup.jabel.Desugar private record Observation(int occurrences, int maxCount) { }
    private RuntimeLootObservationService() { }
}

package fr.zazac1.customloottables;

import java.util.List;

/** Lightweight, display-only representation of a datapack loot table. */
@com.github.bsideup.jabel.Desugar
public record LootTablePreview(
        String tableId,
        String type,
        List<String> poolRolls,
        List<Entry> entries,
        boolean conditional,
        boolean dynamic,
        boolean available,
        List<Pool> pools,
        String source,
        String rawJson,
        List<RuntimeEntry> runtimeEntries
) {
    public LootTablePreview(String tableId, String type, List<String> poolRolls, List<Entry> entries,
                            boolean conditional, boolean dynamic, boolean available, List<Pool> pools,
                            String source, String rawJson) {
        this(tableId, type, poolRolls, entries, conditional, dynamic, available, pools, source, rawJson, Java8.list());
    }

    /** Backwards-compatible constructor used by the 1.0.x tests and packet payloads. */
    public LootTablePreview(String tableId, String type, List<String> poolRolls, List<Entry> entries,
                            boolean conditional, boolean dynamic, boolean available) {
        this(tableId, type, poolRolls, entries, conditional, dynamic, available,
                legacyPools(poolRolls, entries), "unknown", "", Java8.list());
    }

    public LootTablePreview {
        runtimeEntries = runtimeEntries == null ? Java8.list() : Java8.listCopy(runtimeEntries);
    }

    @com.github.bsideup.jabel.Desugar
    public record RuntimeEntry(String itemId, int observations, int maxCount, boolean representedStatically) { }

    @com.github.bsideup.jabel.Desugar
    public record Pool(int index, String rolls, String bonusRolls, List<Entry> entries,
                       boolean conditional, boolean functional, String conditionsJson,
                       String functionsJson, String rawJson) {
        public Pool {
            entries = entries == null ? Java8.list() : Java8.listCopy(entries);
            rolls = rolls == null || rolls.trim().isEmpty() ? "1" : rolls;
            bonusRolls = bonusRolls == null || bonusRolls.trim().isEmpty() ? "0" : bonusRolls;
            conditionsJson = conditionsJson == null ? "[]" : conditionsJson;
            functionsJson = functionsJson == null ? "[]" : functionsJson;
            rawJson = rawJson == null ? "" : rawJson;
        }
    }

    @com.github.bsideup.jabel.Desugar
    public record Entry(String itemId, int weight, int minCount, int maxCount,
                        int pool, boolean conditional, String stackData, String customItemName,
                         String sourceReference, String entryType, String rawJson,
                         String conditionsJson, String functionsJson, String origin,
                         List<String> enchantmentFunctions) {
        public Entry(String itemId, int weight, int minCount, int maxCount, int pool, boolean conditional) {
            this(itemId, weight, minCount, maxCount, pool, conditional, "", "", "",
                    "item", "", "[]", "[]", "resource", Java8.list());
        }

        public Entry(String itemId, int weight, int minCount, int maxCount, int pool, boolean conditional,
                     String stackData, String customItemName, String sourceReference) {
            this(itemId, weight, minCount, maxCount, pool, conditional, stackData, customItemName,
                    sourceReference, "item", "", "[]", "[]", "resource", Java8.list());
        }

        public Entry {
            itemId = itemId == null ? "" : itemId;
            stackData = stackData == null ? "" : stackData;
            customItemName = customItemName == null ? "" : customItemName;
            sourceReference = sourceReference == null ? "" : sourceReference;
            entryType = entryType == null || entryType.trim().isEmpty() ? "unknown" : entryType;
            rawJson = rawJson == null ? "" : rawJson;
            conditionsJson = conditionsJson == null ? "[]" : conditionsJson;
            functionsJson = functionsJson == null ? "[]" : functionsJson;
            origin = origin == null || origin.trim().isEmpty() ? "unknown" : origin;
            enchantmentFunctions = enchantmentFunctions == null ? Java8.list() : Java8.listCopy(enchantmentFunctions);
        }

        /** Metadata added in 1.1.0 must not break equality used by legacy preview tests/callers. */
        @Override
        public boolean equals(Object object) {
            if (this == object) return true;
            if (!(object instanceof Entry other)) return false;
            return weight == other.weight && minCount == other.minCount && maxCount == other.maxCount
                    && pool == other.pool && conditional == other.conditional
                    && itemId.equals(other.itemId) && stackData.equals(other.stackData)
                    && customItemName.equals(other.customItemName)
                    && sourceReference.equals(other.sourceReference);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(itemId, weight, minCount, maxCount, pool, conditional,
                    stackData, customItemName, sourceReference);
        }
    }

    public static LootTablePreview unavailable(String id) {
        return new LootTablePreview(id, "generic", Java8.list(), Java8.list(), false, false, false,
                Java8.list(), "unknown", "", Java8.list());
    }

    private static List<Pool> legacyPools(List<String> rolls, List<Entry> entries) {
        if ((rolls == null || rolls.isEmpty()) && (entries == null || entries.isEmpty())) return Java8.list();
        int count = rolls == null ? 0 : rolls.size();
        if (entries != null) for (Entry entry : entries) count = Math.max(count, entry.pool() + 1);
        java.util.ArrayList<Pool> pools = new java.util.ArrayList<>();
        for (int index = 0; index < count; index++) {
            int poolIndex = index;
            List<Entry> poolEntries = entries == null ? Java8.list()
                    : entries.stream().filter(entry -> entry.pool() == poolIndex).collect(java.util.stream.Collectors.toList());
            String poolRolls = rolls != null && index < rolls.size() ? rolls.get(index) : "1";
            pools.add(new Pool(index, poolRolls, "0", poolEntries,
                    poolEntries.stream().anyMatch(Entry::conditional), false, "[]", "[]", ""));
        }
        return Java8.listCopy(pools);
    }
}






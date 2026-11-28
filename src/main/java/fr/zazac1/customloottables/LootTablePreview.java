package fr.zazac1.customloottables;

import java.util.List;

/** Lightweight, display-only representation of a datapack loot table. */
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
        this(tableId, type, poolRolls, entries, conditional, dynamic, available, pools, source, rawJson, List.of());
    }

    /** Backwards-compatible constructor used by the 1.0.x tests and packet payloads. */
    public LootTablePreview(String tableId, String type, List<String> poolRolls, List<Entry> entries,
                            boolean conditional, boolean dynamic, boolean available) {
        this(tableId, type, poolRolls, entries, conditional, dynamic, available,
                legacyPools(poolRolls, entries), "unknown", "", List.of());
    }

    public LootTablePreview {
        runtimeEntries = runtimeEntries == null ? List.of() : List.copyOf(runtimeEntries);
    }

    public record RuntimeEntry(String itemId, int observations, int maxCount, boolean representedStatically) { }

    public record Pool(int index, String rolls, String bonusRolls, List<Entry> entries,
                       boolean conditional, boolean functional, String conditionsJson,
                       String functionsJson, String rawJson) {
        public Pool {
            entries = entries == null ? List.of() : List.copyOf(entries);
            rolls = rolls == null || rolls.isBlank() ? "1" : rolls;
            bonusRolls = bonusRolls == null || bonusRolls.isBlank() ? "0" : bonusRolls;
            conditionsJson = conditionsJson == null ? "[]" : conditionsJson;
            functionsJson = functionsJson == null ? "[]" : functionsJson;
            rawJson = rawJson == null ? "" : rawJson;
        }
    }

    public record Entry(String itemId, int weight, int minCount, int maxCount,
                        int pool, boolean conditional, String stackData, String customItemName,
                         String sourceReference, String entryType, String rawJson,
                         String conditionsJson, String functionsJson, String origin,
                         List<String> enchantmentFunctions) {
        public Entry(String itemId, int weight, int minCount, int maxCount, int pool, boolean conditional) {
            this(itemId, weight, minCount, maxCount, pool, conditional, "", "", "",
                    "item", "", "[]", "[]", "resource", List.of());
        }

        public Entry(String itemId, int weight, int minCount, int maxCount, int pool, boolean conditional,
                     String stackData, String customItemName, String sourceReference) {
            this(itemId, weight, minCount, maxCount, pool, conditional, stackData, customItemName,
                    sourceReference, "item", "", "[]", "[]", "resource", List.of());
        }

        public Entry {
            itemId = itemId == null ? "" : itemId;
            stackData = stackData == null ? "" : stackData;
            customItemName = customItemName == null ? "" : customItemName;
            sourceReference = sourceReference == null ? "" : sourceReference;
            entryType = entryType == null || entryType.isBlank() ? "unknown" : entryType;
            rawJson = rawJson == null ? "" : rawJson;
            conditionsJson = conditionsJson == null ? "[]" : conditionsJson;
            functionsJson = functionsJson == null ? "[]" : functionsJson;
            origin = origin == null || origin.isBlank() ? "unknown" : origin;
            enchantmentFunctions = enchantmentFunctions == null ? List.of() : List.copyOf(enchantmentFunctions);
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
        return new LootTablePreview(id, "generic", List.of(), List.of(), false, false, false,
                List.of(), "unknown", "", List.of());
    }

    private static List<Pool> legacyPools(List<String> rolls, List<Entry> entries) {
        if ((rolls == null || rolls.isEmpty()) && (entries == null || entries.isEmpty())) return List.of();
        int count = rolls == null ? 0 : rolls.size();
        if (entries != null) for (Entry entry : entries) count = Math.max(count, entry.pool() + 1);
        java.util.ArrayList<Pool> pools = new java.util.ArrayList<>();
        for (int index = 0; index < count; index++) {
            int poolIndex = index;
            List<Entry> poolEntries = entries == null ? List.of()
                    : entries.stream().filter(entry -> entry.pool() == poolIndex).toList();
            String poolRolls = rolls != null && index < rolls.size() ? rolls.get(index) : "1";
            pools.add(new Pool(index, poolRolls, "0", poolEntries,
                    poolEntries.stream().anyMatch(Entry::conditional), false, "[]", "[]", ""));
        }
        return List.copyOf(pools);
    }
}






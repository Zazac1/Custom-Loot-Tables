package fr.zazac1.customloottables;

import java.util.ArrayList;
import java.util.List;

public final class LootTableDefinition {
    public String id = "";
    public String mode = "append";
    public String type = "chest";
    public boolean enabled = true;
    public int rolls = 1;
    public List<LootEntryDefinition> entries = new ArrayList<>();
    /** 1.1.0 pool-aware format. Empty means the legacy rolls/entries pair above. */
    public List<LootPoolDefinition> pools = new ArrayList<>();

    /** Global Library state: automatically keeps this table available in every local world. */
    public Boolean global_auto_add;

    /** Source library table for an automatically managed world copy. */
    public String global_library_source_id;

    public LootTableDefinition copy() {
        LootTableDefinition copy = new LootTableDefinition();
        copy.id = id;
        copy.mode = mode;
        copy.type = type;
        copy.enabled = enabled;
        copy.rolls = rolls;
        copy.global_auto_add = global_auto_add;
        copy.global_library_source_id = global_library_source_id;
        for (LootEntryDefinition entry : entries) copy.entries.add(entry.copy());
        for (LootPoolDefinition pool : pools) copy.pools.add(pool.copy());
        return copy;
    }

    public List<LootPoolDefinition> effectivePools() {
        if (!pools.isEmpty()) return pools;
        LootPoolDefinition legacy = new LootPoolDefinition();
        legacy.name = "Pool 1";
        legacy.rolls = rolls;
        legacy.rolls_json = Integer.toString(rolls);
        legacy.entries = entries;
        return List.of(legacy);
    }

    public int entryCount() {
        if (pools.isEmpty()) return entries.size();
        return pools.stream().mapToInt(pool -> pool.entries.size()).sum();
    }

    public List<LootEntryDefinition> allEntries() {
        if (pools.isEmpty()) return entries;
        return pools.stream().flatMap(pool -> pool.entries.stream()).toList();
    }
}




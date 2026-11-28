package fr.zazac1.customloottables;

import java.util.ArrayList;
import java.util.List;

/**
 * Persistent reversible state for bulk item/enchantment exclusions on one loot table.
 *
 * <p>The generated replacement no longer contains the excluded value, so it cannot be
 * rediscovered by scanning that replacement. Keeping the effective base and the previous
 * configured definition makes exclusions visible and reversible after reopening the editor.</p>
 */
public final class BulkLootTableState {
    public String table_id = "";
    public LootTableDefinition effective_base = new LootTableDefinition();
    public boolean originally_configured;
    public int original_index = -1;
    public LootTableDefinition original_table;
    public List<String> excluded_items = new ArrayList<>();
    public List<String> excluded_enchantments = new ArrayList<>();

    public boolean excludes(String kind, String targetId) {
        return "enchantment".equals(kind)
                ? excluded_enchantments.contains(targetId)
                : excluded_items.contains(targetId);
    }

    public boolean empty() {
        return excluded_items.isEmpty() && excluded_enchantments.isEmpty();
    }

    public BulkLootTableState copy() {
        BulkLootTableState copy = new BulkLootTableState();
        copy.table_id = table_id;
        copy.effective_base = effective_base == null ? null : effective_base.copy();
        copy.originally_configured = originally_configured;
        copy.original_index = original_index;
        copy.original_table = original_table == null ? null : original_table.copy();
        copy.excluded_items.addAll(excluded_items);
        copy.excluded_enchantments.addAll(excluded_enchantments);
        return copy;
    }
}




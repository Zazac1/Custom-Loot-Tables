package fr.zazac1.customloottables;

import java.util.List;

/** Applies and reverses persistent bulk exclusions without losing unrelated exclusions. */
public final class BulkLootStateEditor {
    public static final String ITEM = "item";
    public static final String ENCHANTMENT = "enchantment";

    public static BulkLootTableState find(LootTargetConfig target, String tableId) {
        if (target == null || target.bulk_table_states == null) return null;
        return target.bulk_table_states.stream()
                .filter(state -> tableId.equals(state.table_id)).findFirst().orElse(null);
    }

    public static boolean isExcluded(LootTargetConfig target, String tableId, String kind, String targetId) {
        BulkLootTableState state = find(target, tableId);
        return state != null && state.excludes(kind, targetId);
    }

    public static boolean hasExclusions(LootTargetConfig target, String kind, String targetId) {
        return target != null && target.bulk_table_states != null
                && target.bulk_table_states.stream().anyMatch(state -> state.excludes(kind, targetId));
    }

    public static List<String> excludedTableIds(LootTargetConfig target, String kind, String targetId) {
        if (target == null || target.bulk_table_states == null) return java.util.Collections.emptyList();
        return target.bulk_table_states.stream().filter(state -> state.excludes(kind, targetId))
                .map(state -> state.table_id).distinct().collect(java.util.stream.Collectors.toList());
    }

    public static void setExcluded(LootTargetConfig target, String tableId, String kind, String targetId,
                                   boolean excluded, LootTableDefinition effectiveBase,
                                   List<String> enchantmentIds) {
        if (target == null || tableId == null || targetId == null) return;
        BulkLootTableState state = find(target, tableId);
        if (excluded && state == null) {
            if (effectiveBase == null) return;
            state = new BulkLootTableState();
            state.table_id = tableId;
            state.effective_base = effectiveBase.copy();
            int index = indexOf(target, tableId);
            state.originally_configured = index >= 0;
            state.original_index = index;
            state.original_table = index < 0 ? null : target.loot_tables.get(index).copy();
            if (state.original_table != null) {
                state.effective_base.global_auto_add = state.original_table.global_auto_add;
                state.effective_base.global_library_source_id = state.original_table.global_library_source_id;
            }
            target.bulk_table_states.add(state);
        }
        if (state == null) return;

        List<String> values = ENCHANTMENT.equals(kind)
                ? state.excluded_enchantments : state.excluded_items;
        if (excluded) {
            if (!values.contains(targetId)) values.add(targetId);
        } else {
            values.remove(targetId);
        }
        rebuild(target, state, enchantmentIds);
    }

    public static boolean restoreTarget(LootTargetConfig target, String kind, String targetId,
                                        List<String> enchantmentIds) {
        if (target == null || target.bulk_table_states == null) return false;
        List<BulkLootTableState> affected = target.bulk_table_states.stream()
                .filter(state -> state.excludes(kind, targetId)).collect(java.util.stream.Collectors.toList());
        for (BulkLootTableState state : affected) {
            (ENCHANTMENT.equals(kind) ? state.excluded_enchantments : state.excluded_items).remove(targetId);
            rebuild(target, state, enchantmentIds);
        }
        return !affected.isEmpty();
    }

    public static void discard(LootTargetConfig target, String tableId) {
        if (target != null && target.bulk_table_states != null) {
            target.bulk_table_states.removeIf(state -> tableId.equals(state.table_id));
        }
    }

    private static void rebuild(LootTargetConfig target, BulkLootTableState state,
                                List<String> enchantmentIds) {
        target.loot_tables.removeIf(table -> state.table_id.equals(table.id));
        if (state.empty()) {
            if (state.originally_configured && state.original_table != null) {
                target.loot_tables.add(Math.max(0, Math.min(state.original_index, target.loot_tables.size())),
                        state.original_table.copy());
            }
            target.bulk_table_states.remove(state);
            return;
        }

        LootTableDefinition replacement = state.effective_base.copy();
        for (String itemId : state.excluded_items) BulkLootTableEditor.removeItem(replacement, itemId);
        for (String enchantmentId : state.excluded_enchantments) {
            BulkLootTableEditor.removeEnchantment(replacement, enchantmentId, enchantmentIds);
        }
        replacement.id = state.table_id;
        replacement.mode = replacement.entryCount() == 0 ? "empty" : "replace";
        int index = state.original_index < 0 ? target.loot_tables.size()
                : Math.min(state.original_index, target.loot_tables.size());
        target.loot_tables.add(index, replacement);
    }

    private static int indexOf(LootTargetConfig target, String tableId) {
        for (int index = 0; index < target.loot_tables.size(); index++) {
            if (tableId.equals(target.loot_tables.get(index).id)) return index;
        }
        return -1;
    }

    private BulkLootStateEditor() { }
}


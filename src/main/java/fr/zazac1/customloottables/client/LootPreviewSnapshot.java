package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import java.util.ArrayList;
import java.util.List;

/** Immutable-at-capture input for previewing an unsaved editor draft. */
final class LootPreviewSnapshot {
    private final LootTableDefinition table;
    private final LootTablePreview originalPreview;
    private final LootTablePreview originalSimulation;

    static LootPreviewSnapshot capture(LootTableDefinition draft) {
        LootTableDefinition table = draft.copy();
        String exactId = table.id;
        return new LootPreviewSnapshot(table,
                ClientLootTablePreviewLoader.load(exactId),
                ClientLootTablePreviewLoader.loadForSimulation(exactId));
    }

    static LootPreviewSnapshot of(LootTableDefinition draft, LootTablePreview originalPreview,
                                  LootTablePreview originalSimulation) {
        return new LootPreviewSnapshot(draft, originalPreview, originalSimulation);
    }

    private LootPreviewSnapshot(LootTableDefinition table, LootTablePreview originalPreview,
                                LootTablePreview originalSimulation) {
        this.table = table.copy();
        this.originalPreview = copyPreview(originalPreview, this.table.id);
        this.originalSimulation = copyPreview(originalSimulation, this.table.id);
    }

    LootTableDefinition table() {
        return table.copy();
    }

    LootTablePreview originalSimulation() {
        return originalSimulation;
    }

    boolean includesOriginal() {
        return "append".equals(table.mode) && originalSimulation.available();
    }

    boolean includesDraft() {
        return !"empty".equals(table.mode);
    }

    List<LootTablePreview.Entry> possibleEntries() {
        if ("empty".equals(table.mode)) return Java8.list();
        List<LootTablePreview.Entry> result = new ArrayList<>();
        if ("append".equals(table.mode) && originalPreview.available()) {
            result.addAll(originalPreview.entries());
        }
        for (LootEntryDefinition entry : table.entries) result.add(previewEntry(entry));
        return Java8.listCopy(result);
    }

    private static LootTablePreview.Entry previewEntry(LootEntryDefinition entry) {
        return new LootTablePreview.Entry(entry.item_id, entry.weight, entry.min_count, entry.max_count,
                0, false, entry.stack_data, entry.custom_item_name, entry.source_reference);
    }

    private static LootTablePreview copyPreview(LootTablePreview preview, String exactId) {
        if (preview == null) return LootTablePreview.unavailable(exactId);
        return new LootTablePreview(preview.tableId(), preview.type(), Java8.listCopy(preview.poolRolls()),
                Java8.listCopy(preview.entries()), preview.conditional(), preview.dynamic(), preview.available());
    }
}

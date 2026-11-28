package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTablePreview;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Visual drop preview; chest tables can be rolled repeatedly into a 27-slot chest. */
final class LootPreviewScreen extends StyledScreen {
    private final Screen parent;
    private final LootTableDefinition table;
    private final LootTablePreview originalPreview;
    private final LootTablePreview originalSimulation;
    private final Random random = new Random();
    private final List<ItemStack> rolled = new ArrayList<>();

    LootPreviewScreen(Screen parent, LootTableDefinition table) {
        super(Component.translatable("customloottables.preview.screen_title"));
        this.parent = parent;
        // Preview the exact unsaved editor state. The deep copy keeps entries and their
        // stack/custom-recipe metadata independent from any later editor/config mutation.
        this.table = previewSnapshot(table);
        this.originalPreview = ClientLootTablePreviewLoader.load(this.table.id);
        this.originalSimulation = ClientLootTablePreviewLoader.loadForSimulation(this.table.id);
        rollChest();
    }

    static LootTableDefinition previewSnapshot(LootTableDefinition draft) {
        return draft.copy();
    }

    static LootTableDefinition snapshotDraft(LootTableDefinition draft) {
        return previewSnapshot(draft);
    }

    static List<LootEntryDefinition> snapshotEntries(LootTableDefinition draft, LootTablePreview original) {
        List<LootEntryDefinition> result = new ArrayList<>();
        PreviewSources sources = previewSources(draft, original != null && original.available());
        if (sources.original() && original != null) for (LootTablePreview.Entry source : original.entries()) {
            LootEntryDefinition entry = new LootEntryDefinition();
            entry.item_id = source.itemId();
            entry.stack_data = source.stackData();
            entry.custom_item_name = source.customItemName();
            entry.source_reference = source.sourceReference();
            entry.weight = source.weight();
            entry.min_count = source.minCount();
            entry.max_count = source.maxCount();
            result.add(entry);
        }
        if (sources.draft()) draft.allEntries().forEach(entry -> result.add(entry.copy()));
        return List.copyOf(result);
    }

    static PreviewSources previewSources(LootTableDefinition draft, boolean originalAvailable) {
        boolean includeOriginal = originalAvailable && (!draft.enabled || "append".equals(draft.mode));
        boolean includeDraft = draft.enabled && !"empty".equals(draft.mode);
        return new PreviewSources(includeOriginal, includeDraft);
    }

    record PreviewSources(boolean original, boolean draft) { }

    @Override
    protected void init() {
        int y = height - 28;
        if ("chest".equals(table.type)) {
            addRenderableWidget(Button.builder(Component.translatable("customloottables.preview.reroll"), button -> rollChest())
                    .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.preview.reroll")))
                    .bounds(width / 2 - 104, y, 100, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("customloottables.button.back"), button -> onClose())
                    .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.back")))
                    .bounds(width / 2 + 4, y, 100, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.translatable("customloottables.button.back"), button -> onClose())
                    .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.back")))
                    .bounds(width / 2 - 50, y, 100, 20).build());
        }
    }

    private void rollChest() {
        rolled.clear();
        for (int slot = 0; slot < 27; slot++) rolled.add(ItemStack.EMPTY);
        if (!"chest".equals(table.type)) return;

        List<ItemStack> generated = new ArrayList<>();
        PreviewSources sources = previewSources(table,
                originalSimulation != null && originalSimulation.available());
        if (sources.original()) rollOriginal(generated);
        if (sources.draft()) rollCustom(generated);
        distributeLikeChest(generated);
    }

    private void rollCustom(List<ItemStack> generated) {
        for (var pool : table.effectivePools()) {
            List<LootEntryDefinition> entries = pool.entries.stream()
                    .filter(entry -> entry.enabled
                            && ("item".equals(entry.entry_type) || "empty".equals(entry.entry_type)))
                    .toList();
            if (entries.isEmpty()) continue;
            int totalWeight = entries.stream().mapToInt(entry -> Math.max(1, entry.weight)).sum();
            String rollsJson = pool.rolls_provider_modified
                    ? pool.rolls_json
                    : pool.rolls_modified ? Integer.toString(pool.rolls) : pool.rolls_json;
            int rolls = LootNumberProviderEditor.sampleRolls(rollsJson, pool.rolls, random);
            for (int roll = 0; roll < rolls; roll++) {
                int value = random.nextInt(Math.max(1, totalWeight));
                LootEntryDefinition chosen = entries.get(0);
                for (LootEntryDefinition entry : entries) {
                    value -= Math.max(1, entry.weight);
                    if (value < 0) { chosen = entry; break; }
                }
                if ("empty".equals(chosen.entry_type)) continue;
                ItemStack stack = stack(chosen);
                if (!stack.isEmpty()) {
                    int count = chosen.min_count + random.nextInt(
                            Math.max(1, chosen.max_count - chosen.min_count + 1));
                    addGeneratedStack(generated, stack, count);
                }
            }
        }
    }

    private void rollOriginal(List<ItemStack> generated) {
        // The catalogue merges duplicate items; sampling must retain every weighted alternative.
        if (originalSimulation == null || !originalSimulation.available() || originalSimulation.entries().isEmpty()) return;
        int poolCount = originalSimulation.poolRolls().size();
        for (LootTablePreview.Entry entry : originalSimulation.entries()) poolCount = Math.max(poolCount, entry.pool() + 1);
        for (int pool = 0; pool < poolCount; pool++) {
            List<LootTablePreview.Entry> candidates = new ArrayList<>();
            for (LootTablePreview.Entry entry : originalSimulation.entries()) if (entry.pool() == pool) candidates.add(entry);
            if (candidates.isEmpty()) continue;
            int rolls = pool < originalSimulation.poolRolls().size()
                    ? randomRollCount(originalSimulation.poolRolls().get(pool)) : 1;
            int totalWeight = candidates.stream().mapToInt(entry -> Math.max(1, entry.weight())).sum();
            for (int roll = 0; roll < rolls; roll++) {
                int value = random.nextInt(Math.max(1, totalWeight));
                LootTablePreview.Entry chosen = candidates.get(0);
                for (LootTablePreview.Entry entry : candidates) {
                    value -= Math.max(1, entry.weight());
                    if (value < 0) { chosen = entry; break; }
                }
                ItemStack stack = stack(chosen);
                if (!stack.isEmpty()) {
                    int count = chosen.minCount() + random.nextInt(Math.max(1, chosen.maxCount() - chosen.minCount() + 1));
                    addGeneratedStack(generated, stack, count);
                }
            }
        }
    }

    private int randomRollCount(String description) {
        if (description == null || description.isBlank()) return 1;
        String normalized = description.trim().replace('–', '-');
        try {
            if (!normalized.contains("-")) return Math.max(0, (int) Math.floor(Double.parseDouble(normalized)));
            String[] range = normalized.split("-", 2);
            int min = Math.max(0, (int) Math.floor(Double.parseDouble(range[0].trim())));
            int max = Math.max(min, (int) Math.floor(Double.parseDouble(range[1].trim())));
            return min + random.nextInt(max - min + 1);
        } catch (RuntimeException ignored) {
            return 1;
        }
    }

    private void addGeneratedStack(List<ItemStack> generated, ItemStack template, int count) {
        int remaining = Math.max(0, count);
        while (remaining > 0) {
            ItemStack stack = template.copy();
            int part = Math.min(stack.getMaxStackSize(), remaining);
            stack.setCount(part);
            generated.add(stack);
            remaining -= part;
        }
    }

    /** Mirrors the visible part of LootTable#supplyInventory: split, shuffle, then fill random slots. */
    private void distributeLikeChest(List<ItemStack> generated) {
        int freeSlots = Math.max(0, 27 - generated.size());
        while (freeSlots > 0) {
            List<ItemStack> splittable = generated.stream().filter(stack -> stack.getCount() > 1).toList();
            if (splittable.isEmpty()) break;
            ItemStack source = splittable.get(random.nextInt(splittable.size()));
            int splitCount = 1 + random.nextInt(Math.max(1, source.getCount() / 2));
            generated.add(source.split(splitCount));
            freeSlots--;
        }
        Collections.shuffle(generated, random);
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < 27; slot++) slots.add(slot);
        Collections.shuffle(slots, random);
        for (int index = 0; index < Math.min(27, generated.size()); index++) {
            rolled.set(slots.get(index), generated.get(index));
        }
    }

    private ItemStack stack(LootEntryDefinition entry) {
        return ClientLootStacks.fromEntry(entry);
    }

    private ItemStack stack(LootTablePreview.Entry entry) {
        LootEntryDefinition definition = new LootEntryDefinition();
        definition.item_id = entry.itemId();
        definition.stack_data = entry.stackData();
        definition.custom_item_name = entry.customItemName();
        definition.source_reference = entry.sourceReference();
        return ClientLootStacks.fromEntry(definition);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredString(font, title, width / 2, 12, ScreenStyle.TEXT);
        context.drawCenteredString(font, fit(table.id, width - 36), width / 2, 28, ScreenStyle.MUTED);
        int left = Math.max(12, width / 2 - 180);
        int right = Math.min(width - 12, width / 2 + 180);
        ScreenStyle.panel(context, left, 48, right, height - 36);
        if ("chest".equals(table.type)) drawChest(context, mouseX, mouseY);
        else drawPossibleDrops(context, mouseX, mouseY, 66);
    }

    private void drawChest(GuiGraphics context, int mouseX, int mouseY) {
        context.drawCenteredString(font, Component.translatable("customloottables.preview.chest"),
                width / 2, 58, 0xFFFFCC55);
        int startX = width / 2 - 90;
        int startY = 76;
        for (int slot = 0; slot < 27; slot++) {
            int x = startX + (slot % 9) * 20;
            int y = startY + (slot / 9) * 20;
            CustomLootTableSprites.draw(context, CustomLootTableSprites.SLOT, x, y, 20, 20);
            if (!rolled.get(slot).isEmpty()) drawStack(context, rolled.get(slot), x + 2, y + 2, mouseX, mouseY);
        }
        drawPossibleDrops(context, mouseX, mouseY, startY + 72);
    }

    private void drawPossibleDrops(GuiGraphics context, int mouseX, int mouseY, int y) {
        List<ItemStack> possible = possibleDrops();
        context.drawCenteredString(font,
                Component.translatable("customloottables.preview.possible_drops", possible.size()), width / 2, y,
                0xFF55CCFF);
        int columns = Math.max(1, Math.min(12, (width - 48) / 22));
        int shown = Math.min(possible.size(), columns * 4);
        int startX = width / 2 - Math.min(columns, Math.max(1, shown)) * 11;
        for (int i = 0; i < shown; i++) {
            int x = startX + (i % columns) * 22;
            int slotY = y + 14 + (i / columns) * 22;
            CustomLootTableSprites.draw(context, CustomLootTableSprites.SLOT, x, slotY, 20, 20);
            ItemStack stack = possible.get(i);
            if (!stack.isEmpty()) drawStack(context, stack, x + 2, slotY + 2, mouseX, mouseY);
        }
        if (possible.isEmpty()) context.drawCenteredString(font,
                Component.translatable("customloottables.preview.no_result"), width / 2, y + 20, ScreenStyle.MUTED);
    }

    private List<ItemStack> possibleDrops() {
        List<ItemStack> result = new ArrayList<>();
        PreviewSources sources = previewSources(table, originalPreview != null && originalPreview.available());
        if (sources.original()) {
            for (LootTablePreview.Entry entry : originalPreview.entries()) {
                ItemStack stack = stack(entry);
                if (!stack.isEmpty()) result.add(stack);
            }
        }
        if (sources.draft()) {
            for (LootEntryDefinition entry : table.allEntries()) {
                ItemStack stack = stack(entry);
                if (!stack.isEmpty()) result.add(stack);
            }
        }
        return result;
    }

    private void drawStack(GuiGraphics context, ItemStack stack, int x, int y, int mouseX, int mouseY) {
        context.renderItem(stack, x, y);
        if (stack.getCount() > 1) {
            // Item models are rendered on a higher layer than ordinary text on this Minecraft version.
            // Vanilla's slot overlay keeps the amount above the item, like Custom Recipe.
            context.renderItemDecorations(font, stack, x, y, Integer.toString(stack.getCount()));
        }
        if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
            context.renderTooltip(font, stack, mouseX, mouseY);
        }
    }

    private String fit(String value, int maxWidth) {
        return font.width(value) <= maxWidth ? value
                : font.plainSubstrByWidth(value, maxWidth - font.width("…")) + "…";
    }

    /** Immutable legacy execution snapshot retained for 1.20.1 integrations. */
    record PreviewPlan(boolean includeOriginal, List<LootEntryDefinition> customEntries) {
        static PreviewPlan from(LootTableDefinition table) {
            return from(table, true);
        }

        static PreviewPlan from(LootTableDefinition table, boolean originalAvailable) {
            boolean includeOriginal = originalAvailable && table.enabled && "append".equals(table.mode);
            List<LootEntryDefinition> entries = new ArrayList<>();
            if (table.enabled && !"empty".equals(table.mode)) {
                for (LootEntryDefinition entry : table.allEntries()) entries.add(entry.copy());
            }
            return new PreviewPlan(includeOriginal, Collections.unmodifiableList(entries));
        }
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}








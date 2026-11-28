package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.CustomRecipeItemBridge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

final class LootEntriesScreen extends StyledScreen {
    private static final int ROW_HEIGHT = 28;
    private final Screen parent;
    private final LootTableDefinition table;
    private int scroll;

    LootEntriesScreen(Screen parent, LootTableDefinition table) {
        super(Component.translatable("customloottables.entries.title"));
        this.parent = parent;
        this.table = table;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.back"),
                button -> onClose()).bounds(width / 2 - 104, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.entries.add"),
                button -> minecraft.setScreen(new LootEntryEditorScreen(this, table, null)))
                .bounds(width / 2 + 4, height - 28, 100, 20).build());
    }

    private int visibleRows() { return Math.max(1, (height - 70) / ROW_HEIGHT); }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredString(font, title, width / 2, 16, ScreenStyle.TEXT);
        int left = Math.max(12, width / 2 - 180);
        int right = Math.min(width - 12, width / 2 + 180);
        scroll = Math.min(scroll, Math.max(0, table.entries.size() - visibleRows()));
        for (int row = 0; row < visibleRows() && scroll + row < table.entries.size(); row++) {
            LootEntryDefinition entry = table.entries.get(scroll + row);
            int y = 38 + row * ROW_HEIGHT;
            ScreenStyle.panel(context, left, y, right, y + 24);
            var connection = minecraft.getConnection();
            ItemStack stack = CustomRecipeItemBridge.stack(entry, connection == null ? null : connection.registryAccess());
            if (!stack.isEmpty()) {
                stack.setCount(Math.max(1, entry.max_count));
                context.renderItem(stack, left + 4, y + 4);
                context.renderItemDecorations(font, stack, left + 4, y + 4);
            }
            context.drawString(font, entry.custom_item_name.isBlank() ? entry.item_id : entry.custom_item_name,
                    left + 25, y + 4, ScreenStyle.TEXT);
            context.drawString(font,
                    Component.translatable("customloottables.entries.summary", entry.weight, entry.min_count, entry.max_count),
                    left + 25, y + 14, ScreenStyle.MUTED);
            context.drawString(font, "✕", right - 16, y + 8, ScreenStyle.RED);
        }
        if (table.entries.isEmpty()) context.drawCenteredString(font,
                Component.translatable("customloottables.entries.empty"), width / 2, height / 2, ScreenStyle.MUTED);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (super.mouseClicked(event, doubled)) return true;
        int left = Math.max(12, width / 2 - 180);
        int right = Math.min(width - 12, width / 2 + 180);
        int row = ((int) mouseY - 38) / ROW_HEIGHT;
        if (mouseX < left || mouseX >= right || mouseY < 38 || row < 0 || row >= visibleRows()
                || scroll + row >= table.entries.size()) return false;
        LootEntryDefinition entry = table.entries.get(scroll + row);
        if (mouseX >= right - 28) table.entries.remove(entry);
        else minecraft.setScreen(new LootEntryEditorScreen(this, table, entry));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int max = Math.max(0, table.entries.size() - visibleRows());
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(verticalAmount)));
        return true;
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}

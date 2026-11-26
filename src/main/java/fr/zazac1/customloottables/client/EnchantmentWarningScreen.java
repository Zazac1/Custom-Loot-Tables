package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/** One-time warning shown before opening advanced enchantment controls for an unsupported item. */
final class EnchantmentWarningScreen extends ModalConfirmationScreen {
    private final LootEntryDefinition entry;

    EnchantmentWarningScreen(Screen returnScreen, LootEntryDefinition entry) {
        super(Text.translatable("customloottables.enchantments.warning_title"), returnScreen);
        this.entry = entry;
    }

    @Override
    protected void init() {
        int y = height / 2 + 24;
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.enchantments.continue"),
                        button -> client.setScreen(new EnchantmentEditorScreen(returnScreen, entry)))
                .dimensions(width / 2 - 102, y, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.cancel"),
                        button -> cancelModal())
                .dimensions(width / 2 + 4, y, 98, 20).build());
        addDrawable((context, mouseX, mouseY, delta) -> {
            CustomLootTableSprites.draw(context, CustomLootTableSprites.ACCEPT,
                    width / 2 - 99, y + 1, 18, 18);
            CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                    width / 2 + 7, y + 1, 18, 18);
        });
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderInertParent(context, delta);
        // Item models from the editor use a raised render layer. Move the whole modal above it so
        // slots, counts and custom drawables cannot bleed through the opaque warning panel.
        context.getMatrices().push();
        context.getMatrices().translate(0.0F, 0.0F, 300.0F);
        context.fill(0, 0, width, height, 0x98000000);
        int panelWidth = Math.min(390, width - 20);
        int panelHeight = 122;
        int panelX = width / 2 - panelWidth / 2;
        int panelY = height / 2 - panelHeight / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF0181B1E);
        context.drawBorder(panelX, panelY, panelWidth, panelHeight, 0xFFD08A28);
        context.drawHorizontalLine(panelX + 8, panelX + panelWidth - 9, panelY + 70, 0xFF6A4B22);
        super.render(context, mouseX, mouseY, delta);

        ItemStack stack = ClientLootStacks.fromEntry(entry);
        String itemName = stack.isEmpty() ? entry.item_id : stack.getName().getString();
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, panelY + 11, 0xFFFFAA33);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.enchantments.warning_item", itemName),
                width / 2, panelY + 31, 0xFFE0E6E3);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.enchantments.warning_override"),
                width / 2, panelY + 48, ScreenStyle.MUTED);
        context.getMatrices().pop();
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // The parent is rendered inertly before the modal overlay.
    }
}

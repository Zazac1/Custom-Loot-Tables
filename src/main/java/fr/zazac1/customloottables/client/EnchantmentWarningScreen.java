package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;

/** One-time warning shown before opening advanced enchantment controls for an unsupported item. */
final class EnchantmentWarningScreen extends ModalConfirmationScreen {
    private final LootEntryDefinition entry;

    EnchantmentWarningScreen(Screen returnScreen, LootEntryDefinition entry) {
        super(Component.translatable("customloottables.enchantments.warning_title"), returnScreen);
        this.entry = entry;
    }

    @Override
    protected void init() {
        int y = height / 2 + 24;
        addRenderableWidget(Button.builder(Component.translatable("customloottables.enchantments.continue"),
                        button -> minecraft.gui.setScreen(new EnchantmentEditorScreen(returnScreen, entry)))
                 .bounds(width / 2 - 102, y, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.cancel"),
                        button -> cancelModal())
                 .bounds(width / 2 + 4, y, 98, 20).build());
        fr.zazac1.customloottables.client.ScreenDecorations.add(this, (context, mouseX, mouseY, delta) -> {
            context.nextStratum();
            CustomLootTableSprites.draw(context, CustomLootTableSprites.ACCEPT,
                    width / 2 - 99, y + 1, 18, 18);
            CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                    width / 2 + 7, y + 1, 18, 18);
        });
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        renderInertParent(context, delta);
        // Item models from the editor use a raised render layer. Move the whole modal above it so
        // slots, counts and custom drawables cannot bleed through the opaque warning panel.
        context.nextStratum();
        context.fill(0, 0, width, height, 0x98000000);
        int panelWidth = Math.min(390, width - 20);
        int panelHeight = 122;
        int panelX = width / 2 - panelWidth / 2;
        int panelY = height / 2 - panelHeight / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF0181B1E);
        context .outline(panelX, panelY, panelWidth, panelHeight, 0xFFD08A28);
        context.horizontalLine(panelX + 8, panelX + panelWidth - 9, panelY + 70, 0xFF6A4B22);
        super.extractRenderState(context);

        ItemStack stack = ClientLootStacks.fromEntry(entry);
        String itemName = stack.isEmpty() ? entry.item_id : stack.getHoverName().getString();
        context .centeredText(font, title, width / 2, panelY + 11, 0xFFFFAA33);
        context .centeredText(font,
                Component.translatable("customloottables.enchantments.warning_item", itemName),
                width / 2, panelY + 31, 0xFFE0E6E3);
        context .centeredText(font,
                Component.translatable("customloottables.enchantments.warning_override"),
                width / 2, panelY + 48, ScreenStyle.MUTED);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        // The parent is rendered inertly before the modal overlay.
    }
}


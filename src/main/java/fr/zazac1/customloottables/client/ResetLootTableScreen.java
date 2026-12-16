package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Destructive confirmation for restoring a saved table or abandoning a new draft. */
final class ResetLootTableScreen extends ModalConfirmationScreen {
    private final boolean savedCustomization;
    private final Runnable confirm;

    ResetLootTableScreen(Screen returnScreen, boolean savedCustomization, Runnable confirm) {
        super(Component.translatable("customloottables.reset.title"), returnScreen);
        this.savedCustomization = savedCustomization;
        this.confirm = confirm;
    }

    @Override
    protected void init() {
        int y = height / 2 + 22;
        addRenderableWidget(Button.builder(Component.translatable("customloottables.editor.reset_original"),
                        button -> confirm.run())
                 .bounds(width / 2 - 102, y, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.cancel"),
                        button -> cancelModal())
                 .bounds(width / 2 + 4, y, 98, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        renderInertParent(context, delta);
        super.extractBackground(context);
        context.fill(0, 0, width, height, 0x98000000);

        int panelWidth = Math.min(360, width - 20);
        int panelHeight = 112;
        int panelX = width / 2 - panelWidth / 2;
        int panelY = height / 2 - panelHeight / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF0181B1E);
        context .outline(panelX, panelY, panelWidth, panelHeight, 0xFF9A4D4D);
        context.horizontalLine(panelX + 8, panelX + panelWidth - 9, panelY + 62, 0xFF5A3333);
        super.extractRenderState(context);

        context .centeredText(font, title, width / 2, panelY + 12, 0xFFFFAAAA);
        context .centeredText(font, Component.translatable(savedCustomization
                        ? "customloottables.reset.saved.line1" : "customloottables.reset.draft.line1"),
                width / 2, panelY + 31, 0xFFE0E6E3);
        context .centeredText(font, Component.translatable(savedCustomization
                        ? "customloottables.reset.saved.line2" : "customloottables.reset.draft.line2"),
                width / 2, panelY + 45, ScreenStyle.MUTED);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        // The edited screen is rendered before the modal blur in render().
    }

}


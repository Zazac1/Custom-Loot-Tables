package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Modal confirmation shown whenever the user tries to leave with unsaved edits. */
final class SaveChangesScreen extends ModalConfirmationScreen {
    private final Runnable save;
    private final Runnable discard;

    SaveChangesScreen(Screen returnScreen, Runnable save, Runnable discard) {
        super(Component.translatable("customloottables.save_changes.title"), returnScreen);
        this.save = save;
        this.discard = discard;
    }

    @Override
    protected void init() {
        int y = height / 2 + 16;
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.save"),
                button -> save.run()) .bounds(width / 2 - 102, y, 64, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.discard"),
                button -> discard.run()) .bounds(width / 2 - 32, y, 64, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.cancel"),
                button -> cancelModal()) .bounds(width / 2 + 38, y, 64, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        renderInertParent(context, delta);
        context.nextStratum();
        context.fill(0, 0, width, height, 0x98000000);

        int panelWidth = 250;
        int panelHeight = 92;
        int panelX = width / 2 - panelWidth / 2;
        int panelY = height / 2 - panelHeight / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xFF181B1E);
        drawBorder(context, panelX, panelY, panelWidth, panelHeight, 0xFF6E7678);
        context.horizontalLine(panelX + 8, panelX + panelWidth - 9, panelY + 52, 0xFF3E4749);
        super.extractRenderState(context);

        context.centeredText(font, title, width / 2, panelY + 12, 0xFFFFFFFF);
        context.centeredText(font, Component.translatable("customloottables.save_changes.line1"),
                width / 2, panelY + 28, 0xFFE0E6E3);
        context.centeredText(font, Component.translatable("customloottables.save_changes.line2"),
                width / 2, panelY + 40, 0xFFB8C7C1);
    }

    /** The blur is applied manually after the underlying menu has been rendered. */
    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        // The parent supplies the background before the modal overlay.
    }

    private void drawBorder(GuiGraphicsExtractor context, int x, int y, int width, int height, int color) {
        context.horizontalLine(x, x + width - 1, y, color);
        context.horizontalLine(x, x + width - 1, y + height - 1, color);
        context.verticalLine(x, y, y + height - 1, color);
        context.verticalLine(x + width - 1, y, y + height - 1, color);
    }

}

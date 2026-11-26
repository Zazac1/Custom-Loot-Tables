package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Modal confirmation shown whenever the user tries to leave with unsaved edits. */
final class SaveChangesScreen extends ModalConfirmationScreen {
    private final Runnable save;
    private final Runnable discard;

    SaveChangesScreen(Screen returnScreen, Runnable save, Runnable discard) {
        super(Text.translatable("customloottables.save_changes.title"), returnScreen);
        this.save = save;
        this.discard = discard;
    }

    @Override
    protected void init() {
        int y = height / 2 + 16;
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.save"),
                button -> save.run()).dimensions(width / 2 - 102, y, 64, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.discard"),
                button -> discard.run()).dimensions(width / 2 - 32, y, 64, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.cancel"),
                button -> cancelModal()).dimensions(width / 2 + 38, y, 64, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Draw the edited screen first, then blur it. Rendering the underlying
        // screen after Minecraft's automatic blur made its text bleed through
        // the confirmation panel.
        renderInertParent(context, delta);
        super.renderBackground(context, mouseX, mouseY, delta);
        context.fill(0, 0, width, height, 0x98000000);

        int panelWidth = 250;
        int panelHeight = 92;
        int panelX = width / 2 - panelWidth / 2;
        int panelY = height / 2 - panelHeight / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF0181B1E);
        drawBorder(context, panelX, panelY, panelWidth, panelHeight, 0xFF6E7678);
        context.drawHorizontalLine(panelX + 8, panelX + panelWidth - 9, panelY + 52, 0xFF3E4749);
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, panelY + 12, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.save_changes.line1"), width / 2, panelY + 28, 0xFFE0E6E3);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.save_changes.line2"), width / 2, panelY + 40, 0xFFB8C7C1);
    }

    /** The blur is applied manually after the underlying menu has been rendered. */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Intentionally empty: see render().
    }

    private void drawBorder(DrawContext context, int x, int y, int width, int height, int color) {
        context.drawHorizontalLine(x, x + width - 1, y, color);
        context.drawHorizontalLine(x, x + width - 1, y + height - 1, color);
        context.drawVerticalLine(x, y, y + height - 1, color);
        context.drawVerticalLine(x + width - 1, y, y + height - 1, color);
    }

}

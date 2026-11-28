package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;

/** Modal confirmation shown whenever the user tries to leave with unsaved edits. */
final class SaveChangesScreen extends InertParentModalScreen {
    private final Screen returnScreen;
    private final Runnable save;
    private final Runnable discard;

    SaveChangesScreen(Screen returnScreen, Runnable save, Runnable discard) {
        super(new net.minecraft.util.text.TranslationTextComponent("customloottables.save_changes.title"), returnScreen);
        this.returnScreen = returnScreen;
        this.save = save;
        this.discard = discard;
    }

    @Override
    protected void init() {
        int y = height / 2 + 16;
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.save"),
                button -> save.run()).bounds(width / 2 - 102, y, 64, 20).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.discard"),
                button -> discard.run()).bounds(width / 2 - 32, y, 64, 20).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.cancel"),
                button -> minecraft.setScreen(returnScreen)).bounds(width / 2 + 38, y, 64, 20).build());
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderInertParent(context, delta);

        context.fill(0, 0, width, height, 0x98000000);

        int panelWidth = 250;
        int panelHeight = 92;
        int panelX = width / 2 - panelWidth / 2;
        int panelY = height / 2 - panelHeight / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xFF181B1E);
        drawBorder(context, panelX, panelY, panelWidth, panelHeight, 0xFF6E7678);
        context.hLine(panelX + 8, panelX + panelWidth - 9, panelY + 52, 0xFF3E4749);
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredString(font, title, width / 2, panelY + 12, 0xFFFFFFFF);
        context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.save_changes.line1"),
                width / 2, panelY + 28, 0xFFE0E6E3);
        context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.save_changes.line2"),
                width / 2, panelY + 40, 0xFFB8C7C1);
    }

    /** The blur is applied manually after the underlying menu has been rendered. */
    @Override
    public void renderBackground(GuiGraphics context) {
        // The parent supplies the background before the modal overlay.
    }

    @Override protected void cancelModal() { minecraft.setScreen(returnScreen); }

    private void drawBorder(GuiGraphics context, int x, int y, int width, int height, int color) {
        context.hLine(x, x + width - 1, y, color);
        context.hLine(x, x + width - 1, y + height - 1, color);
        context.vLine(x, y, y + height - 1, color);
        context.vLine(x + width - 1, y, y + height - 1, color);
    }

}

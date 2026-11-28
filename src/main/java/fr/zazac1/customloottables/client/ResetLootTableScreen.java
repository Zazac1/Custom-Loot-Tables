package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;

/** Destructive confirmation before discarding a draft or restoring a saved table. */
final class ResetLootTableScreen extends InertParentModalScreen {
    private final Screen editor;
    private final boolean savedCustomization;
    private final Runnable reset;

    ResetLootTableScreen(Screen editor, boolean savedCustomization, Runnable reset) {
        super(new net.minecraft.util.text.TranslationTextComponent("customloottables.reset_table.title"), editor);
        this.editor = editor;
        this.savedCustomization = savedCustomization;
        this.reset = reset;
    }

    @Override
    protected void init() {
        int y = height / 2 + 24;
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.preview.restore"),
                button -> reset.run()).bounds(width / 2 - 82, y, 76, 20).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.cancel"),
                button -> minecraft.setScreen(editor)).bounds(width / 2 + 6, y, 76, 20).build());
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderInertParent(context, delta);
        super.renderBackground(context);
        context.fill(0, 0, width, height, 0x98000000);

        int panelWidth = Math.min(360, width - 20);
        int panelHeight = 116;
        int panelX = width / 2 - panelWidth / 2;
        int panelY = height / 2 - panelHeight / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF0181B1E);
        context.renderOutline(panelX, panelY, panelWidth, panelHeight, 0xFFB75B55);
        context.hLine(panelX + 8, panelX + panelWidth - 9, panelY + 64, 0xFF5C3330);
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredString(font, title, width / 2, panelY + 12, 0xFFFFD7D2);
        context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent(savedCustomization
                        ? "customloottables.reset_table.saved" : "customloottables.reset_table.draft"),
                width / 2, panelY + 32, 0xFFFFFFFF);
        context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.reset_table.confirm"),
                width / 2, panelY + 47, ScreenStyle.MUTED);
    }

    @Override
    public void renderBackground(GuiGraphics context) {
        // The editor is rendered first, then blurred in render().
    }

    @Override protected void cancelModal() { minecraft.setScreen(editor); }
}

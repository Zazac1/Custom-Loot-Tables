package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.LegacyScreen;
import fr.zazac1.customloottables.client.compat.Button;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;

/** Confirmation for the non-destructive bulk import into one selected world. */
final class ImportGlobalLootLibraryScreen extends LegacyScreen {
    private final ConfigScreen config;
    private final LootTablesScreen returnTo;
    private final int tableCount;

    ImportGlobalLootLibraryScreen(ConfigScreen config, LootTablesScreen returnTo, int tableCount) {
        super(new net.minecraft.util.text.TranslationTextComponent("customloottables.library.import.title"));
        this.config = config;
        this.returnTo = returnTo;
        this.tableCount = tableCount;
    }

    @Override
    protected void init() {
        int y = height / 2 + 22;
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.library.add"), button -> apply())
                .bounds(width / 2 - 82, y, 76, 20).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.cancel"),
                        button -> minecraft.setScreen(returnTo))
                .bounds(width / 2 + 6, y, 76, 20).build());
    }

    private void apply() {
        config.importAllFromGlobal();
        minecraft.setScreen(new LootTablesScreen(config));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(returnTo);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        returnTo.render(context, mouseX, mouseY, delta);
        context.fill(0, 0, width, height, 0x98000000);

        int panelWidth = Math.min(340, width - 20);
        int panelHeight = 112;
        int panelX = width / 2 - panelWidth / 2;
        int panelY = height / 2 - panelHeight / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF0181B1E);
        context.renderOutline(panelX, panelY, panelWidth, panelHeight, 0xFF6E7678);
        context.hLine(panelX + 8, panelX + panelWidth - 9, panelY + 62, 0xFF3E4749);
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredString(font, title, width / 2, panelY + 12, 0xFFFFFFFF);
        context.drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.library.import.confirm", tableCount,
                        config.targetDisplayName()), width / 2, panelY + 31, 0xFFE0E6E3);
        context.drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.library.import.safe"),
                width / 2, panelY + 45, ScreenStyle.MUTED);
    }

    @Override public boolean isPauseScreen() { return true; }
}

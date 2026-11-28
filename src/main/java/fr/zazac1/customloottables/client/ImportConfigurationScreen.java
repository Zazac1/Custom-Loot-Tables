package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.ModConfig;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import net.minecraft.util.text.ITextComponent;

/** Confirms replacement of the editor draft by a complete backup. */
final class ImportConfigurationScreen extends ModalConfirmationScreen {
    private final ConfigScreen editor;
    private final ModConfig imported;

    ImportConfigurationScreen(ConfigScreen editor, ModConfig imported) {
        super(new net.minecraft.util.text.TranslationTextComponent("customloottables.import_confirm.title"), editor);
        this.editor = editor;
        this.imported = imported;
    }

    @Override
    protected void init() {
        int y = height / 2 + 35;
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.import_confirm.import"),
                        button -> editor.confirmImportedConfiguration(imported))
                .bounds(width / 2 - 102, y, 98, 20).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.cancel"),
                        button -> cancelModal())
                .bounds(width / 2 + 4, y, 98, 20).build());
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderInertParent(context, delta);

        context.fill(0, 0, width, height, 0x98000000);

        int panelWidth = Math.min(390, width - 20);
        int panelHeight = 138;
        int panelX = (width - panelWidth) / 2;
        int panelY = (height - panelHeight) / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xFF181B1E);
        context.fill(panelX, panelY, panelX + panelWidth, panelY + 1, 0xFFB08A45);
        context.fill(panelX, panelY + panelHeight - 1, panelX + panelWidth, panelY + panelHeight, 0xFFB08A45);
        context.fill(panelX, panelY, panelX + 1, panelY + panelHeight, 0xFFB08A45);
        context.fill(panelX + panelWidth - 1, panelY, panelX + panelWidth, panelY + panelHeight, 0xFFB08A45);
        context.hLine(panelX + 8, panelX + panelWidth - 9, panelY + 91, 0xFF5A4B32);
        super.render(context, mouseX, mouseY, delta);

        int tableCount = imported.global_config.loot_tables.size()
                + imported.world_configs.values().stream().mapToInt(target -> target.loot_tables.size()).sum();
        context.drawCenteredString(font, title, width / 2, panelY + 12, 0xFFFFD27A);
        context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.import_confirm.tables", tableCount),
                width / 2, panelY + 34, 0xFFE0E6E3);
        context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.import_confirm.worlds",
                imported.world_configs.size()), width / 2, panelY + 49, 0xFFE0E6E3);
        context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.import_confirm.warning"),
                width / 2, panelY + 67, 0xFFFFAAAA);
        context.drawCenteredString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.import_confirm.staged"),
                width / 2, panelY + 80, ScreenStyle.MUTED);
    }

    @Override
    public void renderBackground(GuiGraphics context) {
        // The parent supplies the background before the modal overlay.
    }

    @Override
    protected void cancelModal() { minecraft.setScreen(editor); }
}

package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.ModConfig;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Confirmation shown after a complete backup has been validated but before it replaces the draft. */
final class ImportConfigurationScreen extends ModalConfirmationScreen {
    private final ConfigScreen returnTo;
    private final ModConfig imported;
    private final int tableCount;
    private final int worldCount;

    ImportConfigurationScreen(ConfigScreen returnTo, ModConfig imported) {
        super(Text.translatable("customloottables.import_confirm.title"), returnTo);
        this.returnTo = returnTo;
        this.imported = imported;
        this.tableCount = imported.global_config.loot_tables.size()
                + imported.world_configs.values().stream().mapToInt(target -> target.loot_tables.size()).sum();
        this.worldCount = imported.world_configs.size();
    }

    @Override
    protected void init() {
        int y = height / 2 + 35;
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.import_confirm.import"),
                        button -> returnTo.confirmImportedConfiguration(imported))
                .dimensions(width / 2 - 102, y, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.cancel"),
                        button -> cancelModal())
                .dimensions(width / 2 + 4, y, 98, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderInertParent(context, delta);
        super.renderBackground(context, mouseX, mouseY, delta);
        context.fill(0, 0, width, height, 0x98000000);

        int panelWidth = Math.min(390, width - 20);
        int panelHeight = 138;
        int panelX = width / 2 - panelWidth / 2;
        int panelY = height / 2 - panelHeight / 2;
        context.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xF0181B1E);
        context.drawBorder(panelX, panelY, panelWidth, panelHeight, 0xFFB08A45);
        context.drawHorizontalLine(panelX + 8, panelX + panelWidth - 9, panelY + 91, 0xFF5A4B32);
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, panelY + 12, 0xFFFFD27A);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.import_confirm.tables", tableCount),
                width / 2, panelY + 34, 0xFFE0E6E3);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.import_confirm.worlds", worldCount),
                width / 2, panelY + 49, 0xFFE0E6E3);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.import_confirm.warning"),
                width / 2, panelY + 67, 0xFFFFAAAA);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.import_confirm.staged"),
                width / 2, panelY + 80, ScreenStyle.MUTED);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // The parent is rendered before the modal blur in render().
    }
}

package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** First export step: lossless CLT exchange file or portable vanilla datapack. */
final class ExportFormatScreen extends StyledScreen {
    private final ConfigScreen parent;

    ExportFormatScreen(ConfigScreen parent) {
        super(Text.translatable("customloottables.export.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int width = Math.min(360, this.width - 32);
        int x = this.width / 2 - width / 2;
        int y = Math.max(54, this.height / 2 - 55);
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.export.share"),
                button -> {
                    client.setScreen(parent);
                    parent.exportShareFile();
                }).dimensions(x, y, width, 28).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.export.datapack"),
                button -> client.setScreen(new DatapackExportScreen(parent)))
                .dimensions(x, y + 38, width, 28).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.back"), button -> close())
                .dimensions(this.width / 2 - 75, this.height - 28, 150, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 20, ScreenStyle.TEXT);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.export.subtitle", parent.targetDisplayName()),
                width / 2, 35, ScreenStyle.MUTED);
    }

    @Override public void close() { client.setScreen(parent); }
}

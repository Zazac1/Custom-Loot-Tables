package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.DatapackExportService;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.io.IOException;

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
                button -> exportShareFile()).dimensions(x, y, width, 28).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.export.datapack"),
                button -> client.setScreen(new DatapackExportScreen(parent)))
                .dimensions(x, y + 38, width, 28).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.back"), button -> close())
                .dimensions(this.width / 2 - 75, this.height - 28, 150, 20).build());
    }

    private void exportShareFile() {
        String target = parent.isGlobalTarget() ? "Global-Library" : parent.targetDisplayName();
        String filename = DatapackExportService.safeFileName(target) + "-custom-loot-tables.json";
        WindowsFileDialogs.saveJson(filename, path -> {
            try {
                ConfigLoader.exportTo(parent.config(), path);
                message(Text.translatable("customloottables.chat.exported"));
                client.setScreen(parent);
            } catch (IOException error) { message(Text.literal("[Custom Loot Tables] " + safeMessage(error))); }
        }, detail -> message(Text.literal("[Custom Loot Tables] " + detail)));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 20, ScreenStyle.TEXT);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("customloottables.export.subtitle", parent.targetDisplayName()),
                width / 2, 35, ScreenStyle.MUTED);
    }

    private void message(Text text) { if (client.player != null) client.player.sendMessage(text, false); }
    private static String safeMessage(Throwable error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }

    @Override public void close() { client.setScreen(parent); }
}

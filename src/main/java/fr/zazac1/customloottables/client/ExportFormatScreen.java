package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import net.minecraft.util.text.ITextComponent;

/** First export step: lossless CLT exchange file or portable vanilla datapack. */
final class ExportFormatScreen extends StyledScreen {
    private final ConfigScreen parent;

    ExportFormatScreen(ConfigScreen parent) {
        super(new net.minecraft.util.text.TranslationTextComponent("customloottables.export.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(360, width - 32);
        int x = width / 2 - buttonWidth / 2;
        int y = Math.max(54, height / 2 - 55);
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.export.share"), button -> {
            minecraft.setScreen(parent);
            parent.exportShareFile();
        }).bounds(x, y, buttonWidth, 28).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.export.datapack"),
                button -> minecraft.setScreen(new DatapackExportScreen(parent)))
                .bounds(x, y + 38, buttonWidth, 28).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("gui.back"), button -> onClose())
                .bounds(width / 2 - 75, height - 28, 150, 20).build());
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredString(font, title, width / 2, 20, ScreenStyle.TEXT);
        context.drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.export.subtitle", parent.targetDisplayName()),
                width / 2, 35, ScreenStyle.MUTED);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}

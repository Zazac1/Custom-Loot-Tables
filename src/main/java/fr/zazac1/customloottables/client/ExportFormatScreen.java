package fr.zazac1.customloottables.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** First export step: lossless CLT exchange file or portable vanilla datapack. */
@Environment(EnvType.CLIENT)
final class ExportFormatScreen extends StyledScreen {
    private final ConfigScreen parent;

    ExportFormatScreen(ConfigScreen parent) {
        super(Component.translatable("customloottables.export.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(360, width - 32);
        int x = width / 2 - buttonWidth / 2;
        int y = Math.max(54, height / 2 - 55);
        addRenderableWidget(Button.builder(Component.translatable("customloottables.export.share"), button -> {
            minecraft.gui.setScreen(parent);
            parent.exportShareFile();
        }).bounds(x, y, buttonWidth, 28).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.export.datapack"),
                button -> minecraft.gui.setScreen(new DatapackExportScreen(parent)))
                .bounds(x, y + 38, buttonWidth, 28).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
                .bounds(width / 2 - 75, height - 28, 150, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        super.extractRenderState(context);
        context.centeredText(font, title, width / 2, 20, ScreenStyle.TEXT);
        context.centeredText(font,
                Component.translatable("customloottables.export.subtitle", parent.targetDisplayName()),
                width / 2, 35, ScreenStyle.MUTED);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}

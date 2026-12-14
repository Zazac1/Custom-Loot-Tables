package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.DatapackExportService;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.io.IOException;
import java.util.List;

/** Datapack metadata, compatibility report and final ZIP export. */
final class DatapackExportScreen extends StyledScreen {
    private final ConfigScreen parent;
    private DatapackExportService.VersionProfile profile = DatapackExportService.clientProfile();
    private DatapackExportService.Analysis analysis;
    private TextFieldWidget nameField;
    private TextFieldWidget descriptionField;
    private ButtonWidget versionButton;
    private ButtonWidget exportButton;
    private int reportScroll;
    private boolean draggingReportScrollbar;
    private String packName;
    private String packDescription = "Loot tables exported with Custom Loot Tables";

    DatapackExportScreen(ConfigScreen parent) {
        super(Text.translatable("customloottables.datapack.title"));
        this.parent = parent;
        this.packName = DatapackExportService.safeFileName(parent.targetDisplayName()) + " Loot Tables";
        refreshAnalysis();
    }

    @Override
    protected void init() {
        draggingReportScrollbar = false;
        int panelWidth = Math.min(620, width - 28);
        int left = width / 2 - panelWidth / 2;
        int fieldX = left + 130;
        int fieldWidth = panelWidth - 142;
        nameField = new TextFieldWidget(textRenderer, fieldX, 42, fieldWidth, 20,
                Text.translatable("customloottables.datapack.name"));
        nameField.setMaxLength(80);
        nameField.setText(packName);
        nameField.setChangedListener(value -> packName = value);
        addDrawableChild(nameField);
        descriptionField = new TextFieldWidget(textRenderer, fieldX, 68, fieldWidth, 20,
                Text.translatable("customloottables.datapack.description"));
        descriptionField.setMaxLength(160);
        descriptionField.setText(packDescription);
        descriptionField.setChangedListener(value -> packDescription = value);
        addDrawableChild(descriptionField);

        int half = (panelWidth - 6) / 2;
        versionButton = addDrawableChild(ButtonWidget.builder(versionLabel(), button -> cycleVersion())
                .tooltip(Tooltip.of(Text.translatable("customloottables.datapack.version_help")))
                .dimensions(left, 96, half, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.datapack.use_client_version"),
                button -> {
                    profile = DatapackExportService.clientProfile();
                    refreshAnalysis();
                    versionButton.setMessage(versionLabel());
                    exportButton.active = analysis.exportableCount() > 0;
                }).dimensions(left + half + 6, 96, half, 20).build());

        exportButton = addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.datapack.export_zip"),
                button -> export()).dimensions(width / 2 + 4, height - 28, 150, 20).build());
        exportButton.active = analysis.exportableCount() > 0;
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.back"), button -> close())
                .dimensions(width / 2 - 154, height - 28, 150, 20).build());
    }

    private void cycleVersion() {
        List<DatapackExportService.VersionProfile> profiles = DatapackExportService.profiles();
        int next = (profiles.indexOf(profile) + 1) % profiles.size();
        profile = profiles.get(next);
        reportScroll = 0;
        refreshAnalysis();
        versionButton.setMessage(versionLabel());
        exportButton.active = analysis.exportableCount() > 0;
    }

    private Text versionLabel() {
        return Text.translatable("customloottables.datapack.version", profile.minecraftVersion());
    }

    private void refreshAnalysis() {
        analysis = DatapackExportService.analyze(parent.tables(), profile);
        reportScroll = Math.min(reportScroll, maxReportScroll());
    }

    private void export() {
        String base = DatapackExportService.safeFileName(packName);
        WindowsFileDialogs.saveZip(base + ".zip", path -> {
            try {
                refreshAnalysis();
                DatapackExportService.exportZip(analysis, path, packName, packDescription);
                message(Text.translatable("customloottables.datapack.exported",
                        analysis.exportableCount(), analysis.ignoredCount()));
                client.setScreen(parent);
            } catch (IOException error) { message(Text.literal("[Custom Loot Tables] " + safeMessage(error))); }
        }, detail -> message(Text.literal("[Custom Loot Tables] " + detail)));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int panelWidth = Math.min(620, width - 28);
        int left = width / 2 - panelWidth / 2;
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 16, ScreenStyle.TEXT);
        context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.datapack.name"),
                left, 48, ScreenStyle.MUTED);
        context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.datapack.description"),
                left, 74, ScreenStyle.MUTED);

        int reportTop = 124;
        int reportBottom = height - 36;
        ScreenStyle.panel(context, left, reportTop, left + panelWidth, reportBottom);
        context.drawTextWithShadow(textRenderer,
                Text.translatable("customloottables.datapack.summary", analysis.exportableCount(), analysis.ignoredCount()),
                left + 8, reportTop + 8, analysis.ignoredCount() == 0 ? ScreenStyle.GREEN : 0xFFFFCC55);
        context.drawTextWithShadow(textRenderer,
                Text.translatable("customloottables.datapack.folder", profile.lootDirectory()),
                left + 8, reportTop + 21, ScreenStyle.MUTED);

        List<DatapackExportService.TableResult> ignored = analysis.ignored();
        int visible = visibleReportRows();
        int end = Math.min(ignored.size(), reportScroll + visible);
        int y = reportTop + 39;
        DatapackExportService.TableResult hoveredResult = null;
        if (ignored.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer,
                    Text.translatable("customloottables.datapack.all_compatible"), width / 2, y + 8, ScreenStyle.GREEN);
        } else for (int index = reportScroll; index < end; index++) {
            DatapackExportService.TableResult result = ignored.get(index);
            String reason = result.reasons().isEmpty() ? "" : result.reasons().getFirst();
            context.drawTextWithShadow(textRenderer, ellipsize(result.tableId(), panelWidth - 24),
                    left + 8, y, ScreenStyle.RED);
            context.drawTextWithShadow(textRenderer, ellipsize(reason, panelWidth - 24),
                    left + 8, y + 11, ScreenStyle.MUTED);
            if (mouseX >= left + 4 && mouseX < left + panelWidth - 4
                    && mouseY >= y - 2 && mouseY < y + 24) hoveredResult = result;
            y += 27;
        }
        RecipeStyleScrollBar.draw(context, reportScrollbarX(), reportScrollbarY(),
                reportScrollbarHeight(), reportScroll, maxReportScroll(), draggingReportScrollbar);
        if (hoveredResult != null) {
            List<Text> details = new java.util.ArrayList<>();
            details.add(Text.literal(hoveredResult.tableId()));
            hoveredResult.reasons().forEach(reason -> details.add(Text.literal(reason)));
            drawWrappedTooltip(context, details, mouseX, mouseY);
        }
    }

    private int reportScrollbarX() {
        int panelWidth = Math.min(620, width - 28);
        return width / 2 - panelWidth / 2 + panelWidth - RecipeStyleScrollBar.THUMB_WIDTH;
    }
    private int reportScrollbarY() { return 124 + 36; }
    private int reportScrollbarHeight() { return Math.max(16, height - 36 - 124 - 39); }

    private int visibleReportRows() { return Math.max(1, (height - 36 - (124 + 39)) / 27); }
    private int maxReportScroll() { return Math.max(0, analysis.ignored().size() - visibleReportRows()); }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            draggingReportScrollbar = false;
            setDragging(false);
            if (RecipeStyleScrollBar.hit(mouseX, mouseY, reportScrollbarX(), reportScrollbarY(),
                    reportScrollbarHeight(), maxReportScroll())) {
                draggingReportScrollbar = true;
                setFocused(null);
                setDragging(true);
                reportScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, reportScrollbarY(),
                        reportScrollbarHeight(), maxReportScroll());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingReportScrollbar) {
            if (button != 0) return false;
            reportScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, reportScrollbarY(),
                    reportScrollbarHeight(), maxReportScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button != 0 && draggingReportScrollbar) return false;
        if (button != 0) return super.mouseReleased(mouseX, mouseY, button);
        boolean captured = draggingReportScrollbar;
        draggingReportScrollbar = false;
        boolean released = super.mouseReleased(mouseX, mouseY, button);
        return captured || released;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int direction = -(int) Math.signum(verticalAmount);
        reportScroll = Math.max(0, Math.min(maxReportScroll(), reportScroll + direction));
        return true;
    }

    private String ellipsize(String value, int maxWidth) {
        if (textRenderer.getWidth(value) <= maxWidth) return value;
        String suffix = "â€¦";
        return textRenderer.trimToWidth(value, Math.max(0, maxWidth - textRenderer.getWidth(suffix))) + suffix;
    }

    private void message(Text text) { if (client.player != null) client.player.sendMessage(text, false); }
    private static String safeMessage(Throwable error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }

    @Override public void close() { client.setScreen(new ExportFormatScreen(parent)); }
}

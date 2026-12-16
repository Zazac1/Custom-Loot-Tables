package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.DatapackExportService;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Datapack metadata, compatibility report and final ZIP export. */
@Environment(EnvType.CLIENT)
final class DatapackExportScreen extends StyledScreen {
    private final ConfigScreen parent;
    private DatapackExportService.VersionProfile profile = DatapackExportService.clientProfile();
    private DatapackExportService.Analysis analysis;
    private EditBox nameField;
    private EditBox descriptionField;
    private Button versionButton;
    private Button exportButton;
    private int reportScroll;
    private boolean draggingReportScrollbar;
    private String packName;
    private String packDescription = "Loot tables exported with Custom Loot Tables";

    DatapackExportScreen(ConfigScreen parent) {
        super(Component.translatable("customloottables.datapack.title"));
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

        nameField = addRenderableWidget(new EditBox(font, fieldX, 42, fieldWidth, 20,
                Component.translatable("customloottables.datapack.name")));
        nameField.setMaxLength(80);
        nameField.setValue(packName);
        nameField.setResponder(value -> packName = value);

        descriptionField = addRenderableWidget(new EditBox(font, fieldX, 68, fieldWidth, 20,
                Component.translatable("customloottables.datapack.description")));
        descriptionField.setMaxLength(160);
        descriptionField.setValue(packDescription);
        descriptionField.setResponder(value -> packDescription = value);

        int half = (panelWidth - 6) / 2;
        versionButton = addRenderableWidget(Button.builder(versionLabel(), button -> cycleVersion())
                .tooltip(Tooltip.create(Component.translatable("customloottables.datapack.version_help")))
                .bounds(left, 96, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.datapack.use_client_version"),
                button -> {
                    profile = DatapackExportService.clientProfile();
                    refreshAnalysis();
                    versionButton.setMessage(versionLabel());
                    exportButton.active = analysis.exportableCount() > 0;
                }).bounds(left + half + 6, 96, half, 20).build());

        exportButton = addRenderableWidget(Button.builder(
                Component.translatable("customloottables.datapack.export_zip"), button -> export())
                .bounds(width / 2 + 4, height - 28, 150, 20).build());
        exportButton.active = analysis.exportableCount() > 0;
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
                .bounds(width / 2 - 154, height - 28, 150, 20).build());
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

    private Component versionLabel() {
        return Component.translatable("customloottables.datapack.version", profile.minecraftVersion());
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
                message(Component.translatable("customloottables.datapack.exported",
                        analysis.exportableCount(), analysis.ignoredCount()));
                minecraft.gui.setScreen(parent);
            } catch (IOException error) {
                message(Component.literal("[Custom Loot Tables] " + safeMessage(error)));
            }
        }, detail -> message(Component.literal("[Custom Loot Tables] " + detail)));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        super.extractRenderState(context);
        int panelWidth = Math.min(620, width - 28);
        int left = width / 2 - panelWidth / 2;
        context.centeredText(font, title, width / 2, 16, ScreenStyle.TEXT);
        context.text(font, Component.translatable("customloottables.datapack.name"),
                left, 48, ScreenStyle.MUTED, false);
        context.text(font, Component.translatable("customloottables.datapack.description"),
                left, 74, ScreenStyle.MUTED, false);

        int reportTop = 124;
        int reportBottom = height - 36;
        ScreenStyle.panel(context, left, reportTop, left + panelWidth, reportBottom);
        context.text(font, Component.translatable("customloottables.datapack.summary",
                        analysis.exportableCount(), analysis.ignoredCount()), left + 8, reportTop + 8,
                analysis.ignoredCount() == 0 ? ScreenStyle.GREEN : 0xFFFFCC55, false);
        context.text(font, Component.translatable("customloottables.datapack.folder", profile.lootDirectory()),
                left + 8, reportTop + 21, ScreenStyle.MUTED, false);

        List<DatapackExportService.TableResult> ignored = analysis.ignored();
        int end = Math.min(ignored.size(), reportScroll + visibleReportRows());
        int y = reportTop + 39;
        DatapackExportService.TableResult hovered = null;
        if (ignored.isEmpty()) {
            context.centeredText(font, Component.translatable("customloottables.datapack.all_compatible"),
                    width / 2, y + 8, ScreenStyle.GREEN);
        } else for (int index = reportScroll; index < end; index++) {
            DatapackExportService.TableResult result = ignored.get(index);
            String reason = result.reasons().isEmpty() ? "" : result.reasons().getFirst();
            context.text(font, ellipsize(result.tableId(), panelWidth - 24), left + 8, y,
                    ScreenStyle.RED, false);
            context.text(font, ellipsize(reason, panelWidth - 24), left + 8, y + 11,
                    ScreenStyle.MUTED, false);
            if (mouseX >= left + 4 && mouseX < left + panelWidth - 4
                    && mouseY >= y - 2 && mouseY < y + 24) hovered = result;
            y += 27;
        }
        RecipeStyleScrollBar.draw(context, reportScrollbarX(), reportScrollbarY(),
                reportScrollbarHeight(), reportScroll, maxReportScroll(), draggingReportScrollbar);
        if (hovered != null) {
            List<Component> details = new ArrayList<>();
            details.add(Component.literal(hovered.tableId()));
            hovered.reasons().forEach(reason -> details.add(Component.literal(reason)));
            drawWrappedTooltip(context, details, mouseX, mouseY);
        }
    }

    private int reportScrollbarX() {
        int panelWidth = Math.min(620, width - 28);
        return width / 2 - panelWidth / 2 + panelWidth - RecipeStyleScrollBar.THUMB_WIDTH;
    }
    private int reportScrollbarY() { return 124 + 36; }
    private int reportScrollbarHeight() { return Math.max(16, height - 36 - 124 - 39); }

    private int visibleReportRows() {
        return Math.max(1, (height - 36 - (124 + 39)) / 27);
    }

    private int maxReportScroll() {
        return Math.max(0, analysis.ignored().size() - visibleReportRows());
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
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
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double deltaX, double deltaY) {
        double mouseY = event.y();
        int button = event.button();
        if (draggingReportScrollbar) {
            if (button != 0) return false;
            reportScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, reportScrollbarY(),
                    reportScrollbarHeight(), maxReportScroll());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        int button = event.button();
        if (button != 0 && draggingReportScrollbar) return false;
        if (button != 0) return super.mouseReleased(event);
        boolean captured = draggingReportScrollbar;
        draggingReportScrollbar = false;
        boolean released = super.mouseReleased(event);
        return captured || released;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        reportScroll = Math.max(0, Math.min(maxReportScroll(),
                reportScroll - (int) Math.signum(verticalAmount)));
        return true;
    }

    private String ellipsize(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("â€¦"))) + "â€¦";
    }

    private void message(Component text) {
        if (minecraft.player != null) minecraft.player.sendSystemMessage(text);
    }

    private static String safeMessage(Throwable error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(new ExportFormatScreen(parent));
    }
}


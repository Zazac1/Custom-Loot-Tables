package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.DatapackExportService;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import java.io.IOException;
import java.util.List;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;

/** Datapack metadata, compatibility report and final ZIP export. */
final class DatapackExportScreen extends StyledScreen {
    private final ConfigScreen parent;
    private DatapackExportService.VersionProfile profile = DatapackExportService.clientProfile();
    private DatapackExportService.Analysis analysis;
    private EditBox nameField;
    private EditBox descriptionField;
    private Button versionButton;
    private Button exportButton;
    private int reportScroll;
    private String packName;
    private String packDescription = "Loot tables exported with Custom Loot Tables";

    DatapackExportScreen(ConfigScreen parent) {
        super(new TranslationTextComponent("customloottables.datapack.title"));
        this.parent = parent;
        this.packName = DatapackExportService.safeFileName(parent.targetDisplayName()) + " Loot Tables";
        refreshAnalysis();
    }
    @Override protected void init() {
        int panelWidth = Math.min(620, width - 28), left = width / 2 - panelWidth / 2;
        nameField = new EditBox(font, left + 130, 42, panelWidth - 142, 20, new TranslationTextComponent("customloottables.datapack.name"));
        nameField.setMaxLength(80); nameField.setValue(packName); nameField.setResponder(value -> packName = value); addRenderableWidget(nameField);
        descriptionField = new EditBox(font, left + 130, 68, panelWidth - 142, 20, new TranslationTextComponent("customloottables.datapack.description"));
        descriptionField.setMaxLength(160); descriptionField.setValue(packDescription); descriptionField.setResponder(value -> packDescription = value); addRenderableWidget(descriptionField);
        int half = (panelWidth - 6) / 2;
        versionButton = Button.builder(versionLabel(), button -> cycleVersion()).bounds(left, 96, half, 20).build(); addRenderableWidget(versionButton);
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.datapack.use_client_version"), button -> {
            profile = DatapackExportService.clientProfile(); refreshAnalysis(); versionButton.setMessage(versionLabel()); exportButton.active = analysis.exportableCount() > 0;
        }).bounds(left + half + 6, 96, half, 20).build());
        exportButton = Button.builder(new TranslationTextComponent("customloottables.datapack.export_zip"), button -> export())
                .bounds(width / 2 + 4, height - 28, 150, 20).build();
        exportButton.active = analysis.exportableCount() > 0; addRenderableWidget(exportButton);
        addRenderableWidget(Button.builder(new TranslationTextComponent("gui.back"), button -> onClose())
                .bounds(width / 2 - 154, height - 28, 150, 20).build());
    }
    private void cycleVersion() {
        List<DatapackExportService.VersionProfile> profiles = DatapackExportService.profiles();
        profile = profiles.get((profiles.indexOf(profile) + 1) % profiles.size());
        reportScroll = 0; refreshAnalysis(); versionButton.setMessage(versionLabel()); exportButton.active = analysis.exportableCount() > 0;
    }
    private TranslationTextComponent versionLabel() { return new TranslationTextComponent("customloottables.datapack.version", profile.minecraftVersion()); }
    private void refreshAnalysis() { analysis = DatapackExportService.analyze(parent.tables(), profile); reportScroll = Math.min(reportScroll, maxReportScroll()); }
    private void export() {
        String base = DatapackExportService.safeFileName(packName);
        WindowsFileDialogs.saveZip(base + ".zip", path -> {
            try {
                refreshAnalysis(); DatapackExportService.exportZip(analysis, path, packName, packDescription);
                parent.announceMessage(new TranslationTextComponent("customloottables.datapack.exported", analysis.exportableCount(), analysis.ignoredCount()));
                minecraft.setScreen(parent);
            } catch (IOException error) { parent.announceMessage(new StringTextComponent("[Custom Loot Tables] " + safeMessage(error))); }
        }, detail -> parent.announceMessage(new StringTextComponent("[Custom Loot Tables] " + detail)));
    }
    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int panelWidth = Math.min(620, width - 28), left = width / 2 - panelWidth / 2;
        context.drawCenteredString(font, title, width / 2, 16, ScreenStyle.TEXT);
        context.drawString(font, new TranslationTextComponent("customloottables.datapack.name"), left, 48, ScreenStyle.MUTED, false);
        context.drawString(font, new TranslationTextComponent("customloottables.datapack.description"), left, 74, ScreenStyle.MUTED, false);
        int top = 124, bottom = height - 36; ScreenStyle.panel(context, left, top, left + panelWidth, bottom);
        context.drawString(font, new TranslationTextComponent("customloottables.datapack.summary", analysis.exportableCount(), analysis.ignoredCount()), left + 8, top + 8, analysis.ignoredCount() == 0 ? ScreenStyle.GREEN : 0xFFFFCC55, false);
        context.drawString(font, new TranslationTextComponent("customloottables.datapack.folder", profile.lootDirectory()), left + 8, top + 21, ScreenStyle.MUTED, false);
        List<DatapackExportService.TableResult> ignored = analysis.ignored();
        int y = top + 39, end = Math.min(ignored.size(), reportScroll + visibleReportRows());
        if (ignored.isEmpty()) context.drawCenteredString(font, new TranslationTextComponent("customloottables.datapack.all_compatible"), width / 2, y + 8, ScreenStyle.GREEN);
        else for (int i = reportScroll; i < end; i++) {
            DatapackExportService.TableResult result = ignored.get(i); String reason = result.reasons().isEmpty() ? "" : result.reasons().get(0);
            context.drawString(font, ellipsize(result.tableId(), panelWidth - 24), left + 8, y, ScreenStyle.RED, false);
            context.drawString(font, ellipsize(reason, panelWidth - 24), left + 8, y + 11, ScreenStyle.MUTED, false); y += 27;
        }
    }
    private int visibleReportRows() { return Math.max(1, (height - 199) / 27); }
    private int maxReportScroll() { return Math.max(0, analysis.ignored().size() - visibleReportRows()); }
    @Override public boolean mouseScrolled(double mouseX, double mouseY, double amount) { reportScroll = Math.max(0, Math.min(maxReportScroll(), reportScroll - (int)Math.signum(amount))); return true; }
    private String ellipsize(String value, int maxWidth) { return font.width(value) <= maxWidth ? value : font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…"; }
    private static String safeMessage(Throwable error) { return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(); }
    @Override public void onClose() { minecraft.setScreen(new ExportFormatScreen(parent)); }
}

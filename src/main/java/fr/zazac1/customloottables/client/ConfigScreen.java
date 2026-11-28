package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.BulkLootStateEditor;
import fr.zazac1.customloottables.BulkLootTableState;
import fr.zazac1.customloottables.DefaultLootTableCatalog;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTableInjector;
import fr.zazac1.customloottables.LootTargetConfig;
import fr.zazac1.customloottables.ModConfig;
import fr.zazac1.customloottables.WorldLootTableAssignments;
import net.minecraft.client.Minecraft;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import fr.zazac1.customloottables.client.compat.Tooltip;
import fr.zazac1.customloottables.client.compat.Button;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ConfigScreen extends StyledScreen {
    private final Screen parent;
    private ModConfig config;
    private final List<String> loadedTableIds;
    private final List<String> catalogTableIds;
    private final boolean serverManaged;
    /** Pause-menu and server-command editors must stay scoped to the running world. */
    private final boolean targetLocked;
    private final String activeWorldId;
    private final String activeWorldName;
    private String targetWorldId;
    private String targetWorldName;
    private String initialJson;
    private boolean savePending;
    private long modelRevision;
    private long combinedCatalogRevision = -1L;
    private List<String> combinedCatalogCache = Java8.list();
    private Map<String, PreBulkTable> preBulkTables;
    private List<BulkLootTableState> preBulkStates;
    private String preBulkTargetId = "";
    private String preBulkTargetName = "";

    public ConfigScreen(Screen parent, ModConfig config, List<String> loadedTableIds, boolean serverManaged,
                        String activeWorldId, String activeWorldName) {
        this(parent, config, loadedTableIds, serverManaged, activeWorldId, activeWorldName, serverManaged);
    }

    private ConfigScreen(Screen parent, ModConfig config, List<String> loadedTableIds, boolean serverManaged,
                         String activeWorldId, String activeWorldName, boolean targetLocked) {
        super(new net.minecraft.util.text.TranslationTextComponent("customloottables.title"));
        this.parent = parent;
        this.config = ConfigLoader.copy(config);
        this.loadedTableIds = loadedTableIds == null ? new ArrayList<>() : new ArrayList<>(loadedTableIds);
        this.catalogTableIds = ClientInit.catalog(this.loadedTableIds, this.config.preload_loot_tables_on_startup);
        this.serverManaged = serverManaged;
        this.targetLocked = targetLocked;
        this.activeWorldId = activeWorldId == null ? "" : activeWorldId;
        this.activeWorldName = activeWorldName == null || activeWorldName.trim().isEmpty() ? "Current world" : activeWorldName;
        ClientInit.setEditorAutomaticGuiScale(this.config.automatic_gui_scale);
        if (!serverManaged) ConfigLoader.synchronizeAutomaticLibraryTables(this.config);
        chooseInitialTarget();
        this.initialJson = ConfigLoader.toJson(this.config);
        if (!serverManaged) BulkLootPreviewIndex.prepare(Minecraft.getInstance(),
                catalogTableIds(), previewContextKey(), true);
    }

    public static Screen fromModMenu(Screen parent) {
        return local(parent);
    }

    public static Screen fromPauseMenu(Screen parent) { return local(parent, true); }

    private static ConfigScreen local(Screen parent) { return local(parent, false); }

    private static ConfigScreen local(Screen parent, boolean targetLocked) {
        return new ConfigScreen(parent, ConfigLoader.get(), LootTableInjector.loadedTableIds(), false,
                WorldLootTableAssignments.activeWorldId(), WorldLootTableAssignments.activeWorldName(), targetLocked);
    }

    private void chooseInitialTarget() {
        if (targetLocked && !activeWorldId.trim().isEmpty()) {
            selectTargetFields(activeWorldId, activeWorldName);
            return;
        }
        String preferred = config.default_editor_target_id;
        if ("global".equals(preferred)) {
            selectTargetFields("", new net.minecraft.util.text.TranslationTextComponent("customloottables.target.global").getString());
        } else if ("current".equals(preferred) && !activeWorldId.trim().isEmpty()) {
            selectTargetFields(activeWorldId, activeWorldName);
        } else if (preferred != null && config.world_configs.containsKey(preferred)) {
            selectTargetFields(preferred, config.world_names.getOrDefault(preferred, config.default_editor_target_name));
        } else if (!activeWorldId.trim().isEmpty()) {
            selectTargetFields(activeWorldId, activeWorldName);
        } else {
            selectTargetFields("", new net.minecraft.util.text.TranslationTextComponent("customloottables.target.global").getString());
        }
    }

    @Override
    protected void init() {
        ConfigLoader.RecoveryPreview recovery = recoveryPreview();
        int buttonWidth = Math.min(260, width - 32);
        int fileActionsHeight = recovery.available() ? 48 : 24;
        int gap = height >= 30 + 28 * 6 + 8 * 5 + fileActionsHeight + 4 ? 8 : 5;
        int buttonHeight = Math.max(16, Math.min(28, (height - 22 - gap * 5 - fileActionsHeight - 4) / 6));
        int x = width / 2 - buttonWidth / 2;
        int menuHeight = buttonHeight * 6 + gap * 5;
        int top = Math.max(22, (height - menuHeight - fileActionsHeight) / 2);
        int fileButtonsOffset = buttonHeight + 4;
        int fileButtonWidth = Math.min(100, (buttonWidth - 8) / 2);

        addLegacyRenderable((context, mouseX, mouseY, delta) -> context.drawCenteredString(
                font, title, width / 2, Math.max(4, top - 27), ScreenStyle.TEXT));

        Button selectWorld = homeButton(x, top, buttonWidth, buttonHeight,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.home.select_world"),
                new net.minecraft.util.text.StringTextComponent("(" + (isGlobalTarget()
                        ? new net.minecraft.util.text.TranslationTextComponent("customloottables.target.global_short").getString()
                        : targetDisplayName()) + ")"),
                null, CustomLootTableSprites.WORLD_GLOBE,
                button -> minecraft.setScreen(new LootTargetSelectScreen(this)));
        selectWorld.active = !serverManaged && !targetLocked;
        if (!selectWorld.active) selectWorld.setTooltip(Tooltip.create(
                new net.minecraft.util.text.TranslationTextComponent("customloottables.home.current_world_locked")));
        int libraryY = top + buttonHeight + gap;
        homeButton(x, libraryY, buttonWidth, buttonHeight,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.home.library"), null, Items.BOOKSHELF, null,
                button -> minecraft.setScreen(new LootTablesScreen(this)));
        int createY = libraryY + buttonHeight + gap;
        homeButton(x, createY, buttonWidth, buttonHeight,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.home.create"), null, Items.CRAFTING_TABLE, null,
                button -> minecraft.setScreen(new LootTableEditorScreen(this, this, null)));
        int browseY = createY + buttonHeight + gap;
        homeButton(x, browseY, buttonWidth, buttonHeight,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.home.default_tables"), null, Items.GRASS_BLOCK, null,
                button -> minecraft.setScreen(new LoadedLootTablesScreen(this)));
        int bulkY = browseY + buttonHeight + gap;
        homeButton(x, bulkY, buttonWidth, buttonHeight,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.bulk.open"), null, Items.COMPASS, null,
                button -> minecraft.setScreen(new BulkLootChangesScreen(this)));
        int saveY = bulkY + buttonHeight + gap;
        homeButton(x, saveY, buttonWidth, buttonHeight,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.button.save"), null, null, CustomLootTableSprites.SAVE,
                button -> save());

        Button settings = Button.builder(new net.minecraft.util.text.StringTextComponent(""), button -> minecraft.setScreen(new ModSettingsScreen(this)))
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.settings.open")))
                .bounds(width - 28, height - 28, 20, 20).build();
        addRenderableWidget(settings);
        addLegacyRenderable((context, mouseX, mouseY, delta) -> {

            CustomLootTableSprites.draw(context, CustomLootTableSprites.SETTINGS,
                    width - 26, height - 26, 16, 16);
        });
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.export"),
                button -> minecraft.setScreen(new ExportFormatScreen(this)))
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.export")))
                .bounds(width / 2 - 4 - fileButtonWidth, saveY + fileButtonsOffset, fileButtonWidth, 20).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.import"),
                button -> importAll()).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.import")))
                .bounds(width / 2 + 4, saveY + fileButtonsOffset, fileButtonWidth, 20).build());
        if (recovery.available()) {
            ITextComponent label = new net.minecraft.util.text.TranslationTextComponent("customloottables.recovery.button",
                    recovery.missingTables() + recovery.missingBulkStates());
            addRenderableWidget(Button.builder(new net.minecraft.util.text.StringTextComponent(ellipsize(label.getString(), buttonWidth - 12)),
                            button -> {
                                recoverBackup();
                                rebuildWidgets();
                            })
                    .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.recovery.tooltip",
                            recovery.sourceFile())))
                    .bounds(x, saveY + fileButtonsOffset + 24, buttonWidth, 20).build());
        }
    }

    private Button homeButton(int x, int y, int width, int height, ITextComponent label, ITextComponent subtitle, Item icon,
                                    ResourceLocation texture,
                                    Button.IPressable action) {
        Button button = Button.builder(new net.minecraft.util.text.StringTextComponent(""), action).bounds(x, y, width, height).build();
        addRenderableWidget(button);
        addLegacyRenderable((context, mouseX, mouseY, delta) -> {

            int maxTextWidth = Math.max(40, width - 68);
            String fittedLabel = ellipsize(label.getString(), maxTextWidth);
            int labelY = subtitle == null ? y + (height - 8) / 2 : y + Math.max(0, (height - 18) / 2);
            context.drawCenteredString(font, fittedLabel, this.width / 2, labelY,
                    button.active ? ScreenStyle.TEXT : 0xFF777777);
            if (subtitle != null) context.drawCenteredString(font,
                    ellipsize(subtitle.getString(), maxTextWidth), this.width / 2, labelY + 10,
                    button.active ? ScreenStyle.MUTED : 0xFF666666);
            if (icon != null) context.renderItem(ClientLootStacks.stack(icon), x + 12, y + Math.max(2, (height - 16) / 2));
            else if (texture != null) CustomLootTableSprites.draw(context, texture,
                    x + 12, y + Math.max(2, (height - 16) / 2), 16, 16);
        });
        return button;
    }

    private String ellipsize(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        String suffix = "…";
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width(suffix))) + suffix;
    }

    ModConfig config() { return config; }
    List<String> loadedTableIds() { return loadedTableIds; }
    List<String> catalogTableIds() {
        if (combinedCatalogRevision == modelRevision) return combinedCatalogCache;
        ArrayList<String> ids = new ArrayList<>(catalogTableIds);
        config.global_config.loot_tables.stream().map(table -> table.id).forEach(ids::add);
        config.world_configs.values().stream().flatMap(target -> target.loot_tables.stream())
                .map(table -> table.id).forEach(ids::add);
        combinedCatalogCache = ids.stream().filter(id -> id != null && !id.trim().isEmpty())
                .distinct().sorted().collect(java.util.stream.Collectors.toList());
        combinedCatalogRevision = modelRevision;
        return combinedCatalogCache;
    }
    long modelRevision() { return modelRevision; }
    String previewContextKey() {
        return targetWorldId + '\u0000' + initialJson.hashCode() + '\u0000' + modelRevision;
    }
    private void markModelChanged() { modelRevision++; combinedCatalogRevision = -1L; }
    boolean serverManaged() { return serverManaged; }
    String activeWorldId() { return activeWorldId; }
    String activeWorldName() { return activeWorldName; }
    String targetWorldId() { return targetWorldId; }
    String targetWorldName() { return targetWorldName; }
    boolean isGlobalTarget() { return targetWorldId == null || targetWorldId.trim().isEmpty(); }
    String targetDisplayName() { return isGlobalTarget()
            ? new net.minecraft.util.text.TranslationTextComponent("customloottables.target.global").getString() : targetWorldName; }
    String targetBadgeLabel() { return isGlobalTarget()
            ? new net.minecraft.util.text.TranslationTextComponent("customloottables.home.global_library").getString() : targetWorldName; }
    String targetCompactBadgeLabel() { return isGlobalTarget()
            ? new net.minecraft.util.text.TranslationTextComponent("customloottables.target.global_short").getString() : targetWorldName; }
    LootTargetConfig targetConfig() { return ConfigLoader.target(config, targetWorldId, targetWorldName); }
    List<LootTableDefinition> tables() { return targetConfig().loot_tables; }

    void selectTarget(String worldId, String worldName) {
        if (targetLocked || serverManaged) return;
        selectTargetFields(worldId, worldName);
        minecraft.setScreen(this);
    }

    void selectTargetFieldsOnly(String worldId, String worldName) {
        if (targetLocked || serverManaged) return;
        selectTargetFields(worldId, worldName);
    }

    private void selectTargetFields(String worldId, String worldName) {
        targetWorldId = worldId == null ? "" : worldId;
        targetWorldName = worldName == null || worldName.trim().isEmpty() ? "World" : worldName;
        if (!targetWorldId.trim().isEmpty()) config.getOrCreateWorldConfig(targetWorldId, targetWorldName);
    }

    private void openGlobalLibrary() {
        selectTargetFields("", new net.minecraft.util.text.TranslationTextComponent("customloottables.target.global").getString());
        minecraft.setScreen(new LootTablesScreen(this));
    }

    private void openWorldLibrary() {
        if (isGlobalTarget()) minecraft.setScreen(new LootTargetSelectScreen(this));
        else minecraft.setScreen(new LootTablesScreen(this));
    }

    LootTableDefinition findTargetTable(String id) {
        return tables().stream().filter(table -> table.id.equals(id)).findFirst().orElse(null);
    }

    LootTableDefinition findGlobalTable(String id) {
        return config.global_config.loot_tables.stream().filter(table -> table.id.equals(id)).findFirst().orElse(null);
    }

    LootTableDefinition findEffectiveTable(String id) {
        return findTargetTable(id);
    }

    boolean isInherited(String id) {
        return false;
    }

    void addTable(LootTableDefinition definition) {
        if (definition == null) return;
        tables().add(definition);
        markModelChanged();
    }

    void replaceTable(LootTableDefinition original, LootTableDefinition replacement) {
        if (!isGlobalTarget() && replacement != null) {
            // Editing an automatically added copy turns it into an independent world table.
            replacement.global_auto_add = null;
            replacement.global_library_source_id = null;
        }
        int index = tables().indexOf(original);
        if (index >= 0) tables().set(index, replacement); else tables().add(replacement);
        if (replacement != null) BulkLootStateEditor.discard(targetConfig(), replacement.id);
        markModelChanged();
    }

    void deleteTable(LootTableDefinition definition) {
        if (tables().remove(definition)) {
            BulkLootStateEditor.discard(targetConfig(), definition.id);
            markModelChanged();
        }
    }
    boolean hasTargetTable(String id) { return findTargetTable(id) != null; }
    boolean hasEffectiveTable(String id) {
        LootTableDefinition table = findEffectiveTable(id);
        return table != null && table.enabled;
    }
    boolean isOriginalRestored(String id) {
        LootTableDefinition local = findTargetTable(id);
        return local != null && !local.enabled;
    }

    void restoreOriginal(String id) {
        boolean existed = findTargetTable(id) != null;
        BulkLootStateEditor.discard(targetConfig(), id);
        restoreOriginal(targetConfig(), isGlobalTarget(), id);
        if (existed) markModelChanged();
    }

    static void restoreOriginal(LootTargetConfig target, boolean globalTarget, String id) {
        if (target == null || target.loot_tables == null) return;
        LootTableDefinition local = target.loot_tables.stream()
                .filter(table -> table != null && table.id.equals(id)).findFirst().orElse(null);
        if (local == null) return;
        if (!globalTarget && local.global_library_source_id != null
                && !local.global_library_source_id.trim().isEmpty()) {
            // Keep only a disabled synchronization marker. Retaining the former pools
            // would make Edit reopen the customization that was just restored.
            LootTableDefinition restored = new LootTableDefinition();
            restored.id = local.id;
            restored.type = local.type;
            restored.mode = "replace";
            restored.enabled = false;
            restored.global_library_source_id = local.global_library_source_id;
            target.loot_tables.set(target.loot_tables.indexOf(local), restored);
        } else {
            target.loot_tables.remove(local);
        }
    }

    LootTableDefinition createWorldOverride(String id) {
        return null;
    }

    int importableGlobalCount() {
        if (isGlobalTarget()) return 0;
        return ConfigLoader.previewGlobalLibraryImport(config, tables()).added();
    }

    ConfigLoader.LibraryImportResult importAllFromGlobal() {
        if (isGlobalTarget()) return new ConfigLoader.LibraryImportResult(0, 0);
        ConfigLoader.LibraryImportResult result = ConfigLoader.importGlobalLibraryToWorld(
                config, targetWorldId, targetWorldName);
        if (result.added() > 0) markModelChanged();
        return result;
    }

    boolean importFromGlobal(LootTableDefinition source) {
        if (isGlobalTarget()) return false;
        boolean imported = ConfigLoader.importGlobalTableToWorld(
                config, targetWorldId, targetWorldName, source);
        if (imported) markModelChanged();
        return imported;
    }

    void toggleGlobalAutoAdd(LootTableDefinition table) {
        if (!isGlobalTarget() || table == null) return;
        table.global_auto_add = !Boolean.TRUE.equals(table.global_auto_add);
        ConfigLoader.synchronizeAutomaticLibraryTables(config);
        markModelChanged();
    }

    void toggleTableEnabled(LootTableDefinition table) {
        if (table == null || isGlobalTarget()) return;
        table.enabled = !table.enabled;
        markModelChanged();
    }

    /** One-level undo snapshot containing only the tables touched by the latest bulk operation. */
    void capturePreBulkSave(List<String> tableIds) {
        preBulkTargetId = targetWorldId;
        preBulkTargetName = targetWorldName;
        List<LootTableDefinition> targetTables = tables();
        Map<String, PreBulkTable> snapshots = new LinkedHashMap<>();
        for (String tableId : tableIds.stream().distinct().collect(java.util.stream.Collectors.toList())) {
            int index = -1;
            for (int candidate = 0; candidate < targetTables.size(); candidate++) {
                if (tableId.equals(targetTables.get(candidate).id)) {
                    index = candidate;
                    break;
                }
            }
            snapshots.put(tableId, index < 0
                    ? new PreBulkTable(-1, null)
                    : new PreBulkTable(index, targetTables.get(index).copy()));
        }
        preBulkTables = snapshots;
        preBulkStates = targetConfig().bulk_table_states.stream()
                .map(BulkLootTableState::copy).collect(java.util.stream.Collectors.toList());
    }

    boolean hasPreBulkSave() {
        return preBulkTables != null && preBulkTargetId.equals(targetWorldId);
    }

    boolean restorePreBulkSave() {
        if (!hasPreBulkSave()) return false;
        LootTargetConfig target = ConfigLoader.target(config, preBulkTargetId, preBulkTargetName);
        target.loot_tables.removeIf(table -> preBulkTables.containsKey(table.id));
        preBulkTables.values().stream()
                .filter(snapshot -> snapshot.table() != null)
                .sorted(java.util.Comparator.comparingInt(PreBulkTable::index))
                .forEach(snapshot -> target.loot_tables.add(
                        Math.min(snapshot.index(), target.loot_tables.size()), snapshot.table().copy()));
        preBulkTables = null;
        target.bulk_table_states = preBulkStates == null ? new ArrayList<>()
                : preBulkStates.stream().map(BulkLootTableState::copy)
                        .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        preBulkStates = null;
        preBulkTargetId = "";
        preBulkTargetName = "";
        markModelChanged();
        return true;
    }

    BulkLootTableState findBulkState(String tableId) {
        return BulkLootStateEditor.find(targetConfig(), tableId);
    }

    List<String> bulkExcludedTableIds(String kind, String targetId) {
        return BulkLootStateEditor.excludedTableIds(targetConfig(), kind, targetId);
    }

    boolean hasBulkExclusions(String kind, String targetId) {
        return BulkLootStateEditor.hasExclusions(targetConfig(), kind, targetId);
    }

    void setBulkIncluded(String tableId, String kind, String targetId, boolean included,
                         LootTableDefinition effectiveBase) {
        BulkLootStateEditor.setExcluded(targetConfig(), tableId, kind, targetId, !included,
                effectiveBase, EnchantmentEditorScreen.enchantmentIds());
        markModelChanged();
    }

    boolean restoreBulkTarget(String kind, String targetId) {
        boolean restored = BulkLootStateEditor.restoreTarget(targetConfig(), kind, targetId,
                EnchantmentEditorScreen.enchantmentIds());
        if (restored) markModelChanged();
        return restored;
    }

    @com.github.bsideup.jabel.Desugar
    private record PreBulkTable(int index, LootTableDefinition table) {}

    void duplicateTable(LootTableDefinition source) {
        if (source == null) return;
        LootTableDefinition copy = source.copy();
        String base = copy.id + "_copy";
        copy.id = base;
        int suffix = 2;
        while (hasTargetTable(copy.id)) copy.id = base + suffix++;
        copy.global_auto_add = null;
        copy.global_library_source_id = null;
        tables().add(copy);
        markModelChanged();
    }

    void exportShareFile() {
        WindowsFileDialogs.saveJson("customloottables-backup.json", path -> {
            try {
                ConfigLoader.exportTo(config, path);
                announce(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.exported"));
            } catch (IOException error) { reportFileError(error); }
        }, detail -> announce(new net.minecraft.util.text.StringTextComponent("[Custom Loot Tables] " + detail)));
    }

    ConfigLoader.RecoveryPreview recoveryPreview() {
        return serverManaged ? new ConfigLoader.RecoveryPreview(0, 0, "")
                : ConfigLoader.previewRecovery(config);
    }

    ConfigLoader.RecoveryResult recoverBackup() {
        if (serverManaged) return new ConfigLoader.RecoveryResult(0, 0, "");
        ConfigLoader.RecoveryResult result = ConfigLoader.recoverMissingFromBackup(config);
        if (result.recovered()) {
            ConfigLoader.synchronizeAutomaticLibraryTables(config);
            markModelChanged();
            announce(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.backup_recovered",
                    result.addedTables(), result.addedBulkStates(), result.sourceFile()));
        }
        return result;
    }

    void confirmImportedConfiguration(ModConfig imported) {
        config = ConfigLoader.copy(imported);
        if (!serverManaged) ConfigLoader.synchronizeAutomaticLibraryTables(config);
        markModelChanged();
        chooseInitialTarget();
        minecraft.setScreen(this);
        announce(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.imported"));
    }

    private void importAll() {
        WindowsFileDialogs.openJson(path -> {
            try {
                minecraft.setScreen(new ImportConfigurationScreen(this, ConfigLoader.importFrom(path)));
            } catch (IOException error) { reportFileError(error); }
        }, detail -> announce(new net.minecraft.util.text.StringTextComponent("[Custom Loot Tables] " + detail)));
    }

    private void reportFileError(Throwable error) {
        String detail = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        announce(new net.minecraft.util.text.StringTextComponent("[Custom Loot Tables] " + detail));
    }

    private void announce(ITextComponent message) { if (minecraft.player != null) minecraft.player.displayClientMessage(message, false); }

    void save() {
        if (savePending) return;
        ConfigLoader.PreparedSave prepared = ConfigLoader.prepareForSave(config);
        if (!prepared.problems().isEmpty()) {
            announce(new net.minecraft.util.text.StringTextComponent("[Custom Loot Tables] " + prepared.problems().get(0)));
            return;
        }
        if (serverManaged) {
            savePending = true;
            if (!ClientNetworking.save(prepared.json(), (saved, message) -> {
                savePending = false;
                announce(new net.minecraft.util.text.StringTextComponent("[Custom Loot Tables] " + message));
                if (saved) {
                    initialJson = prepared.json();
                    minecraft.setScreen(parent);
                }
            })) savePending = false;
            return;
        }
        if (!ConfigLoader.savePrepared(prepared)) {
            announce(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.save_failed"));
            return;
        }
        config = prepared.config();
        initialJson = prepared.json();
        if (minecraft.getSingleplayerServer() != null) minecraft.getSingleplayerServer().execute(() ->
                minecraft.getSingleplayerServer().getCommands().performCommand(
                        minecraft.getSingleplayerServer().createCommandSourceStack().withSuppressedOutput(), "reload"));
        announce(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.saved"));
        minecraft.setScreen(parent);
    }

    /** Matches Custom Recipe: submenus save locally, while server edits stay staged for the main Save button. */
    void saveFromSubmenu() {
        if (savePending) return;
        ConfigLoader.PreparedSave prepared = ConfigLoader.prepareForSave(config);
        if (!prepared.problems().isEmpty()) {
            announce(new net.minecraft.util.text.StringTextComponent("[Custom Loot Tables] " + prepared.problems().get(0)));
            return;
        }
        if (serverManaged) {
            minecraft.setScreen(this);
            return;
        }
        if (!ConfigLoader.savePrepared(prepared)) {
            announce(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.save_failed"));
            return;
        }
        config = prepared.config();
        initialJson = prepared.json();
        if (minecraft.getSingleplayerServer() != null) minecraft.getSingleplayerServer().execute(() ->
                minecraft.getSingleplayerServer().getCommands().performCommand(
                        minecraft.getSingleplayerServer().createCommandSourceStack().withSuppressedOutput(), "reload"));
        announce(new net.minecraft.util.text.TranslationTextComponent("customloottables.chat.saved"));
        minecraft.setScreen(this);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        if (!initialJson.equals(ConfigLoader.toJson(config))) {
            minecraft.setScreen(new SaveChangesScreen(this, this::save, () -> minecraft.setScreen(parent)));
        } else minecraft.setScreen(parent);
    }

    @Override public boolean isPauseScreen() { return true; }
}

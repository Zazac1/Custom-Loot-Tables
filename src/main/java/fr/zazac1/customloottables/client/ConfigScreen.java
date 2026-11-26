package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.ConfigLoader;
import fr.zazac1.customloottables.BulkLootStateEditor;
import fr.zazac1.customloottables.BulkLootTableState;
import fr.zazac1.customloottables.DefaultLootTableCatalog;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.LootTableInjector;
import fr.zazac1.customloottables.LootTargetConfig;
import fr.zazac1.customloottables.ModConfig;
import fr.zazac1.customloottables.WorldLootTableAssignments;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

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
    private List<String> combinedCatalogCache = List.of();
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
        super(Text.translatable("customloottables.title"));
        this.parent = parent;
        this.config = ConfigLoader.copy(config);
        this.loadedTableIds = loadedTableIds == null ? new ArrayList<>() : new ArrayList<>(loadedTableIds);
        this.catalogTableIds = ClientInit.catalog(this.loadedTableIds, this.config.preload_loot_tables_on_startup);
        this.serverManaged = serverManaged;
        this.targetLocked = targetLocked;
        this.activeWorldId = activeWorldId == null ? "" : activeWorldId;
        this.activeWorldName = activeWorldName == null || activeWorldName.isBlank() ? "Current world" : activeWorldName;
        ClientInit.setEditorAutomaticGuiScale(this.config.automatic_gui_scale);
        if (!serverManaged) ConfigLoader.synchronizeAutomaticLibraryTables(this.config);
        chooseInitialTarget();
        this.initialJson = ConfigLoader.toJson(this.config);
        if (!serverManaged) BulkLootPreviewIndex.prepare(MinecraftClient.getInstance(),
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
        if (targetLocked && !activeWorldId.isBlank()) {
            selectTargetFields(activeWorldId, activeWorldName);
            return;
        }
        String preferred = config.default_editor_target_id;
        if ("global".equals(preferred)) {
            selectTargetFields("", Text.translatable("customloottables.target.global").getString());
        } else if ("current".equals(preferred) && !activeWorldId.isBlank()) {
            selectTargetFields(activeWorldId, activeWorldName);
        } else if (preferred != null && config.world_configs.containsKey(preferred)) {
            selectTargetFields(preferred, config.world_names.getOrDefault(preferred, config.default_editor_target_name));
        } else if (!activeWorldId.isBlank()) {
            selectTargetFields(activeWorldId, activeWorldName);
        } else {
            selectTargetFields("", Text.translatable("customloottables.target.global").getString());
        }
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(260, width - 32);
        int buttonHeight = 28;
        int gap = 8;
        int x = width / 2 - buttonWidth / 2;
        int top = Math.max(30, height / 2 - (buttonHeight * 6 + gap * 5) / 2);

        addDrawable((context, mouseX, mouseY, delta) -> context.drawCenteredTextWithShadow(
                textRenderer, title, width / 2, top - 27, ScreenStyle.TEXT));

        ButtonWidget selectWorld = homeButton(x, top, buttonWidth, buttonHeight,
                Text.translatable("customloottables.home.select_world"),
                Text.literal("(" + (isGlobalTarget()
                        ? Text.translatable("customloottables.target.global_short").getString()
                        : targetDisplayName()) + ")"),
                null, CustomLootTableSprites.WORLD_GLOBE,
                button -> client.setScreen(new LootTargetSelectScreen(this)));
        selectWorld.active = !serverManaged && !targetLocked;
        if (!selectWorld.active) selectWorld.setTooltip(Tooltip.of(
                Text.translatable("customloottables.home.current_world_locked")));
        addDrawableChild(selectWorld);
        int libraryY = top + buttonHeight + gap;
        addDrawableChild(homeButton(x, libraryY, buttonWidth, buttonHeight,
                Text.translatable("customloottables.home.library"), null, Items.BOOKSHELF, null,
                button -> client.setScreen(new LootTablesScreen(this))));
        int createY = libraryY + buttonHeight + gap;
        addDrawableChild(homeButton(x, createY, buttonWidth, buttonHeight,
                Text.translatable("customloottables.home.create"), null, Items.CRAFTING_TABLE, null,
                button -> client.setScreen(new LootTableEditorScreen(this, this, null))));
        int browseY = createY + buttonHeight + gap;
        addDrawableChild(homeButton(x, browseY, buttonWidth, buttonHeight,
                Text.translatable("customloottables.home.default_tables"), null, Items.GRASS_BLOCK, null,
                button -> client.setScreen(new LoadedLootTablesScreen(this))));
        int bulkY = browseY + buttonHeight + gap;
        addDrawableChild(homeButton(x, bulkY, buttonWidth, buttonHeight,
                Text.translatable("customloottables.bulk.open"), null, Items.COMPASS, null,
                button -> client.setScreen(new BulkLootChangesScreen(this))));
        int saveY = bulkY + buttonHeight + gap;
        addDrawableChild(homeButton(x, saveY, buttonWidth, buttonHeight,
                Text.translatable("customloottables.button.save"), null, null, CustomLootTableSprites.SAVE,
                button -> save()));

        ButtonWidget settings = ButtonWidget.builder(Text.empty(), button -> client.setScreen(new ModSettingsScreen(this)))
                .tooltip(Tooltip.of(Text.translatable("customloottables.settings.open")))
                .dimensions(width - 28, height - 28, 20, 20).build();
        addDrawableChild(settings);
        addDrawable((context, mouseX, mouseY, delta) -> CustomLootTableSprites.draw(
                context, CustomLootTableSprites.SETTINGS, width - 26, height - 26, 16, 16));
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.export"),
                button -> client.setScreen(new ExportFormatScreen(this)))
                .tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.export")))
                .dimensions(width / 2 - 104, saveY + 32, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.import"),
                button -> importAll()).tooltip(Tooltip.of(Text.translatable("customloottables.tooltip.import")))
                .dimensions(width / 2 + 4, saveY + 32, 100, 20).build());
        ConfigLoader.RecoveryPreview recovery = recoveryPreview();
        if (recovery.available()) {
            addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.recovery.button",
                            recovery.missingTables() + recovery.missingBulkStates()), button -> {
                        recoverBackup();
                        clearAndInit();
                    })
                    .tooltip(Tooltip.of(Text.translatable("customloottables.recovery.tooltip",
                            recovery.sourceFile())))
                    .dimensions(width / 2 - 104, saveY + 56, 208, 20).build());
        }
        addDrawable((context, mouseX, mouseY, delta) -> {
            CustomLootTableSprites.drawWorldGlobe(context, x + 12,
                    top + Math.max(2, (buttonHeight - 16) / 2), 16, 16);
            CustomLootTableSprites.draw(context, CustomLootTableSprites.SAVE, x + 12,
                    saveY + Math.max(2, (buttonHeight - 16) / 2), 16, 16);
        });
    }

    private ButtonWidget homeButton(int x, int y, int width, int height, Text label, Text subtitle, Item icon,
                                    Identifier texture,
                                    ButtonWidget.PressAction action) {
        ButtonWidget button = ButtonWidget.builder(Text.empty(), action).dimensions(x, y, width, height).build();
        addDrawable((context, mouseX, mouseY, delta) -> {
            int maxTextWidth = Math.max(40, width - 68);
            String fittedLabel = ellipsize(label.getString(), maxTextWidth);
            int labelY = subtitle == null ? y + 10 : y + 4;
            context.drawCenteredTextWithShadow(textRenderer, fittedLabel, this.width / 2, labelY,
                    button.active ? ScreenStyle.TEXT : 0xFF777777);
            if (subtitle != null) context.drawCenteredTextWithShadow(textRenderer,
                    ellipsize(subtitle.getString(), maxTextWidth), this.width / 2, y + 15,
                    button.active ? ScreenStyle.MUTED : 0xFF666666);
            if (icon != null) context.drawItem(new ItemStack(icon), x + 12, y + Math.max(2, (height - 16) / 2));
            else if (texture != null) CustomLootTableSprites.draw(context, texture,
                    x + 12, y + Math.max(2, (height - 16) / 2), 16, 16);
        });
        return button;
    }

    private String ellipsize(String value, int maxWidth) {
        if (textRenderer.getWidth(value) <= maxWidth) return value;
        String suffix = "…";
        return textRenderer.trimToWidth(value, Math.max(0, maxWidth - textRenderer.getWidth(suffix))) + suffix;
    }

    ModConfig config() { return config; }
    List<String> loadedTableIds() { return loadedTableIds; }
    List<String> catalogTableIds() {
        if (combinedCatalogRevision == modelRevision) return combinedCatalogCache;
        ArrayList<String> ids = new ArrayList<>(catalogTableIds);
        config.global_config.loot_tables.stream().map(table -> table.id).forEach(ids::add);
        config.world_configs.values().stream().flatMap(target -> target.loot_tables.stream())
                .map(table -> table.id).forEach(ids::add);
        combinedCatalogCache = ids.stream().filter(id -> id != null && !id.isBlank())
                .distinct().sorted().toList();
        combinedCatalogRevision = modelRevision;
        return combinedCatalogCache;
    }
    long modelRevision() { return modelRevision; }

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
            announce(Text.translatable("customloottables.chat.backup_recovered",
                    result.addedTables(), result.addedBulkStates(), result.sourceFile()));
        }
        return result;
    }
    String previewContextKey() {
        return targetWorldId + '\u0000' + initialJson.hashCode() + '\u0000' + modelRevision;
    }
    private void markModelChanged() { modelRevision++; combinedCatalogRevision = -1L; }
    boolean serverManaged() { return serverManaged; }
    String activeWorldId() { return activeWorldId; }
    String activeWorldName() { return activeWorldName; }
    String targetWorldId() { return targetWorldId; }
    String targetWorldName() { return targetWorldName; }
    boolean isGlobalTarget() { return targetWorldId == null || targetWorldId.isBlank(); }
    String targetDisplayName() { return isGlobalTarget()
            ? Text.translatable("customloottables.target.global").getString() : targetWorldName; }
    String targetBadgeLabel() { return isGlobalTarget()
            ? Text.translatable("customloottables.home.global_library").getString() : targetWorldName; }
    String targetCompactBadgeLabel() { return isGlobalTarget()
            ? Text.translatable("customloottables.target.global_short").getString() : targetWorldName; }
    LootTargetConfig targetConfig() { return ConfigLoader.target(config, targetWorldId, targetWorldName); }
    List<LootTableDefinition> tables() { return targetConfig().loot_tables; }

    void selectTarget(String worldId, String worldName) {
        if (targetLocked || serverManaged) return;
        selectTargetFields(worldId, worldName);
        client.setScreen(this);
    }

    void selectTargetFieldsOnly(String worldId, String worldName) {
        if (targetLocked || serverManaged) return;
        selectTargetFields(worldId, worldName);
    }

    private void selectTargetFields(String worldId, String worldName) {
        targetWorldId = worldId == null ? "" : worldId;
        targetWorldName = worldName == null || worldName.isBlank() ? "World" : worldName;
        if (!targetWorldId.isBlank()) config.getOrCreateWorldConfig(targetWorldId, targetWorldName);
    }

    private void openGlobalLibrary() {
        selectTargetFields("", Text.translatable("customloottables.target.global").getString());
        client.setScreen(new LootTablesScreen(this));
    }

    private void openWorldLibrary() {
        if (isGlobalTarget()) client.setScreen(new LootTargetSelectScreen(this));
        else client.setScreen(new LootTablesScreen(this));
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
                && !local.global_library_source_id.isBlank()) {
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
        for (String tableId : tableIds.stream().distinct().toList()) {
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
                .map(BulkLootTableState::copy).toList();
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

    private void importAll() {
        WindowsFileDialogs.openJson(path -> {
            try {
                ModConfig imported = ConfigLoader.importFrom(path);
                client.execute(() -> client.setScreen(new ImportConfigurationScreen(this, imported)));
            } catch (IOException error) { client.execute(() -> reportFileError(error)); }
        }, detail -> announce(Text.literal("[Custom Loot Tables] " + detail)));
    }

    /** Applies a validated full backup to the editor draft only; Save remains the final disk commit. */
    void confirmImportedConfiguration(ModConfig imported) {
        config = ConfigLoader.copy(imported);
        if (!serverManaged) ConfigLoader.synchronizeAutomaticLibraryTables(config);
        markModelChanged();
        chooseInitialTarget();
        client.setScreen(this);
        announce(Text.translatable("customloottables.chat.imported"));
    }

    private void reportFileError(Throwable error) {
        String detail = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        announce(Text.literal("[Custom Loot Tables] " + detail));
    }

    private void announce(Text message) { if (client.player != null) client.player.sendMessage(message, false); }

    void save() {
        if (savePending) return;
        ConfigLoader.PreparedSave prepared = ConfigLoader.prepareForSave(config);
        if (!prepared.problems().isEmpty()) {
            announce(Text.literal("[Custom Loot Tables] " + prepared.problems().getFirst()));
            return;
        }
        if (serverManaged) {
            savePending = true;
            if (!ClientNetworking.save(prepared.json(), (saved, message) -> {
                savePending = false;
                announce(Text.literal("[Custom Loot Tables] " + message));
                if (saved) {
                    initialJson = prepared.json();
                    client.setScreen(parent);
                }
            })) savePending = false;
            return;
        }
        if (!ConfigLoader.savePrepared(prepared)) {
            announce(Text.translatable("customloottables.chat.save_failed"));
            return;
        }
        config = prepared.config();
        initialJson = prepared.json();
        if (client.getServer() != null) client.getServer().execute(() ->
                client.getServer().getCommandManager().executeWithPrefix(
                        client.getServer().getCommandSource().withSilent(), "reload"));
        announce(Text.translatable("customloottables.chat.saved"));
        client.setScreen(parent);
    }

    /** Matches Custom Recipe: submenus save locally, while server edits stay staged for the main Save button. */
    void saveFromSubmenu() {
        if (savePending) return;
        ConfigLoader.PreparedSave prepared = ConfigLoader.prepareForSave(config);
        if (!prepared.problems().isEmpty()) {
            announce(Text.literal("[Custom Loot Tables] " + prepared.problems().getFirst()));
            return;
        }
        if (serverManaged) {
            client.setScreen(this);
            return;
        }
        if (!ConfigLoader.savePrepared(prepared)) {
            announce(Text.translatable("customloottables.chat.save_failed"));
            return;
        }
        config = prepared.config();
        initialJson = prepared.json();
        if (client.getServer() != null) client.getServer().execute(() ->
                client.getServer().getCommandManager().executeWithPrefix(
                        client.getServer().getCommandSource().withSilent(), "reload"));
        announce(Text.translatable("customloottables.chat.saved"));
        client.setScreen(this);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        if (!initialJson.equals(ConfigLoader.toJson(config))) {
            client.setScreen(new SaveChangesScreen(this, this::save, () -> client.setScreen(parent)));
        } else client.setScreen(parent);
    }

    @Override public boolean shouldPause() { return true; }
}

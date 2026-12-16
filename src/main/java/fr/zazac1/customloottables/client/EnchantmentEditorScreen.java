package fr.zazac1.customloottables.client;

import com.google.gson.JsonParser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.zazac1.customloottables.EnchantmentDefinition;
import fr.zazac1.customloottables.LootEntryDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Holder;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.Enumeration;
import java.lang.reflect.Modifier;

/** Searchable vanilla/modded enchantment editor with per-level weights. */
final class EnchantmentEditorScreen extends StyledScreen {
    private static final int TOP = 48;
    private static final int ROW = 20;
    private final Screen parent;
    private final LootEntryDefinition target;
    private final ItemStack targetStack;
    private final List<EnchantmentDefinition> working = new ArrayList<>();
    private final List<EnchantmentInfo> catalogue;
    private EditBox searchField;
    private EditBox chanceField;
    private final List<EditBox> levelFields = new ArrayList<>();
    private String query = "";
    private int availableScroll;
    private int selectedScroll;
    private int levelScroll;
    private int selected = -1;
    private boolean disableVanilla;
    private final boolean normallyEnchantable;
    private boolean onlyCompatible;
    private boolean draggingAvailableScrollbar;
    private boolean draggingSelectedScrollbar;
    private boolean draggingLevelScrollbar;
    private String filteredCacheKey = "";
    private List<EnchantmentInfo> filteredCache = List.of();

    EnchantmentEditorScreen(Screen parent, LootEntryDefinition entry) {
        super(Component.translatable("customloottables.enchantments.title"));
        this.parent = parent;
        this.target = entry;
        entry.enchantments.forEach(enchantment -> working.add(enchantment.copy()));
        this.disableVanilla = entry.disable_vanilla_enchantments;
        this.targetStack = ClientLootStacks.fromEntry(entry);
        this.catalogue = loadCatalogue(targetStack);
        this.normallyEnchantable = isNormallyEnchantable(targetStack);
        this.onlyCompatible = normallyEnchantable;
        if (!working.isEmpty()) selected = 0;
    }

    private int leftX() { return 12; }
    private int gap() { return 10; }
    private int panelW() { return Math.max(130, (width - 34) / 2); }
    private int rightX() { return leftX() + panelW() + gap(); }
    private int bottom() { return height - 34; }
    private int listTop() { return TOP + 58; }
    private int availableBottom() { return bottom() - 18; }
    private int visibleAvailable() { return Math.max(1, (availableBottom() - listTop()) / ROW); }
    private int selectedListRows() { return Math.max(1, Math.min(6, (bottom() - listTop() - 88) / ROW)); }
    private int detailsY() { return listTop() + selectedListRows() * ROW + 16; }
    private int chanceY() { return detailsY() + 26; }
    private int visibleLevels() { return Math.max(1, (bottom() - chanceY() - 34) / 24); }
    private int availableScrollbarX() { return leftX() + panelW() - 14; }
    private int selectedScrollbarX() { return rightX() + panelW() - 14; }
    private int levelFieldX() { return rightX() + (panelW() < 170 ? 90 : 110); }
    private int levelScrollbarX() { return rightX() + panelW() - 14; }
    private int availableMaxScroll() { return Math.max(0, filtered().size() - visibleAvailable()); }
    private int selectedMaxScroll() { return Math.max(0, working.size() - selectedListRows()); }
    private int levelMaxScroll() {
        return selected < 0 || selected >= working.size() ? 0
                : Math.max(0, working.get(selected).level_weights.size() - visibleLevels());
    }

    @Override
    protected void init() {
        // A resize or return from another screen cancels the previous mouse capture.
        draggingAvailableScrollbar = false;
        draggingSelectedScrollbar = false;
        draggingLevelScrollbar = false;
        searchField = new EditBox(font, leftX() + 8, TOP + 10, panelW() - 16, 20,
                Component.translatable("customloottables.enchantments.search"));
        searchField .setHint(Component.translatable("customloottables.enchantments.search"));
        searchField .setValue(query);
        searchField .setResponder(value -> { query = value; availableScroll = 0; });
        addRenderableWidget(searchField);

        addRenderableWidget(Button.builder(compatibilityButtonText(), button -> {
                    onlyCompatible = !onlyCompatible;
                    availableScroll = 0;
                    button.setMessage(compatibilityButtonText());
                }).tooltip(Tooltip.create(Component.translatable("customloottables.enchantments.compatibility_filter_help")))
                 .bounds(leftX() + 8, TOP + 34, panelW() - 16, 18).build());

        addRenderableWidget(Button.builder(vanillaButtonText(), button -> {
                    syncFields();
                    disableVanilla = !disableVanilla;
                    rebuildWidgets();
                }).tooltip(Tooltip.create(Component.translatable("customloottables.enchantments.disable_vanilla_help")))
                 .bounds(rightX() + 8, TOP + 10, panelW() - 16, 20).build());

        levelFields.clear();
        if (selected >= 0 && selected < working.size()) {
            EnchantmentDefinition definition = working.get(selected);
            chanceField = decimalField(rightX() + 86, chanceY(), Math.max(45, panelW() - 108), definition.chance);
            EnchantmentInfo info = info(definition.enchantment_id);
            int levels = info == null ? definition.level_weights.size() : info.maxLevel();
            ensureWeights(definition, Math.max(1, levels));
            int end = Math.min(levels, levelScroll + visibleLevels());
            for (int level = levelScroll; level < end; level++) {
                EditBox field = integerField(levelFieldX(),
                        chanceY() + 28 + (level - levelScroll) * 24,
                        Math.max(16, levelScrollbarX() - levelFieldX() - 6), definition.level_weights.get(level));
                levelFields.add(field);
            }
            addRenderableWidget(Button.builder(Component.translatable("customloottables.enchantments.remove"),
                            button -> removeSelected())
                    .tooltip(Tooltip.create(Component.translatable("customloottables.enchantments.remove_help")))
                     .bounds(rightX() + panelW() - 92, detailsY(), 76, 18).build());
        } else chanceField = null;

        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.cancel"),
                        button -> minecraft.gui.setScreen(parent))
                 .bounds(width / 2 - 102, height - 22, 98, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.save"),
                        button -> save())
                 .bounds(width / 2 + 4, height - 22, 98, 18).build());
        fr.zazac1.customloottables.client.ScreenDecorations.add(this, (context, mouseX, mouseY, delta) -> {
            context.nextStratum();
            CustomLootTableSprites.draw(context, CustomLootTableSprites.EYE,
                    leftX() + 10, TOP + 35, 16, 16);
            context.item(ClientLootStacks.stack(Items.ENCHANTED_BOOK), rightX() + 10, TOP + 12);
            if (selected >= 0 && selected < working.size()) {
                CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                        rightX() + panelW() - 90, detailsY(), 18, 18);
            }
            CustomLootTableSprites.draw(context, CustomLootTableSprites.REJECT,
                    width / 2 - 99, height - 22, 18, 18);
            CustomLootTableSprites.draw(context, CustomLootTableSprites.ACCEPT,
                    width / 2 + 7, height - 22, 18, 18);
        });
    }

    private EditBox integerField(int x, int y, int width, int value) {
        EditBox field = new ValidatedEditBox(font, x, y, width, 20, Component.empty(),
                text -> text.isEmpty() || text.chars().allMatch(Character::isDigit));
        field.setMaxLength(5);
        field .setValue(Integer.toString(value));
        addRenderableWidget(field);
        return field;
    }

    private EditBox decimalField(int x, int y, int width, double value) {
        EditBox field = new ValidatedEditBox(font, x, y, width, 20, Component.empty(),
                text -> text.isEmpty() || text.matches("[0-9]*[.]?[0-9]*"));
        field.setMaxLength(6);
        field .setValue(Double.toString(value));
        addRenderableWidget(field);
        return field;
    }

    private void syncFields() {
        if (selected < 0 || selected >= working.size()) return;
        EnchantmentDefinition definition = working.get(selected);
        if (chanceField != null) definition.chance = parseDouble(chanceField.getValue(), 0.0D, 100.0D);
        for (int index = 0; index < levelFields.size(); index++) {
            int level = levelScroll + index;
            if (level < definition.level_weights.size()) {
                definition.level_weights.set(level, parseInt(levelFields.get(index).getValue(), 0, 10_000));
            }
        }
    }

    private void select(int index) {
        syncFields();
        selected = Math.max(-1, Math.min(index, working.size() - 1));
        levelScroll = 0;
        rebuildWidgets();
    }

    private void add(EnchantmentInfo info) {
        syncFields();
        if (working.stream().anyMatch(existing -> existing.enchantment_id.equals(info.id()))) return;
        EnchantmentDefinition definition = new EnchantmentDefinition();
        definition.enchantment_id = info.id();
        definition.chance = 100.0D;
        for (int level = 1; level <= info.maxLevel(); level++) definition.level_weights.add(1);
        working.add(definition);
        selectedScroll = Math.max(0, working.size() - selectedListRows());
        select(working.size() - 1);
    }

    private void removeSelected() {
        if (selected < 0 || selected >= working.size()) return;
        working.remove(selected);
        select(Math.min(selected, working.size() - 1));
    }

    private void save() {
        syncFields();
        target.enchantments.clear();
        working.forEach(enchantment -> target.enchantments.add(enchantment.copy()));
        target.disable_vanilla_enchantments = disableVanilla;
        minecraft.gui.setScreen(parent);
    }

    private Component vanillaButtonText() {
        return Component.translatable(disableVanilla
                ? "customloottables.enchantments.vanilla_disabled"
                : "customloottables.enchantments.vanilla_enabled");
    }

    private Component compatibilityButtonText() {
        return Component.translatable(onlyCompatible
                ? "customloottables.enchantments.compatible_only"
                : "customloottables.enchantments.show_all");
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        super.extractBackground(context);
        panel(context, leftX(), TOP, panelW(), bottom() - TOP);
        panel(context, rightX(), TOP, panelW(), bottom() - TOP);
        context.fill(leftX() + 3, listTop() - 2, leftX() + panelW() - 3, availableBottom(), 0x6610151A);
        context .outline(leftX() + 3, listTop() - 2, panelW() - 6,
                availableBottom() - listTop() + 2, 0xFF31465A);
        context.fill(rightX() + 3, listTop() - 2, rightX() + panelW() - 3,
                listTop() + selectedListRows() * ROW, 0x6610151A);
        context .outline(rightX() + 3, listTop() - 2, panelW() - 6,
                selectedListRows() * ROW + 2, 0xFF31465A);
        context.fill(rightX() + 3, detailsY() - 7, rightX() + panelW() - 3, bottom() - 3, 0x44202A35);
        context .outline(rightX() + 3, detailsY() - 7, panelW() - 6,
                bottom() - detailsY() + 4, 0xFF31465A);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        super.extractRenderState(context);
        drawEditedItemBadge(context, mouseX, mouseY);
        context .centeredText(font, title, width / 2, 10, ScreenStyle.TEXT);
        context.item(ClientLootStacks.stack(Items.ENCHANTED_BOOK),
                width / 2 - font.width(title) / 2 - 22, 3);
        List<EnchantmentInfo> available = filtered();
        context .text(font,
                Component.translatable("customloottables.enchantments.available_count", available.size()),
                leftX() + 4, TOP - 14, 0xFFEECC77);
        context .text(font,
                Component.translatable("customloottables.enchantments.selected_count", working.size()),
                rightX() + 4, TOP - 14, 0xFF8FC7E8);
        context .centeredText(font,
                Component.translatable(target.detected_enchantment_functions.isEmpty()
                                ? "customloottables.enchantments.detected_none"
                                : "customloottables.enchantments.detected_count",
                        target.detected_enchantment_functions.size()),
                rightX() + panelW() / 2, TOP + 34, ScreenStyle.MUTED);

        availableScroll = Math.min(availableScroll, Math.max(0, available.size() - visibleAvailable()));
        int availableEnd = Math.min(available.size(), availableScroll + visibleAvailable());
        for (int index = availableScroll; index < availableEnd; index++) {
            EnchantmentInfo info = available.get(index);
            int y = listTop() + (index - availableScroll) * ROW;
            boolean hovered = mouseX >= leftX() + 3 && mouseX < availableScrollbarX()
                    && mouseY >= y && mouseY < y + ROW - 1;
            context.fill(leftX() + 3, y, availableScrollbarX(), y + ROW - 1,
                    hovered ? 0x66335588 : ((index & 1) == 0 ? 0x5510151A : 0x5520272E));
            context .text(font, info.supportsTarget() ? "✓" : "!",
                    leftX() + 6, y + 5, info.supportsTarget() ? ScreenStyle.GREEN : 0xFFFFAA33);
            context .text(font, ellipsize(info.id(), panelW() - 40),
                    leftX() + 19, y + 5, info.supportsTarget() ? ScreenStyle.TEXT : 0xFFB8B8B8);
        }
        if (catalogue.isEmpty()) context .centeredText(font,
                Component.translatable("customloottables.enchantments.catalogue_unavailable"),
                leftX() + panelW() / 2, listTop() + 24, ScreenStyle.RED);
        else if (available.isEmpty()) context .centeredText(font,
                Component.translatable("customloottables.enchantments.no_search_result"),
                leftX() + panelW() / 2, listTop() + 24, ScreenStyle.MUTED);
        RecipeStyleScrollBar.draw(context, availableScrollbarX(), listTop(),
                visibleAvailable() * ROW, availableScroll, availableMaxScroll(), draggingAvailableScrollbar);
        context .centeredText(font,
                Component.translatable("customloottables.enchantments.scroll_status",
                        available.isEmpty() ? 0 : availableScroll + 1,
                        Math.min(available.size(), availableScroll + visibleAvailable()), available.size()),
                leftX() + panelW() / 2, bottom() - 13, ScreenStyle.MUTED);

        selectedScroll = Math.min(selectedScroll, Math.max(0, working.size() - selectedListRows()));
        int selectedEnd = Math.min(working.size(), selectedScroll + selectedListRows());
        for (int index = selectedScroll; index < selectedEnd; index++) {
            EnchantmentDefinition definition = working.get(index);
            EnchantmentInfo info = info(definition.enchantment_id);
            int y = listTop() + (index - selectedScroll) * ROW;
            boolean compatible = info != null && info.supportsTarget();
            context.fill(rightX() + 3, y, selectedScrollbarX(), y + ROW - 1,
                    index == selected ? 0xAA335588 : ((index & 1) == 0 ? 0x5510151A : 0x5520272E));
            context .text(font, compatible ? "✓" : "!", rightX() + 6, y + 5,
                    compatible ? ScreenStyle.GREEN : 0xFFFFAA33);
            context .text(font,
                    ellipsize(definition.enchantment_id, panelW() - 40),
                    rightX() + 19, y + 5, ScreenStyle.TEXT);
        }
        RecipeStyleScrollBar.draw(context, selectedScrollbarX(), listTop(), selectedListRows() * ROW,
                selectedScroll, selectedMaxScroll(), draggingSelectedScrollbar);

        if (selected >= 0 && selected < working.size()) {
            EnchantmentDefinition definition = working.get(selected);
            context .text(font, Component.translatable("customloottables.enchantments.chance"),
                    rightX() + 8, chanceY() + 6, ScreenStyle.MUTED);
            for (int index = 0; index < levelFields.size(); index++) {
                int level = levelScroll + index + 1;
                context .text(font,
                        Component.translatable("customloottables.enchantments.level_weight", level),
                        rightX() + 8, chanceY() + 34 + index * 24, ScreenStyle.MUTED);
            }
            RecipeStyleScrollBar.draw(context, levelScrollbarX(), chanceY() + 28,
                    visibleLevels() * 24, levelScroll, levelMaxScroll(), draggingLevelScrollbar);
            if (definition.enabledLevelCount() == 0) context .centeredText(font,
                    Component.translatable("customloottables.enchantments.zero_warning"),
                    rightX() + panelW() / 2, bottom() - 30, ScreenStyle.RED);
        } else context .centeredText(font,
                Component.translatable("customloottables.enchantments.empty"),
                rightX() + panelW() / 2, detailsY(), ScreenStyle.MUTED);

        drawWarningReminder(context, mouseX, mouseY);
        drawCompatibilityTooltip(context, mouseX, mouseY, available);
        drawTechnicalTooltip(context, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button == 0) {
            setDragging(false);
            draggingAvailableScrollbar = false;
            draggingSelectedScrollbar = false;
            draggingLevelScrollbar = false;
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        if (button != 0) return false;
        if (RecipeStyleScrollBar.hit(mouseX, mouseY, availableScrollbarX(), listTop(),
                visibleAvailable() * ROW, availableMaxScroll())) {
            draggingAvailableScrollbar = true;
            setFocused(null);
            setDragging(true);
            availableScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listTop(),
                    visibleAvailable() * ROW, availableMaxScroll());
            return true;
        }
        if (RecipeStyleScrollBar.hit(mouseX, mouseY, selectedScrollbarX(), listTop(),
                selectedListRows() * ROW, selectedMaxScroll())) {
            draggingSelectedScrollbar = true;
            setFocused(null);
            setDragging(true);
            selectedScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listTop(),
                    selectedListRows() * ROW, selectedMaxScroll());
            return true;
        }
        if (RecipeStyleScrollBar.hit(mouseX, mouseY, levelScrollbarX(), chanceY() + 28,
                visibleLevels() * 24, levelMaxScroll())) {
            draggingLevelScrollbar = true;
            setFocused(null);
            setDragging(true);
            updateLevelScrollbar(mouseY);
            return true;
        }
        if (mouseX >= leftX() + 3 && mouseX < availableScrollbarX() && mouseY >= listTop()) {
            int row = ((int) mouseY - listTop()) / ROW;
            List<EnchantmentInfo> values = filtered();
            if (row >= 0 && row < visibleAvailable() && availableScroll + row < values.size()) {
                add(values.get(availableScroll + row));
                return true;
            }
        }
        if (mouseX >= rightX() + 3 && mouseX < selectedScrollbarX() && mouseY >= listTop()) {
            int row = ((int) mouseY - listTop()) / ROW;
            if (row >= 0 && row < selectedListRows() && selectedScroll + row < working.size()) {
                select(selectedScroll + row);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int direction = -(int) Math.signum(verticalAmount);
        if (inside(mouseX, mouseY, leftX(), listTop(), panelW(), visibleAvailable() * ROW)) {
            availableScroll = Math.max(0, Math.min(availableMaxScroll(), availableScroll + direction));
            return true;
        } else if (inside(mouseX, mouseY, rightX(), listTop(), panelW(), selectedListRows() * ROW)) {
            selectedScroll = Math.max(0, Math.min(selectedMaxScroll(), selectedScroll + direction));
            return true;
        } else if (selected >= 0 && selected < working.size()
                && inside(mouseX, mouseY, rightX(), chanceY() + 24, panelW(), visibleLevels() * 24 + 8)) {
            syncFields();
            levelScroll = Math.max(0, Math.min(levelMaxScroll(), levelScroll + direction));
            refreshLevelFields();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double deltaX, double deltaY) {
        int button = event.button();
        if (button != 0 && (draggingAvailableScrollbar || draggingSelectedScrollbar || draggingLevelScrollbar)) return false;
        double mouseY = event.y();
        if (button == 0 && draggingAvailableScrollbar) {
            availableScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listTop(),
                    visibleAvailable() * ROW, availableMaxScroll());
            return true;
        }
        if (button == 0 && draggingSelectedScrollbar) {
            selectedScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listTop(),
                    selectedListRows() * ROW, selectedMaxScroll());
            return true;
        }
        if (button == 0 && draggingLevelScrollbar) {
            updateLevelScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (event.button() != 0 && (draggingAvailableScrollbar || draggingSelectedScrollbar || draggingLevelScrollbar)) return false;
        if (event.button() != 0) return super.mouseReleased(event);
        boolean captured = draggingAvailableScrollbar || draggingSelectedScrollbar || draggingLevelScrollbar;
        draggingAvailableScrollbar = false;
        draggingSelectedScrollbar = false;
        draggingLevelScrollbar = false;
        boolean released = super.mouseReleased(event);
        return captured || released;
    }

    private void updateLevelScrollbar(double mouseY) {
        syncFields();
        int next = RecipeStyleScrollBar.valueFromMouse(mouseY, chanceY() + 28,
                visibleLevels() * 24, levelMaxScroll());
        if (next != levelScroll) {
            levelScroll = next;
            refreshLevelFields();
            draggingLevelScrollbar = true;
        }
    }

    private void refreshLevelFields() {
        if (selected < 0 || selected >= working.size()) return;
        List<Integer> weights = working.get(selected).level_weights;
        for (int index = 0; index < levelFields.size(); index++) {
            int level = levelScroll + index;
            if (level < weights.size()) levelFields.get(index) .setValue(Integer.toString(weights.get(level)));
        }
    }

    private List<EnchantmentInfo> filtered() {
        String key = query + '\u0000' + onlyCompatible + '\u0000'
                + working.stream().map(value -> value.enchantment_id).toList().hashCode();
        if (key.equals(filteredCacheKey)) return filteredCache;
        String lowered = searchable(query);
        filteredCache = catalogue.stream()
                .filter(info -> working.stream().noneMatch(existing -> existing.enchantment_id.equals(info.id())))
                .filter(info -> lowered.isEmpty() || searchable(info.id()).contains(lowered)
                        || searchable(info.name()).contains(lowered))
                .filter(info -> !onlyCompatible || info.supportsTarget())
                .sorted(Comparator.comparing(EnchantmentInfo::supportsTarget).reversed()
                        .thenComparing(EnchantmentInfo::id, String.CASE_INSENSITIVE_ORDER))
                .toList();
        filteredCacheKey = key;
        return filteredCache;
    }

    static String searchable(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private void drawWarningReminder(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        if (normallyEnchantable) return;
        int x = width - 28;
        int y = 6;
        context.fill(x, y, x + 20, y + 20, 0xAA4A3210);
        context .outline(x, y, 20, 20, 0xFFFFAA33);
        context .centeredText(font, "!", x + 10, y + 6, 0xFFFFAA33);
        if (inside(mouseX, mouseY, x, y, 20, 20)) {
            drawWrappedTooltip(context,
                    List.of(Component.translatable("customloottables.enchantments.warning_reminder")),
                    mouseX, mouseY);
        }
    }

    private void drawEditedItemBadge(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        int x = 6;
        int y = 4;
        int badgeWidth = Math.max(130, Math.min(250, width / 3));
        context.fill(x, y, x + badgeWidth, y + 24, 0x99141A20);
        context .outline(x, y, badgeWidth, 24, 0xFF40506A);
        if (!targetStack.isEmpty()) context .item(targetStack, x + 4, y + 4);
        String itemName = target.custom_item_name == null || target.custom_item_name.isBlank()
                ? (targetStack.isEmpty() ? target.item_id : targetStack.getHoverName().getString())
                : target.custom_item_name;
        context .text(font,
                ellipsize(Component.translatable("customloottables.enchantments.editing_item", itemName).getString(),
                        badgeWidth - 28), x + 24, y + 3, ScreenStyle.TEXT);
        context .text(font, ellipsize(target.item_id, badgeWidth - 28),
                x + 24, y + 13, ScreenStyle.MUTED);
        if (inside(mouseX, mouseY, x, y, badgeWidth, 24)) {
            drawProgressiveItemTooltip(context, List.of(Component.literal(itemName), Component.literal(target.item_id)),
                    mouseX, mouseY);
        }
    }

    private void drawTechnicalTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        if (selected < 0 || selected >= working.size()) return;
        if (inside(mouseX, mouseY, rightX() + 6, chanceY(), 80, 20)) {
            drawWrappedTooltip(context,
                    List.of(Component.translatable("customloottables.tooltip.enchantments.chance")), mouseX, mouseY);
            return;
        }
        for (int index = 0; index < levelFields.size(); index++) {
            if (inside(mouseX, mouseY, rightX() + 6, chanceY() + 28 + index * 24, 104, 20)) {
                drawWrappedTooltip(context,
                        List.of(Component.translatable("customloottables.tooltip.enchantments.level_weight")),
                        mouseX, mouseY);
                return;
            }
        }
    }

    private void drawCompatibilityTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY,
                                          List<EnchantmentInfo> available) {
        if (inside(mouseX, mouseY, leftX() + 3, listTop(), panelW() - 17,
                visibleAvailable() * ROW)) {
            int row = ((int) mouseY - listTop()) / ROW;
            int index = availableScroll + row;
            if (index >= 0 && index < available.size()) {
                EnchantmentInfo info = available.get(index);
                drawWrappedTooltip(context, List.of(Component.translatable(info.supportsTarget()
                                ? "customloottables.enchantments.compatible_help"
                                : "customloottables.enchantments.incompatible_help")),
                        mouseX, mouseY);
            }
        }
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private EnchantmentInfo info(String id) {
        return catalogue.stream().filter(info -> info.id().equals(id)).findFirst().orElse(null);
    }

    private static List<EnchantmentInfo> loadCatalogue(ItemStack target) {
        Minecraft minecraft = Minecraft.getInstance();
        List<net.minecraft.core.RegistryAccess> managers = new ArrayList<>();
        if (minecraft.level != null) managers.add(minecraft.level.registryAccess());
        if (minecraft.getConnection() != null) managers.add(minecraft.getConnection().registryAccess());
        if (minecraft.getSingleplayerServer() != null) managers.add(minecraft.getSingleplayerServer().registryAccess());
        for (var registries : managers) {
            Registry<Enchantment> registry = registries.lookup(Registries.ENCHANTMENT).orElse(null);
            if (registry != null && !registry.keySet().isEmpty()) return fromRegistry(registry, target);
        }
        return vanillaFallback(target);
    }

    static List<String> enchantmentIds() {
        return loadCatalogue(ItemStack.EMPTY).stream().map(EnchantmentInfo::id).toList();
    }

    /** Resolves loot-function options even before a world registry has been connected. */
    static List<String> lootFunctionEnchantments(String selector, String itemId, boolean onlyCompatible) {
        Identifier parsedItem = Identifier.tryParse(itemId == null ? "" : itemId);
        ItemStack target = ClientLootStacks.stack(parsedItem);
        String normalizedSelector = selector == null ? "" : selector.strip();
        return loadCatalogue(target).stream()
                .filter(info -> !onlyCompatible || info.supportsTarget())
                .filter(info -> enchantmentSelectorMatches(normalizedSelector, info.id(), new HashSet<>()))
                .map(EnchantmentInfo::id)
                .sorted()
                .toList();
    }

    private static boolean enchantmentSelectorMatches(String selector, String enchantmentId,
                                                       Set<String> visitedTags) {
        if (selector.isBlank()) return true;
        if (!selector.startsWith("#")) return selector.equals(enchantmentId);
        Identifier tagId = Identifier.tryParse(selector.substring(1));
        if (tagId == null || !visitedTags.add(tagId.toString())) return false;
        Identifier enchantmentIdentifier = Identifier.tryParse(enchantmentId);
        if (enchantmentIdentifier != null && runtimeEnchantmentIsInTag(enchantmentIdentifier, tagId)) return true;
        String path = "data/" + tagId.getNamespace() + "/tags/enchantment/" + tagId.getPath() + ".json";
        for (JsonObject tag : readResourceJsonObjects(path)) {
            if (!tag.has("values") || !tag.get("values").isJsonArray()) continue;
            for (JsonElement valueElement : tag.getAsJsonArray("values")) {
                String value;
                if (valueElement.isJsonPrimitive()) value = valueElement.getAsString();
                else if (valueElement.isJsonObject() && valueElement.getAsJsonObject().has("id")) {
                    value = valueElement.getAsJsonObject().get("id").getAsString();
                } else continue;
                if (value.equals(enchantmentId)) return true;
                if (value.startsWith("#") && enchantmentSelectorMatches(
                        value, enchantmentId, new HashSet<>(visitedTags))) return true;
            }
        }
        return false;
    }

    private static boolean runtimeEnchantmentIsInTag(Identifier enchantmentId, Identifier tagId) {
        Minecraft minecraft = Minecraft.getInstance();
        List<net.minecraft.core.RegistryAccess> managers = new ArrayList<>();
        if (minecraft.level != null) managers.add(minecraft.level.registryAccess());
        if (minecraft.getConnection() != null) managers.add(minecraft.getConnection().registryAccess());
        if (minecraft.getSingleplayerServer() != null) managers.add(minecraft.getSingleplayerServer().registryAccess());
        TagKey<Enchantment> tag = TagKey.create(Registries.ENCHANTMENT, tagId);
        for (var registries : managers) {
            Registry<Enchantment> registry = registries.lookup(Registries.ENCHANTMENT).orElse(null);
            if (registry == null) continue;
            Holder.Reference<Enchantment> entry = registry.get(enchantmentId).orElse(null);
            if (entry != null && entry.is(tag)) return true;
        }
        return false;
    }

    private static List<EnchantmentInfo> fromRegistry(Registry<Enchantment> registry, ItemStack target) {
        List<EnchantmentInfo> result = new ArrayList<>();
        for (Identifier id : registry.keySet()) {
            Holder.Reference<Enchantment> entry = registry.get(id).orElse(null);
            if (entry == null) continue;
            Enchantment enchantment = entry.value();
            boolean supported = target.isEmpty() || target.getItem() == net.minecraft.world.item.Items.BOOK
                    || target.getItem() == net.minecraft.world.item.Items.ENCHANTED_BOOK
                    || enchantment.isSupportedItem(target);
            if (!supported && "minecraft".equals(id.getNamespace())) {
                supported = vanillaSupportsTarget(id, target);
            }
            result.add(new EnchantmentInfo(id.toString(), Enchantment.getFullname(entry, 1).getString(),
                    enchantment.getMinLevel(), enchantment.getMaxLevel(), supported));
        }
        return sorted(result);
    }

    /** Vanilla remains searchable from the global editor even when no world registry is connected. */
    @SuppressWarnings("unchecked")
    private static List<EnchantmentInfo> vanillaFallback(ItemStack target) {
        List<EnchantmentInfo> result = new ArrayList<>();
        for (var field : Enchantments.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !ResourceKey.class.isAssignableFrom(field.getType())) continue;
            try {
                if (!field.canAccess(null) && !field.trySetAccessible()) continue;
                ResourceKey<Enchantment> key = (ResourceKey<Enchantment>) field.get(null);
                Identifier id = key.identifier();
                int[] levels = vanillaLevels(id);
                String name = Component.translatable("enchantment." + id.getNamespace() + "." + id.getPath()).getString();
                result.add(new EnchantmentInfo(id.toString(), name, levels[0], levels[1],
                        vanillaSupportsTarget(id, target)));
            } catch (IllegalAccessException ignored) { }
        }
        return sorted(result);
    }

    private static int[] vanillaLevels(Identifier id) {
        String path = "data/" + id.getNamespace() + "/enchantment/" + id.getPath() + ".json";
        try (var input = EnchantmentEditorScreen.class.getClassLoader().getResourceAsStream(path)) {
            if (input == null) return new int[]{1, 1};
            try (var reader = new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8)) {
                var json = JsonParser.parseReader(reader).getAsJsonObject();
                int min = json.has("min_level") ? json.get("min_level").getAsInt() : 1;
                int max = json.has("max_level") ? json.get("max_level").getAsInt() : 1;
                return new int[]{Math.max(1, min), Math.max(min, max)};
            }
        } catch (Exception ignored) { return new int[]{1, 1}; }
    }

    static boolean vanillaSupportsTarget(Identifier enchantmentId, ItemStack target) {
        if (target == null || target.isEmpty()) return false;
        if (target.getItem() == Items.BOOK || target.getItem() == Items.ENCHANTED_BOOK) return true;
        Identifier itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(target.getItem());
        JsonObject enchantment = readResourceJson("data/" + enchantmentId.getNamespace()
                + "/enchantment/" + enchantmentId.getPath() + ".json");
        return enchantment != null && enchantment.has("supported_items")
                && itemSelectorMatches(enchantment.get("supported_items"), target, itemId, new HashSet<>());
    }

    private static boolean itemSelectorMatches(JsonElement selector, ItemStack target,
                                               Identifier itemId, Set<String> visitedTags) {
        if (selector == null || selector.isJsonNull()) return false;
        if (selector.isJsonArray()) {
            for (JsonElement value : selector.getAsJsonArray()) {
                if (itemSelectorMatches(value, target, itemId, visitedTags)) return true;
            }
            return false;
        }
        if (selector.isJsonObject()) {
            JsonElement id = selector.getAsJsonObject().get("id");
            return id != null && itemSelectorMatches(id, target, itemId, visitedTags);
        }
        if (!selector.isJsonPrimitive()) return false;
        String value = selector.getAsString();
        if (!value.startsWith("#")) return value.equals(itemId.toString());
        Identifier tagId = Identifier.tryParse(value.substring(1));
        return tagId != null && itemTagContains(tagId, target, itemId, visitedTags);
    }

    private static boolean itemTagContains(Identifier tagId, ItemStack target,
                                           Identifier itemId, Set<String> visitedTags) {
        TagKey<Item> runtimeTag = TagKey.create(Registries.ITEM, tagId);
        if (target.typeHolder().is(runtimeTag)) return true;
        if (!visitedTags.add(tagId.toString())) return false;
        for (JsonObject tag : readResourceJsonObjects("data/" + tagId.getNamespace() + "/tags/item/"
                + tagId.getPath() + ".json")) {
            if (!tag.has("values") || !tag.get("values").isJsonArray()) continue;
            for (JsonElement value : tag.getAsJsonArray("values")) {
                if (itemSelectorMatches(value, target, itemId, visitedTags)) return true;
            }
        }
        return false;
    }

    /** Class paths can contain one contribution per mod for the same additive item tag. */
    private static List<JsonObject> readResourceJsonObjects(String path) {
        List<JsonObject> result = new ArrayList<>();
        try {
            Enumeration<java.net.URL> resources = EnchantmentEditorScreen.class.getClassLoader().getResources(path);
            while (resources.hasMoreElements()) {
                try (var input = resources.nextElement().openStream();
                     var reader = new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8)) {
                    result.add(JsonParser.parseReader(reader).getAsJsonObject());
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
        return result;
    }

    private static JsonObject readResourceJson(String path) {
        try (var input = EnchantmentEditorScreen.class.getClassLoader().getResourceAsStream(path)) {
            if (input == null) return null;
            try (var reader = new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        } catch (Exception ignored) { return null; }
    }

    private static List<EnchantmentInfo> sorted(List<EnchantmentInfo> result) {
        result.sort(Comparator.comparing(EnchantmentInfo::id, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(result);
    }

    static boolean isNormallyEnchantable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() == Items.BOOK || stack.getItem() == Items.ENCHANTED_BOOK) return true;
        return stack.isEnchantable()
                || stack.typeHolder().is(ItemTags.ARMOR_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.WEAPON_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.MELEE_WEAPON_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.MINING_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.MINING_LOOT_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.FISHING_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.TRIDENT_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.BOW_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.CROSSBOW_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.EQUIPPABLE_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.DURABILITY_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.VANISHING_ENCHANTABLE)
                || stack.typeHolder().is(ItemTags.MACE_ENCHANTABLE);
    }

    private static void ensureWeights(EnchantmentDefinition definition, int levels) {
        while (definition.level_weights.size() < levels) definition.level_weights.add(0);
        while (definition.level_weights.size() > levels) definition.level_weights.removeLast();
    }

    private static int parseInt(String text, int min, int max) {
        try { return Math.max(min, Math.min(max, Integer.parseInt(text))); }
        catch (RuntimeException ignored) { return min; }
    }

    private static double parseDouble(String text, double min, double max) {
        try { return Math.max(min, Math.min(max, Double.parseDouble(text))); }
        catch (RuntimeException ignored) { return min; }
    }

    private void panel(GuiGraphicsExtractor context, int x, int y, int width, int height) {
        context.fill(x, y, x + width, y + height, 0x99141A20);
        context .outline(x, y, width, height, 0xFF40506A);
    }

    private String ellipsize(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private record EnchantmentInfo(String id, String name, int minLevel, int maxLevel,
                                   boolean supportsTarget) { }
}


package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import com.google.gson.JsonParser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.zazac1.customloottables.EnchantmentDefinition;
import fr.zazac1.customloottables.LootEntryDefinition;
import net.minecraft.client.Minecraft;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import fr.zazac1.customloottables.client.compat.Tooltip;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.Item;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.registry.Registry;

import net.minecraft.tags.ItemTags;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;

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
    private List<EnchantmentInfo> filteredCache = Java8.list();

    EnchantmentEditorScreen(Screen parent, LootEntryDefinition entry) {
        super(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.title"));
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
    private int detailsY() { return listTop() + selectedListRows() * ROW + 4; }
    private int chanceY() { return detailsY() + 22; }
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
        searchField = new EditBox(font, leftX() + 8, TOP + 10, panelW() - 16, 20,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.search"));
        searchField .setHint(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.search"));
        searchField .setValue(query);
        searchField .setResponder(value -> { query = value; availableScroll = 0; });
        addRenderableWidget(searchField);

        addRenderableWidget(Button.builder(compatibilityButtonText(), button -> {
                    onlyCompatible = !onlyCompatible;
                    availableScroll = 0;
                    button.setMessage(compatibilityButtonText());
                }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.compatibility_filter_help")))
                 .bounds(leftX() + 8, TOP + 34, panelW() - 16, 18).build());

        addRenderableWidget(Button.builder(vanillaButtonText(), button -> {
                    syncFields();
                    disableVanilla = !disableVanilla;
                    rebuildWidgets();
                }).tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.disable_vanilla_help")))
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
            addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.remove"),
                            button -> removeSelected())
                    .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.remove_help")))
                     .bounds(rightX() + panelW() - 92, detailsY(), 76, 18).build());
        } else chanceField = null;

        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.cancel"),
                        button -> minecraft.setScreen(parent))
                 .bounds(width / 2 - 102, height - 22, 98, 18).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.save"),
                        button -> save())
                 .bounds(width / 2 + 4, height - 22, 98, 18).build());
        addLegacyRenderable((context, mouseX, mouseY, delta) -> {
            CustomLootTableSprites.draw(context, CustomLootTableSprites.EYE,
                    leftX() + 10, TOP + 35, 16, 16);
            context.renderItem(ClientLootStacks.stack(Items.ENCHANTED_BOOK), rightX() + 10, TOP + 12);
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
        EditBox field = new ValidatedEditBox(font, x, y, width, 20, new net.minecraft.util.text.StringTextComponent(""),
                text -> text.isEmpty() || text.chars().allMatch(Character::isDigit));
        field.setMaxLength(5);
        field .setValue(Integer.toString(value));
        addRenderableWidget(field);
        return field;
    }

    private EditBox decimalField(int x, int y, int width, double value) {
        EditBox field = new ValidatedEditBox(font, x, y, width, 20, new net.minecraft.util.text.StringTextComponent(""),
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
        minecraft.setScreen(parent);
    }

    private ITextComponent vanillaButtonText() {
        return new net.minecraft.util.text.TranslationTextComponent(disableVanilla
                ? "customloottables.enchantments.vanilla_disabled"
                : "customloottables.enchantments.vanilla_enabled");
    }

    private ITextComponent compatibilityButtonText() {
        return new net.minecraft.util.text.TranslationTextComponent(onlyCompatible
                ? "customloottables.enchantments.compatible_only"
                : "customloottables.enchantments.show_all");
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        panel(context, leftX(), TOP, panelW(), bottom() - TOP);
        panel(context, rightX(), TOP, panelW(), bottom() - TOP);
        context.fill(leftX() + 3, listTop() - 2, leftX() + panelW() - 3, availableBottom(), 0x6610151A);
        context .renderOutline(leftX() + 3, listTop() - 2, panelW() - 6,
                availableBottom() - listTop() + 2, 0xFF31465A);
        context.fill(rightX() + 3, listTop() - 2, rightX() + panelW() - 3,
                listTop() + selectedListRows() * ROW, 0x6610151A);
        context .renderOutline(rightX() + 3, listTop() - 2, panelW() - 6,
                selectedListRows() * ROW + 2, 0xFF31465A);
        context.fill(rightX() + 3, detailsY() - 7, rightX() + panelW() - 3, bottom() - 3, 0x44202A35);
        context .renderOutline(rightX() + 3, detailsY() - 7, panelW() - 6,
                bottom() - detailsY() + 4, 0xFF31465A);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        drawEditedItemBadge(context, mouseX, mouseY);
        if (width < 480) {
            int titleX = Math.max(130, Math.min(250, width / 3)) + 34;
            context.drawString(font, ellipsize(title.getString(), width - titleX - 32), titleX, 10, ScreenStyle.TEXT);
            context.renderItem(ClientLootStacks.stack(Items.ENCHANTED_BOOK), titleX - 20, 6);
        } else {
            context.drawCenteredString(font, title, width / 2, 10, ScreenStyle.TEXT);
            context.renderItem(ClientLootStacks.stack(Items.ENCHANTED_BOOK), width / 2 - font.width(title) / 2 - 22, 3);
        }
        List<EnchantmentInfo> available = filtered();
        context .drawString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.available_count", available.size()),
                leftX() + 4, TOP - 14, 0xFFEECC77);
        context .drawString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.selected_count", working.size()),
                rightX() + 4, TOP - 14, 0xFF8FC7E8);
        context.drawString(font, ellipsize(
                new net.minecraft.util.text.TranslationTextComponent(target.detected_enchantment_functions.isEmpty()
                                ? "customloottables.enchantments.detected_none"
                                : "customloottables.enchantments.detected_count",
                        target.detected_enchantment_functions.size()).getString(), panelW() - 16),
                rightX() + 8, TOP + 34, ScreenStyle.MUTED);

        availableScroll = Math.min(availableScroll, Math.max(0, available.size() - visibleAvailable()));
        int availableEnd = Math.min(available.size(), availableScroll + visibleAvailable());
        for (int index = availableScroll; index < availableEnd; index++) {
            EnchantmentInfo info = available.get(index);
            int y = listTop() + (index - availableScroll) * ROW;
            boolean hovered = mouseX >= leftX() + 3 && mouseX < availableScrollbarX()
                    && mouseY >= y && mouseY < y + ROW - 1;
            context.fill(leftX() + 3, y, availableScrollbarX(), y + ROW - 1,
                    hovered ? 0x66335588 : ((index & 1) == 0 ? 0x5510151A : 0x5520272E));
            context .drawString(font, info.supportsTarget() ? "✓" : "!",
                    leftX() + 6, y + 5, info.supportsTarget() ? ScreenStyle.GREEN : 0xFFFFAA33);
            context .drawString(font, ellipsize(info.id(), panelW() - 40),
                    leftX() + 19, y + 5, info.supportsTarget() ? ScreenStyle.TEXT : 0xFFB8B8B8);
        }
        if (catalogue.isEmpty()) context .drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.catalogue_unavailable"),
                leftX() + panelW() / 2, listTop() + 24, ScreenStyle.RED);
        else if (available.isEmpty()) context .drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.no_search_result"),
                leftX() + panelW() / 2, listTop() + 24, ScreenStyle.MUTED);
        RecipeStyleScrollBar.draw(context, availableScrollbarX(), listTop(),
                visibleAvailable() * ROW, availableScroll, availableMaxScroll(), draggingAvailableScrollbar);
        ITextComponent scrollStatus = new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.scroll_status",
                available.isEmpty() ? 0 : availableScroll + 1, Math.min(available.size(), availableScroll + visibleAvailable()), available.size());
        context.drawString(font, ellipsize(scrollStatus.getString(), panelW() - 12), leftX() + 6, bottom() - 13, ScreenStyle.MUTED);
        if (inside(mouseX, mouseY, leftX(), bottom() - 16, panelW(), 16)) drawWrappedTooltip(context, Java8.list(scrollStatus), mouseX, mouseY);


        selectedScroll = Math.min(selectedScroll, Math.max(0, working.size() - selectedListRows()));
        int selectedEnd = Math.min(working.size(), selectedScroll + selectedListRows());
        for (int index = selectedScroll; index < selectedEnd; index++) {
            EnchantmentDefinition definition = working.get(index);
            EnchantmentInfo info = info(definition.enchantment_id);
            int y = listTop() + (index - selectedScroll) * ROW;
            boolean compatible = info != null && info.supportsTarget();
            context.fill(rightX() + 3, y, selectedScrollbarX(), y + ROW - 1,
                    index == selected ? 0xAA335588 : ((index & 1) == 0 ? 0x5510151A : 0x5520272E));
            context .drawString(font, compatible ? "✓" : "!", rightX() + 6, y + 5,
                    compatible ? ScreenStyle.GREEN : 0xFFFFAA33);
            context .drawString(font,
                    ellipsize(definition.enchantment_id, panelW() - 40),
                    rightX() + 19, y + 5, ScreenStyle.TEXT);
        }
        RecipeStyleScrollBar.draw(context, selectedScrollbarX(), listTop(), selectedListRows() * ROW,
                selectedScroll, selectedMaxScroll(), draggingSelectedScrollbar);

        if (selected >= 0 && selected < working.size()) {
            EnchantmentDefinition definition = working.get(selected);
            context .drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.chance"),
                    rightX() + 8, chanceY() + 6, ScreenStyle.MUTED);
            for (int index = 0; index < levelFields.size(); index++) {
                int level = levelScroll + index + 1;
                context .drawString(font,
                        ellipsize(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.level_weight", level).getString(), levelFieldX() - rightX() - 16),
                        rightX() + 8, chanceY() + 34 + index * 24, ScreenStyle.MUTED);
            }
            RecipeStyleScrollBar.draw(context, levelScrollbarX(), chanceY() + 28,
                    visibleLevels() * 24, levelScroll, levelMaxScroll(), draggingLevelScrollbar);
            if (definition.enabledLevelCount() == 0) context .drawCenteredString(font,
                    new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.zero_warning"),
                    rightX() + panelW() / 2, bottom() - 30, ScreenStyle.RED);
        } else context .drawCenteredString(font,
                new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.empty"),
                rightX() + panelW() / 2, detailsY(), ScreenStyle.MUTED);

        drawWarningReminder(context, mouseX, mouseY);
        drawCompatibilityTooltip(context, mouseX, mouseY, available);
        drawTechnicalTooltip(context, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;
        if (RecipeStyleScrollBar.hit(mouseX, mouseY, availableScrollbarX(), listTop(),
                visibleAvailable() * ROW, availableMaxScroll())) {
            draggingAvailableScrollbar = true;
            availableScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listTop(),
                    visibleAvailable() * ROW, availableMaxScroll());
            return true;
        }
        if (RecipeStyleScrollBar.hit(mouseX, mouseY, selectedScrollbarX(), listTop(),
                selectedListRows() * ROW, selectedMaxScroll())) {
            draggingSelectedScrollbar = true;
            selectedScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listTop(),
                    selectedListRows() * ROW, selectedMaxScroll());
            return true;
        }
        if (RecipeStyleScrollBar.hit(mouseX, mouseY, levelScrollbarX(), chanceY() + 28,
                visibleLevels() * 24, levelMaxScroll())) {
            draggingLevelScrollbar = true;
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
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        int direction = -(int) Math.signum(amount);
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
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingAvailableScrollbar) {
            availableScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listTop(),
                    visibleAvailable() * ROW, availableMaxScroll());
            return true;
        }
        if (draggingSelectedScrollbar) {
            selectedScroll = RecipeStyleScrollBar.valueFromMouse(mouseY, listTop(),
                    selectedListRows() * ROW, selectedMaxScroll());
            return true;
        }
        if (draggingLevelScrollbar) {
            updateLevelScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingAvailableScrollbar = false;
        draggingSelectedScrollbar = false;
        draggingLevelScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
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
                + working.stream().map(value -> value.enchantment_id).collect(java.util.stream.Collectors.toList()).hashCode();
        if (key.equals(filteredCacheKey)) return filteredCache;
        String lowered = searchable(query);
        filteredCache = catalogue.stream()
                .filter(info -> working.stream().noneMatch(existing -> existing.enchantment_id.equals(info.id())))
                .filter(info -> lowered.isEmpty() || searchable(info.id()).contains(lowered)
                        || searchable(info.name()).contains(lowered))
                .filter(info -> !onlyCompatible || info.supportsTarget())
                .sorted(Comparator.comparing(EnchantmentInfo::supportsTarget).reversed()
                        .thenComparing(EnchantmentInfo::id, String.CASE_INSENSITIVE_ORDER))
                .collect(java.util.stream.Collectors.toList());
        filteredCacheKey = key;
        return filteredCache;
    }

    static String searchable(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private void drawWarningReminder(GuiGraphics context, int mouseX, int mouseY) {
        if (normallyEnchantable) return;
        int x = width - 28;
        int y = 6;
        context.fill(x, y, x + 20, y + 20, 0xAA4A3210);
        context .renderOutline(x, y, 20, 20, 0xFFFFAA33);
        context .drawCenteredString(font, "!", x + 10, y + 6, 0xFFFFAA33);
        if (inside(mouseX, mouseY, x, y, 20, 20)) {
            drawWrappedTooltip(context,
                    Java8.list(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.warning_reminder")),
                    mouseX, mouseY);
        }
    }

    private void drawEditedItemBadge(GuiGraphics context, int mouseX, int mouseY) {
        int x = 6;
        int y = 4;
        int badgeWidth = Math.max(130, Math.min(250, width / 3));
        context.fill(x, y, x + badgeWidth, y + 24, 0x99141A20);
        context .renderOutline(x, y, badgeWidth, 24, 0xFF40506A);
        if (!targetStack.isEmpty()) context .renderItem(targetStack, x + 4, y + 4);
        String itemName = target.custom_item_name == null || target.custom_item_name.trim().isEmpty()
                ? (targetStack.isEmpty() ? target.item_id : targetStack.getHoverName().getString())
                : target.custom_item_name;
        context .drawString(font,
                ellipsize(new net.minecraft.util.text.TranslationTextComponent("customloottables.enchantments.editing_item", itemName).getString(),
                        badgeWidth - 28), x + 24, y + 3, ScreenStyle.TEXT);
        context .drawString(font, ellipsize(target.item_id, badgeWidth - 28),
                x + 24, y + 13, ScreenStyle.MUTED);
        if (inside(mouseX, mouseY, x, y, badgeWidth, 24)) {
            drawProgressiveItemTooltip(context, Java8.list(new net.minecraft.util.text.StringTextComponent(itemName), new net.minecraft.util.text.StringTextComponent(target.item_id)),
                    mouseX, mouseY);
        }
    }

    private void drawTechnicalTooltip(GuiGraphics context, int mouseX, int mouseY) {
        if (selected < 0 || selected >= working.size()) return;
        if (inside(mouseX, mouseY, rightX() + 6, chanceY(), 80, 20)) {
            drawWrappedTooltip(context,
                    Java8.list(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.enchantments.chance")), mouseX, mouseY);
            return;
        }
        for (int index = 0; index < levelFields.size(); index++) {
            if (inside(mouseX, mouseY, rightX() + 6, chanceY() + 28 + index * 24, 104, 20)) {
                drawWrappedTooltip(context,
                        Java8.list(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.enchantments.level_weight")),
                        mouseX, mouseY);
                return;
            }
        }
    }

    private void drawCompatibilityTooltip(GuiGraphics context, int mouseX, int mouseY,
                                          List<EnchantmentInfo> available) {
        if (inside(mouseX, mouseY, leftX() + 3, listTop(), panelW() - 17,
                visibleAvailable() * ROW)) {
            int row = ((int) mouseY - listTop()) / ROW;
            int index = availableScroll + row;
            if (index >= 0 && index < available.size()) {
                EnchantmentInfo info = available.get(index);
                drawWrappedTooltip(context, Java8.list(new net.minecraft.util.text.TranslationTextComponent(info.supportsTarget()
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
        return fromRegistry(net.minecraft.util.registry.Registry.ENCHANTMENT, target);
    }

    static List<String> enchantmentIds() {
        return loadCatalogue(ItemStack.EMPTY).stream().map(EnchantmentInfo::id).collect(java.util.stream.Collectors.toList());
    }

    /** Resolves loot-function options even before a world registry has been connected. */
    static List<String> lootFunctionEnchantments(String selector, String itemId, boolean onlyCompatible) {
        ResourceLocation parsedItem = ResourceLocation.tryParse(itemId == null ? "" : itemId);
        ItemStack target = ClientLootStacks.stack(parsedItem);
        String normalizedSelector = selector == null ? "" : selector.trim();
        return loadCatalogue(target).stream()
                .filter(info -> !onlyCompatible || info.supportsTarget())
                .filter(info -> enchantmentSelectorMatches(normalizedSelector, info.id(), new HashSet<>()))
                .map(EnchantmentInfo::id)
                .sorted()
                .collect(java.util.stream.Collectors.toList());
    }

    private static boolean enchantmentSelectorMatches(String selector, String enchantmentId,
                                                       Set<String> visitedTags) {
        if (selector.trim().isEmpty()) return true;
        if (!selector.startsWith("#")) return selector.equals(enchantmentId);
        ResourceLocation tagId = ResourceLocation.tryParse(selector.substring(1));
        if (tagId == null || !visitedTags.add(tagId.toString())) return false;
        ResourceLocation enchantmentIdentifier = ResourceLocation.tryParse(enchantmentId);
        if (enchantmentIdentifier != null && runtimeEnchantmentIsInTag(enchantmentIdentifier, tagId)) return true;
        String path = "data/" + tagId.getNamespace() + "/tags/enchantment/" + tagId.getPath() + ".json";
        List<JsonObject> tagDocuments = new ArrayList<>(readResourceJsonObjects(path));
        tagDocuments.addAll(readResourceJsonObjects("data/" + tagId.getNamespace() + "/tags/enchantments/" + tagId.getPath() + ".json"));
        for (JsonObject tag : tagDocuments) {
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

    private static boolean runtimeEnchantmentIsInTag(ResourceLocation enchantmentId, ResourceLocation tagId) {
        Enchantment enchantment = Registry.ENCHANTMENT.get(enchantmentId);
        net.minecraft.tags.ITag<Enchantment> tag = fr.zazac1.customloottables.LegacyWorldgenSelectors.nativeTag(net.minecraft.tags.TagCollectionManager.getInstance(), net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS, tagId);
        return enchantment != null && tag != null && tag.contains(enchantment);
    }

    private static List<EnchantmentInfo> fromRegistry(Registry<Enchantment> registry, ItemStack target) {
        List<EnchantmentInfo> result = new ArrayList<>();
        for (ResourceLocation id : registry.keySet()) {
            Enchantment enchantment = registry.get(id);
            if (enchantment == null) continue;
            boolean supported = target.isEmpty() || target.getItem() == net.minecraft.item.Items.BOOK
                    || target.getItem() == net.minecraft.item.Items.ENCHANTED_BOOK
                    || enchantment.canEnchant(target);
            result.add(new EnchantmentInfo(id.toString(), enchantment.getFullname(1).getString(),
                    enchantment.getMinLevel(), enchantment.getMaxLevel(), supported));
        }
        return sorted(result);
    }

    /** Vanilla remains searchable from the global editor even when no world registry is connected. */
    @SuppressWarnings("unchecked")
    private static List<EnchantmentInfo> vanillaFallback(ItemStack target) {
        List<EnchantmentInfo> result = new ArrayList<>();
        for (var field : Enchantments.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !RegistryKey.class.isAssignableFrom(field.getType())) continue;
            try {
                if (!field.isAccessible()) field.setAccessible(true);
                RegistryKey<Enchantment> key = (RegistryKey<Enchantment>) field.get(null);
                ResourceLocation id = key.location();
                int[] levels = vanillaLevels(id);
                String name = new net.minecraft.util.text.TranslationTextComponent("enchantment." + id.getNamespace() + "." + id.getPath()).getString();
                result.add(new EnchantmentInfo(id.toString(), name, levels[0], levels[1],
                        vanillaSupportsTarget(id, target)));
            } catch (IllegalAccessException ignored) { }
        }
        return sorted(result);
    }

    private static int[] vanillaLevels(ResourceLocation id) {
        String path = "data/" + id.getNamespace() + "/enchantment/" + id.getPath() + ".json";
        try (var input = EnchantmentEditorScreen.class.getClassLoader().getResourceAsStream(path)) {
            if (input == null) return new int[]{1, 1};
            try (var reader = new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8)) {
                var json = new JsonParser().parse(reader).getAsJsonObject();
                int min = json.has("min_level") ? json.get("min_level").getAsInt() : 1;
                int max = json.has("max_level") ? json.get("max_level").getAsInt() : 1;
                return new int[]{Math.max(1, min), Math.max(min, max)};
            }
        } catch (Exception ignored) { return new int[]{1, 1}; }
    }

    static boolean vanillaSupportsTarget(ResourceLocation enchantmentId, ItemStack target) {
        if (target == null || target.isEmpty()) return false;
        if (target.getItem() == Items.BOOK || target.getItem() == Items.ENCHANTED_BOOK) return true;
        ResourceLocation itemId = net.minecraft.util.registry.Registry.ITEM.getKey(target.getItem());
        JsonObject enchantment = readResourceJson("data/" + enchantmentId.getNamespace()
                + "/enchantment/" + enchantmentId.getPath() + ".json");
        return enchantment != null && enchantment.has("supported_items")
                && itemSelectorMatches(enchantment.get("supported_items"), target, itemId, new HashSet<>());
    }

    private static boolean itemSelectorMatches(JsonElement selector, ItemStack target,
                                               ResourceLocation itemId, Set<String> visitedTags) {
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
        ResourceLocation tagId = ResourceLocation.tryParse(value.substring(1));
        return tagId != null && itemTagContains(tagId, target, itemId, visitedTags);
    }

    private static boolean itemTagContains(ResourceLocation tagId, ItemStack target,
                                           ResourceLocation itemId, Set<String> visitedTags) {
        net.minecraft.tags.ITag<Item> runtimeTag = ItemTags.getAllTags().getTag(tagId);
        if (runtimeTag != null && target.getItem().is(runtimeTag)) return true;
        if (!visitedTags.add(tagId.toString())) return false;
        for (JsonObject tag : readResourceJsonObjects("data/" + tagId.getNamespace() + "/tags/items/"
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
                    result.add(new JsonParser().parse(reader).getAsJsonObject());
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
        return result;
    }

    private static JsonObject readResourceJson(String path) {
        try (var input = EnchantmentEditorScreen.class.getClassLoader().getResourceAsStream(path)) {
            if (input == null) return null;
            try (var reader = new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8)) {
                return new JsonParser().parse(reader).getAsJsonObject();
            }
        } catch (Exception ignored) { return null; }
    }

    private static List<EnchantmentInfo> sorted(List<EnchantmentInfo> result) {
        result.sort(Comparator.comparing(EnchantmentInfo::id, String.CASE_INSENSITIVE_ORDER));
        return Java8.listCopy(result);
    }

    static boolean isNormallyEnchantable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() == Items.BOOK || stack.getItem() == Items.ENCHANTED_BOOK) return true;
        return stack.isEnchantable();
    }

    private static void ensureWeights(EnchantmentDefinition definition, int levels) {
        while (definition.level_weights.size() < levels) definition.level_weights.add(0);
        while (definition.level_weights.size() > levels) definition.level_weights.remove(definition.level_weights.size() - 1);
    }

    private static int parseInt(String text, int min, int max) {
        try { return Math.max(min, Math.min(max, Integer.parseInt(text))); }
        catch (RuntimeException ignored) { return min; }
    }

    private static double parseDouble(String text, double min, double max) {
        try { return Math.max(min, Math.min(max, Double.parseDouble(text))); }
        catch (RuntimeException ignored) { return min; }
    }

    private void panel(GuiGraphics context, int x, int y, int width, int height) {
        context.fill(x, y, x + width, y + height, 0x99141A20);
        context .renderOutline(x, y, width, height, 0xFF40506A);
    }

    private String ellipsize(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @com.github.bsideup.jabel.Desugar
    private record EnchantmentInfo(String id, String name, int minLevel, int maxLevel,
                                   boolean supportsTarget) { }
}

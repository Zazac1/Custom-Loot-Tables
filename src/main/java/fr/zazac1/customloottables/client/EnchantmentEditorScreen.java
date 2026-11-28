package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.EnchantmentDefinition;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import org.lwjgl.glfw.GLFW;

/** Searchable vanilla/modded enchantment editor with per-level weights. */
final class EnchantmentEditorScreen extends StyledScreen {
    private final Screen parent;
    private final LootEntryDefinition target;
    private final List<EnchantmentDefinition> working = new ArrayList<>();
    private EditBox enchantmentField;
    private EditBox chanceField;
    private EditBox weightsField;
    private int selected = -1;
    private boolean disableVanilla;
    private String error = "";

    EnchantmentEditorScreen(Screen parent, LootEntryDefinition target) {
        super(new TranslationTextComponent("customloottables.enchantments.title"));
        this.parent = parent;
        this.target = target;
        target.enchantments.forEach(value -> working.add(value.copy()));
        disableVanilla = target.disable_vanilla_enchantments;
        if (!working.isEmpty()) selected = 0;
    }

    @Override
    protected void init() {
        int left = Math.max(12, width / 2 - 250);
        int panelWidth = Math.min(500, width - 24);
        EnchantmentDefinition current = current();

        enchantmentField = field(left, 82, panelWidth, current == null ? "" : current.enchantment_id, 256);
        chanceField = field(left, 120, panelWidth / 2 - 3,
                current == null ? "100" : Double.toString(current.chance), 8);
        weightsField = field(left + panelWidth / 2 + 3, 120, panelWidth / 2 - 3,
                current == null ? "1" : joinWeights(current.level_weights), 128);

        addRenderableWidget(Button.builder(new StringTextComponent("<"), button -> select(selected - 1))
                .bounds(left, 154, 44, 20).build()).active = selected > 0;
        addRenderableWidget(Button.builder(new StringTextComponent(">"), button -> select(selected + 1))
                .bounds(left + 50, 154, 44, 20).build()).active = selected >= 0 && selected + 1 < working.size();
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.enchantments.button"), button -> addOrUpdate())
                .bounds(left + 100, 154, panelWidth / 2 - 53, 20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.enchantments.remove"), button -> remove())
                .bounds(left + panelWidth / 2 + 3, 154, panelWidth / 2 - 3, 20).build()).active = selected >= 0;

        addRenderableWidget(Button.builder(new TranslationTextComponent(disableVanilla
                        ? "customloottables.enchantments.vanilla_disabled"
                        : "customloottables.enchantments.vanilla_enabled"), button -> {
                    syncCurrent(false);
                    disableVanilla = !disableVanilla;
                    rebuildWidgets();
                }).bounds(left, 184, panelWidth, 20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.button.cancel"), button -> onClose())
                .bounds(width / 2 - 104, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.button.save"), button -> save())
                .bounds(width / 2 + 4, height - 28, 100, 20).build());
    }

    private EditBox field(int x, int y, int fieldWidth, String value, int maxLength) {
        EditBox field = new EditBox(font, x, y, fieldWidth, 20, new StringTextComponent(""));
        field.setMaxLength(maxLength);
        field.setValue(value == null ? "" : value);
        addRenderableWidget(field);
        return field;
    }

    private EnchantmentDefinition current() {
        return selected >= 0 && selected < working.size() ? working.get(selected) : null;
    }

    private void select(int index) {
        syncCurrent(false);
        selected = Math.max(0, Math.min(index, working.size() - 1));
        rebuildWidgets();
    }

    private void addOrUpdate() {
        String id = enchantmentField.getValue().trim();
        if (!validEnchantment(id)) {
            error = new TranslationTextComponent("customloottables.enchantments.no_search_result").getString();
            return;
        }
        EnchantmentDefinition definition = current();
        if (definition == null) {
            definition = new EnchantmentDefinition();
            working.add(definition);
            selected = working.size() - 1;
        }
        definition.enchantment_id = id;
        definition.chance = parseChance(chanceField.getValue());
        definition.level_weights = parseWeights(weightsField.getValue());
        error = "";
        rebuildWidgets();
    }

    private void syncCurrent(boolean validate) {
        EnchantmentDefinition definition = current();
        if (definition == null || enchantmentField == null) return;
        String id = enchantmentField.getValue().trim();
        if (!validate || validEnchantment(id)) definition.enchantment_id = id;
        definition.chance = parseChance(chanceField.getValue());
        definition.level_weights = parseWeights(weightsField.getValue());
    }

    private void remove() {
        if (selected < 0 || selected >= working.size()) return;
        working.remove(selected);
        selected = working.isEmpty() ? -1 : Math.min(selected, working.size() - 1);
        error = "";
        rebuildWidgets();
    }

    private void save() {
        syncCurrent(true);
        for (EnchantmentDefinition definition : working) {
            if (!validEnchantment(definition.enchantment_id) || definition.enabledLevelCount() == 0) {
                error = new TranslationTextComponent("customloottables.enchantments.zero_warning").getString();
                return;
            }
        }
        target.enchantments.clear();
        working.forEach(value -> target.enchantments.add(value.copy()));
        target.disable_vanilla_enchantments = disableVanilla;
        minecraft.setScreen(parent);
    }

    private static boolean validEnchantment(String value) {
        try {
            ResourceLocation id = new ResourceLocation(value);
            return Registry.ENCHANTMENT.containsKey(id);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static double parseChance(String value) {
        try { return Math.max(0.0D, Math.min(100.0D, Double.parseDouble(value))); }
        catch (RuntimeException ignored) { return 100.0D; }
    }

    private static List<Integer> parseWeights(String value) {
        List<Integer> weights = new ArrayList<>();
        for (String part : value.split(",")) {
            try { weights.add(Math.max(0, Integer.parseInt(part.trim()))); }
            catch (RuntimeException ignored) { }
        }
        if (weights.isEmpty()) weights.add(1);
        return weights;
    }

    private static String joinWeights(List<Integer> weights) {
        if (weights == null || weights.isEmpty()) return "1";
        StringBuilder result = new StringBuilder();
        for (Integer weight : weights) {
            if (result.length() > 0) result.append(',');
            result.append(weight == null ? 0 : weight);
        }
        return result.toString();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_TAB && enchantmentField != null && enchantmentField.isFocused()) {
            List<String> matches = ConditionSuggestionCatalog.matches(
                    ConditionSuggestionCatalog.values(ConditionSuggestionCatalog.Kind.ENCHANTMENT),
                    enchantmentField.getValue(), 1);
            if (!matches.isEmpty()) enchantmentField.setValue(matches.get(0));
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int left = Math.max(12, width / 2 - 250);
        context.drawCenteredString(font, title, width / 2, 14, ScreenStyle.TEXT);
        context.drawString(font, new TranslationTextComponent("customloottables.enchantments.editing_item",
                ClientLootStacks.fromEntry(target).getHoverName()), left, 38, ScreenStyle.TEXT);
        context.drawString(font, new TranslationTextComponent("customloottables.enchantments.selected_count", working.size()),
                left, 56, ScreenStyle.MUTED);
        context.drawString(font, new TranslationTextComponent("customloottables.enchantments.search"), left, 70, ScreenStyle.MUTED);
        context.drawString(font, new TranslationTextComponent("customloottables.enchantments.chance"), left, 108, ScreenStyle.MUTED);
        context.drawString(font, new TranslationTextComponent("customloottables.enchantments.level_weight", "1+"),
                left + Math.min(500, width - 24) / 2 + 3, 108, ScreenStyle.MUTED);
        if (!error.isEmpty()) context.drawCenteredString(font, new StringTextComponent(error), width / 2, 216, 0xFFFF5555);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}

package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import java.util.List;
import java.util.Locale;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.ItemStack;

final class LootEntryEditorScreen extends StyledScreen {
    private final Screen parent;
    private final LootTableDefinition table;
    private final LootEntryDefinition original;
    private final LootEntryDefinition draft;
    private EditBox itemField;
    private EditBox weightField;
    private EditBox minField;
    private EditBox maxField;
    private String error = "";

    LootEntryEditorScreen(Screen parent, LootTableDefinition table, LootEntryDefinition original) {
        super(new net.minecraft.util.text.TranslationTextComponent(original == null
                ? "customloottables.entry.create" : "customloottables.entry.edit"));
        this.parent = parent;
        this.table = table;
        this.original = original;
        this.draft = original == null ? new LootEntryDefinition() : original.copy();
    }

    @Override
    protected void init() {
        int left = width / 2 - 130;
        itemField = field(left, 44, 260, draft.item_id, 256);
        itemField.setResponder(value -> error = "");
        weightField = numberField(left, 88, 78, draft.weight);
        minField = numberField(left + 91, 88, 78, draft.min_count);
        maxField = numberField(left + 182, 88, 78, draft.max_count);
        weightField .setResponder(value -> draft.weight = parse(value, 1, 10_000));
        minField .setResponder(value -> {
            draft.min_count = parse(value, 1, 99);
            int typedMaximum = parse(maxField.getValue(), 1, 99);
            draft.max_count = Math.max(draft.min_count, typedMaximum);
            if (typedMaximum < draft.min_count) {
                maxField .setValue(Integer.toString(draft.min_count));
            }
        });
        maxField .setResponder(value ->
                draft.max_count = Math.max(draft.min_count, parse(value, 1, 99)));
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.cancel"),
                button -> onClose()) .bounds(width / 2 - 104, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(new net.minecraft.util.text.TranslationTextComponent("customloottables.button.save"),
                button -> save()) .bounds(width / 2 + 4, height - 28, 100, 20).build());
    }

    private EditBox field(int x, int y, int width, String value, int maxLength) {
        EditBox field = new EditBox(font, x, y, width, 20, new net.minecraft.util.text.StringTextComponent(""));
        field.setMaxLength(maxLength);
        field.setValue(value);
        addRenderableWidget(field);
        return field;
    }

    private EditBox numberField(int x, int y, int width, int value) {
        EditBox field = field(x, y, width, Integer.toString(value), 5);
        keepDigitsOnly(field);
        return field;
    }

    private static void keepDigitsOnly(EditBox field) {
        field.setResponder(text -> {
            String digits = text.chars().filter(Character::isDigit)
                    .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                    .toString();
            if (!digits.equals(text)) field.setValue(digits);
        });
    }

    private List<ResourceLocation> suggestions() {
        String query = itemField == null ? "" : itemField.getValue().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return Java8.list();
        return Registry.ITEM.keySet().stream()
                .filter(id -> id.toString().toLowerCase(Locale.ROOT).contains(query))
                .sorted()
                .limit(6)
                .collect(java.util.stream.Collectors.toList());
    }

    private void save() {
        ResourceLocation itemId = ResourceLocation.tryParse(itemField.getValue().trim());
        if (itemId == null || !Registry.ITEM.keySet().contains(itemId)) {
            error = new net.minecraft.util.text.TranslationTextComponent("customloottables.error.unknown_item").getString();
            return;
        }
        draft.item_id = itemId.toString();
        draft.weight = parse(weightField, 1, 10_000);
        draft.min_count = parse(minField, 1, 99);
        draft.max_count = Math.max(draft.min_count, parse(maxField, 1, 99));
        if (original == null) table.entries.add(draft);
        else {
            int index = table.entries.indexOf(original);
            if (index >= 0) table.entries.set(index, draft);
        }
        minecraft.setScreen(parent);
    }

    private static int parse(EditBox field, int min, int max) {
        return parse(field.getValue(), min, max);
    }

    private static int parse(String value, int min, int max) {
        try { return Math.max(min, Math.min(max, Integer.parseInt(value))); }
        catch (NumberFormatException ignored) { return min; }
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredString(font, title, width / 2, 16, ScreenStyle.TEXT);
        int left = width / 2 - 130;
        context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.item"), left, 32, ScreenStyle.MUTED);
        context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.weight"), left, 76, ScreenStyle.MUTED);
        context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.min"), left + 91, 76, ScreenStyle.MUTED);
        context.drawString(font, new net.minecraft.util.text.TranslationTextComponent("customloottables.entry.max"), left + 182, 76, ScreenStyle.MUTED);
        List<ResourceLocation> suggestions = suggestions();
        for (int i = 0; i < suggestions.size(); i++) {
            ResourceLocation id = suggestions.get(i);
            int y = 116 + i * 22;
            context.fill(left, y, left + 260, y + 20, 0x77000000);
            context.renderItem(ClientLootStacks.stack(id), left + 2, y + 2);
            context.drawString(font, id.toString(), left + 23, y + 6, ScreenStyle.TEXT);
        }
        if (!error.trim().isEmpty()) context.drawCenteredString(font, error, width / 2, height - 44, ScreenStyle.RED);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        int left = width / 2 - 130;
        int row = ((int) mouseY - 116) / 22;
        List<ResourceLocation> suggestions = suggestions();
        if (mouseX >= left && mouseX < left + 260 && mouseY >= 116 && row >= 0 && row < suggestions.size()) {
            itemField.setValue(suggestions.get(row).toString());
            return true;
        }
        return false;
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}

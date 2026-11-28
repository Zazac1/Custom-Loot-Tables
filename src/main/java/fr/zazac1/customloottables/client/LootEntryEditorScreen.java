package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.CustomRecipeItemBridge;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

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
        super(Component.translatable(original == null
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
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.cancel"),
                button -> onClose()).bounds(width / 2 - 104, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.save"),
                button -> save()).bounds(width / 2 + 4, height - 28, 100, 20).build());
    }

    private EditBox field(int x, int y, int width, String value, int maxLength) {
        EditBox field = new EditBox(font, x, y, width, 20, Component.empty());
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

    private List<Identifier> suggestions() {
        String query = itemField == null ? "" : itemField.getValue().strip().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return List.of();
        List<Identifier> result = new ArrayList<>(BuiltInRegistries.ITEM.keySet().stream()
                .filter(id -> id.toString().toLowerCase(Locale.ROOT).contains(query))
                .limit(6)
                .toList());
        CustomRecipeItemBridge.entries().stream().filter(entry -> (entry.reference() + " " + entry.name() + " " + entry.itemId()).toLowerCase(Locale.ROOT).contains(query))
                .map(entry -> Identifier.tryParse(entry.reference())).filter(java.util.Objects::nonNull)
                .limit(Math.max(0, 6 - result.size())).forEach(result::add);
        return result;
    }

    private void save() {
        String requested = itemField.getValue().strip();
        CustomRecipeItemBridge.Entry custom = CustomRecipeItemBridge.find(requested);
        Identifier itemId = Identifier.tryParse(requested);
        if (custom == null && (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId))) {
            error = Component.translatable("customloottables.error.unknown_item").getString();
            return;
        }
        if (custom != null) CustomRecipeItemBridge.copyTo(custom, draft);
        else {
            draft.item_id = itemId.toString(); draft.stack_data = ""; draft.custom_item_name = ""; draft.source_reference = "";
        }
        draft.weight = parse(weightField, 1, 10_000);
        draft.min_count = parse(minField, 1, 99);
        draft.max_count = Math.max(draft.min_count, parse(maxField, 1, 99));
        if (original == null) table.entries.add(draft);
        else {
            int index = table.entries.indexOf(original);
            if (index >= 0) table.entries.set(index, draft);
        }
        minecraft.gui.setScreen(parent);
    }

    private static int parse(EditBox field, int min, int max) {
        try { return Math.max(min, Math.min(max, Integer.parseInt(field.getValue()))); }
        catch (NumberFormatException ignored) { return min; }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        super.extractRenderState(context, mouseX, mouseY, delta);
        context.centeredText(font, title, width / 2, 16, ScreenStyle.TEXT);
        int left = width / 2 - 130;
        context.text(font, Component.translatable("customloottables.entry.item"), left, 32, ScreenStyle.MUTED);
        context.text(font, Component.translatable("customloottables.entry.weight"), left, 76, ScreenStyle.MUTED);
        context.text(font, Component.translatable("customloottables.entry.min"), left + 91, 76, ScreenStyle.MUTED);
        context.text(font, Component.translatable("customloottables.entry.max"), left + 182, 76, ScreenStyle.MUTED);
        List<Identifier> suggestions = suggestions();
        for (int i = 0; i < suggestions.size(); i++) {
            Identifier id = suggestions.get(i);
            int y = 116 + i * 22;
            context.fill(left, y, left + 260, y + 20, 0x77000000);
            CustomRecipeItemBridge.Entry custom = CustomRecipeItemBridge.find(id.toString());
            var connection = minecraft.getConnection();
            ItemStack stack = custom == null ? new ItemStack(BuiltInRegistries.ITEM.getValue(id)) : CustomRecipeItemBridge.stack(custom, connection == null ? null : connection.registryAccess());
            context.item(stack, left + 2, y + 2);
            context.text(font, custom != null && !custom.name().isBlank() ? custom.name() : id.toString(), left + 23, y + 6, ScreenStyle.TEXT);
        }
        if (!error.isBlank()) context.centeredText(font, error, width / 2, height - 44, ScreenStyle.RED);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (super.mouseClicked(event, doubleClick)) return true;
        int left = width / 2 - 130;
        int row = ((int) mouseY - 116) / 22;
        List<Identifier> suggestions = suggestions();
        if (mouseX >= left && mouseX < left + 260 && mouseY >= 116 && row >= 0 && row < suggestions.size()) {
            itemField.setValue(suggestions.get(row).toString());
            return true;
        }
        return false;
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
}


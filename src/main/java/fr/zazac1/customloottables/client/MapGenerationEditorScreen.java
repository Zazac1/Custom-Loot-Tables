package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.MapGenerationDefinition;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Edits the vanilla exploration_map function without replacing unrelated loot functions. */
final class MapGenerationEditorScreen extends StyledScreen {
    private static final int PANEL_W = 520;
    private static final int PANEL_H = 274;
    private final Screen parent;
    private final LootEntryDefinition target;
    private final MapGenerationDefinition working;
    private TextFieldWidget destinationField;
    private TextFieldWidget decorationField;
    private TextFieldWidget zoomField;
    private TextFieldWidget radiusField;
    private String error = "";

    MapGenerationEditorScreen(Screen parent, LootEntryDefinition target) {
        super(Text.translatable("customloottables.maps.title"));
        this.parent = parent;
        this.target = target;
        this.working = target.map_generation == null
                ? MapGenerationDefinition.fromFunctions(target.functions_json)
                : target.map_generation.copy();
    }

    private int panelX() { return Math.max(12, (width - PANEL_W) / 2); }
    private int panelW() { return Math.min(PANEL_W, width - 24); }
    private int panelY() { return Math.max(28, (height - PANEL_H) / 2); }
    private int rowY(int row) { return panelY() + (height < 310 ? 54 + row * 24 : 80 + row * 30); }
    private int fieldX() { return panelX() + 178; }
    private int fieldW() { return panelW() - 190; }

    @Override
    protected void init() {
        int x = panelX();
        int y = panelY();
        ButtonWidget enabled = ButtonWidget.builder(Text.translatable(working.enabled
                        ? "customloottables.maps.enabled" : "customloottables.maps.disabled"), button -> {
                    syncFields(false);
                    working.enabled = !working.enabled;
                    error = "";
                    clearAndInit();
                }).tooltip(Tooltip.of(Text.translatable("customloottables.maps.enabled_help")))
                .dimensions(x + 12, y + (height < 310 ? 28 : 44), panelW() - 24, 20).build();
        addDrawableChild(enabled);

        destinationField = textField(fieldX(), rowY(0), fieldW(), working.destination, 256);
        destinationField.setPlaceholder(Text.translatable("customloottables.maps.destination_placeholder"));
        destinationField.setTooltip(Tooltip.of(Text.translatable("customloottables.maps.destination_help")));
        decorationField = textField(fieldX(), rowY(1), fieldW(), working.decoration, 128);
        decorationField.setPlaceholder(Text.literal("minecraft:red_x"));
        decorationField.setTooltip(Tooltip.of(Text.translatable("customloottables.maps.decoration_help")));
        zoomField = integerField(fieldX(), rowY(2), fieldW(), working.zoom, 1);
        zoomField.setTooltip(Tooltip.of(Text.translatable("customloottables.maps.zoom_help")));
        radiusField = integerField(fieldX(), rowY(3), fieldW(), working.search_radius, 3);
        radiusField.setTooltip(Tooltip.of(Text.translatable("customloottables.maps.radius_help")));
        destinationField.setEditable(working.enabled);
        decorationField.setEditable(working.enabled);
        zoomField.setEditable(working.enabled);
        radiusField.setEditable(working.enabled);

        addDrawableChild(ButtonWidget.builder(Text.translatable(working.skip_existing_chunks
                                ? "customloottables.maps.skip_existing_on"
                                : "customloottables.maps.skip_existing_off"), button -> {
                    syncFields(false);
                    working.skip_existing_chunks = !working.skip_existing_chunks;
                    clearAndInit();
                }).tooltip(Tooltip.of(Text.translatable("customloottables.maps.skip_existing_help")))
                .dimensions(fieldX(), rowY(4), fieldW(), 20).build()).active = working.enabled;

        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.cancel"),
                        button -> close())
                .dimensions(width / 2 - 102, height - 24, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("customloottables.button.save"),
                        button -> save())
                .dimensions(width / 2 + 4, height - 24, 98, 20).build());
    }

    private TextFieldWidget textField(int x, int y, int width, String value, int maxLength) {
        TextFieldWidget field = new TextFieldWidget(textRenderer, x, y, width, 20, Text.empty());
        field.setText(value == null ? "" : value);
        field.setMaxLength(maxLength);
        addDrawableChild(field);
        return field;
    }

    private TextFieldWidget integerField(int x, int y, int width, int value, int maxLength) {
        TextFieldWidget field = textField(x, y, width, Integer.toString(value), maxLength);
        field.setTextPredicate(text -> text.isEmpty() || text.chars().allMatch(Character::isDigit));
        return field;
    }

    private boolean syncFields(boolean validate) {
        if (!working.enabled) return true;
        String destination = destinationField.getText().strip();
        if (destination.startsWith("#")) destination = destination.substring(1);
        String decoration = decorationField.getText().strip();
        int zoom = parse(zoomField.getText(), -1);
        int radius = parse(radiusField.getText(), -1);
        if (validate && (Identifier.tryParse(destination) == null
                || Identifier.tryParse(decoration) == null || zoom < 0 || zoom > 4
                || radius < 1 || radius > 256)) {
            error = Text.translatable("customloottables.maps.invalid").getString();
            return false;
        }
        if (!destination.isBlank()) working.destination = destination;
        if (!decoration.isBlank()) working.decoration = decoration;
        if (zoom >= 0) working.zoom = zoom;
        if (radius >= 1) working.search_radius = radius;
        return true;
    }

    private static int parse(String value, int fallback) {
        try { return Integer.parseInt(value); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private void save() {
        if (!syncFields(true)) return;
        working.modified = true;
        target.map_generation = working.copy();
        client.setScreen(parent);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        ScreenStyle.panel(context, panelX(), panelY(), panelX() + panelW(), Math.min(height - 30, panelY() + PANEL_H - 34));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int x = panelX();
        int y = panelY();
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, ScreenStyle.TEXT);
        context.drawItem(new ItemStack(Items.MAP), x + 14, y + 12);
        context.drawTextWithShadow(textRenderer, Text.translatable("customloottables.maps.editing_item",
                ClientLootStacks.fromEntry(target).getName()), x + 38, y + 12, ScreenStyle.TEXT);
        context.drawTextWithShadow(textRenderer, Text.literal(target.item_id), x + 38, y + 24, ScreenStyle.MUTED);
        drawLabel(context, "customloottables.maps.destination", rowY(0) + 6);
        drawLabel(context, "customloottables.maps.decoration", rowY(1) + 6);
        drawLabel(context, "customloottables.maps.zoom", rowY(2) + 6);
        drawLabel(context, "customloottables.maps.radius", rowY(3) + 6);
        if (!error.isBlank()) context.drawCenteredTextWithShadow(textRenderer, error,
                width / 2, height - 36, 0xFFFF5555);
    }

    private void drawLabel(DrawContext context, String key, int y) {
        context.drawTextWithShadow(textRenderer, Text.translatable(key), panelX() + 14, y, ScreenStyle.MUTED);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}

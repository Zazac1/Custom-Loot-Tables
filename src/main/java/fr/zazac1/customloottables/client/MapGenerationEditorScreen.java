package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.MapGenerationDefinition;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Edits the vanilla exploration_map function without replacing unrelated loot functions. */
final class MapGenerationEditorScreen extends StyledScreen {
    private static final int PANEL_W = 520;
    private static final int PANEL_H = 274;
    private final Screen parent;
    private final LootEntryDefinition target;
    private final MapGenerationDefinition working;
    private EditBox destinationField;
    private EditBox decorationField;
    private EditBox zoomField;
    private EditBox radiusField;
    private String error = "";

    MapGenerationEditorScreen(Screen parent, LootEntryDefinition target) {
        super(Component.translatable("customloottables.maps.title"));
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
        Button enabled = Button.builder(Component.translatable(working.enabled
                        ? "customloottables.maps.enabled" : "customloottables.maps.disabled"), button -> {
                    syncFields(false);
                    working.enabled = !working.enabled;
                    error = "";
                    rebuildWidgets();
                }).tooltip(Tooltip.create(Component.translatable("customloottables.maps.enabled_help")))
                 .bounds(x + 12, y + (height < 310 ? 28 : 44), panelW() - 24, 20).build();
        addRenderableWidget(enabled);

        destinationField = textField(fieldX(), rowY(0), fieldW(), working.destination, 256);
        destinationField .setHint(Component.translatable("customloottables.maps.destination_placeholder"));
        destinationField.setTooltip(Tooltip.create(Component.translatable("customloottables.maps.destination_help")));
        decorationField = textField(fieldX(), rowY(1), fieldW(), working.decoration, 128);
        decorationField .setHint(Component.literal("minecraft:red_x"));
        decorationField.setTooltip(Tooltip.create(Component.translatable("customloottables.maps.decoration_help")));
        zoomField = integerField(fieldX(), rowY(2), fieldW(), working.zoom, 1);
        zoomField.setTooltip(Tooltip.create(Component.translatable("customloottables.maps.zoom_help")));
        radiusField = integerField(fieldX(), rowY(3), fieldW(), working.search_radius, 3);
        radiusField.setTooltip(Tooltip.create(Component.translatable("customloottables.maps.radius_help")));
        destinationField.setEditable(working.enabled);
        decorationField.setEditable(working.enabled);
        zoomField.setEditable(working.enabled);
        radiusField.setEditable(working.enabled);

        addRenderableWidget(Button.builder(Component.translatable(working.skip_existing_chunks
                                ? "customloottables.maps.skip_existing_on"
                                : "customloottables.maps.skip_existing_off"), button -> {
                    syncFields(false);
                    working.skip_existing_chunks = !working.skip_existing_chunks;
                    rebuildWidgets();
                }).tooltip(Tooltip.create(Component.translatable("customloottables.maps.skip_existing_help")))
                 .bounds(fieldX(), rowY(4), fieldW(), 20).build()).active = working.enabled;

        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.cancel"),
                        button -> onClose())
                 .bounds(width / 2 - 102, height - 24, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("customloottables.button.save"),
                        button -> save())
                 .bounds(width / 2 + 4, height - 24, 98, 20).build());
    }

    private EditBox textField(int x, int y, int width, String value, int maxLength) {
        EditBox field = new EditBox(font, x, y, width, 20, Component.empty());
        field .setValue(value == null ? "" : value);
        field.setMaxLength(maxLength);
        addRenderableWidget(field);
        return field;
    }

    private EditBox integerField(int x, int y, int width, int value, int maxLength) {
        EditBox field = new ValidatedEditBox(font, x, y, width, 20, Component.empty(),
                text -> text.isEmpty() || text.chars().allMatch(Character::isDigit));
        field.setMaxLength(maxLength);
        field.setValue(Integer.toString(value));
        addRenderableWidget(field);
        return field;
    }

    private boolean syncFields(boolean validate) {
        if (!working.enabled) return true;
        String destination = destinationField.getValue().strip();
        if (destination.startsWith("#")) destination = destination.substring(1);
        String decoration = decorationField.getValue().strip();
        int zoom = parse(zoomField.getValue(), -1);
        int radius = parse(radiusField.getValue(), -1);
        if (validate && (Identifier.tryParse(destination) == null
                || Identifier.tryParse(decoration) == null || zoom < 0 || zoom > 4
                || radius < 1 || radius > 256)) {
            error = Component.translatable("customloottables.maps.invalid").getString();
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
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        super.extractBackground(context);
        ScreenStyle.panel(context, panelX(), panelY(), panelX() + panelW(), Math.min(height - 30, panelY() + PANEL_H - 34));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.deltaTracker().getGameTimeDeltaPartialTick(false);
        super.extractRenderState(context);
        int x = panelX();
        int y = panelY();
        context .centeredText(font, title, width / 2, 12, ScreenStyle.TEXT);
        context.item(ClientLootStacks.stack(Items.MAP), x + 14, y + 12);
        context .text(font, Component.translatable("customloottables.maps.editing_item",
                ClientLootStacks.fromEntry(target).getHoverName()), x + 38, y + 12, ScreenStyle.TEXT);
        context .text(font, Component.literal(target.item_id), x + 38, y + 24, ScreenStyle.MUTED);
        drawLabel(context, "customloottables.maps.destination", rowY(0) + 6);
        drawLabel(context, "customloottables.maps.decoration", rowY(1) + 6);
        drawLabel(context, "customloottables.maps.zoom", rowY(2) + 6);
        drawLabel(context, "customloottables.maps.radius", rowY(3) + 6);
        if (!error.isBlank()) context .centeredText(font, error,
                width / 2, height - 36, 0xFFFF5555);
    }

    private void drawLabel(GuiGraphicsExtractor context, String key, int y) {
        context .text(font, Component.translatable(key), panelX() + 14, y, ScreenStyle.MUTED);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}


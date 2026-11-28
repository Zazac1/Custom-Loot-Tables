package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.MapGenerationDefinition;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;

/** Edits the vanilla exploration_map function while preserving unrelated functions. */
final class MapGenerationEditorScreen extends StyledScreen {
    private final Screen parent;
    private final LootEntryDefinition target;
    private final MapGenerationDefinition working;
    private EditBox destination;
    private EditBox decoration;
    private EditBox zoom;
    private EditBox radius;
    private String error = "";

    MapGenerationEditorScreen(Screen parent, LootEntryDefinition target) {
        super(new TranslationTextComponent("customloottables.maps.title"));
        this.parent = parent;
        this.target = target;
        this.working = target.map_generation == null
                ? MapGenerationDefinition.fromFunctions(target.functions_json)
                : target.map_generation.copy();
    }

    @Override
    protected void init() {
        int left = Math.max(12, width / 2 - 250);
        int panelWidth = Math.min(500, width - 24);
        addRenderableWidget(Button.builder(new TranslationTextComponent(working.enabled
                        ? "customloottables.maps.enabled" : "customloottables.maps.disabled"), button -> {
                    sync(false);
                    working.enabled = !working.enabled;
                    rebuildWidgets();
                }).bounds(left, 54, panelWidth, 20).build());
        destination = field(left + 180, 86, panelWidth - 180, working.destination, 256);
        decoration = field(left + 180, 116, panelWidth - 180, working.decoration, 128);
        zoom = field(left + 180, 146, panelWidth - 180, Integer.toString(working.zoom), 1);
        radius = field(left + 180, 176, panelWidth - 180, Integer.toString(working.search_radius), 3);
        destination.setEditable(working.enabled);
        decoration.setEditable(working.enabled);
        zoom.setEditable(working.enabled);
        radius.setEditable(working.enabled);
        addRenderableWidget(Button.builder(new TranslationTextComponent(working.skip_existing_chunks
                        ? "customloottables.maps.skip_existing_on" : "customloottables.maps.skip_existing_off"), button -> {
                    sync(false);
                    working.skip_existing_chunks = !working.skip_existing_chunks;
                    rebuildWidgets();
                }).bounds(left, 206, panelWidth, 20).build()).active = working.enabled;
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

    private boolean sync(boolean validate) {
        if (!working.enabled) return true;
        String destinationId = trimTag(destination.getValue());
        String decorationId = decoration.getValue().trim();
        int zoomValue = number(zoom.getValue(), -1);
        int radiusValue = number(radius.getValue(), -1);
        if (validate && (!validId(destinationId) || !validId(decorationId)
                || zoomValue < 0 || zoomValue > 4 || radiusValue < 1 || radiusValue > 256)) {
            error = new TranslationTextComponent("customloottables.maps.invalid").getString();
            return false;
        }
        if (!destinationId.isEmpty()) working.destination = destinationId;
        if (!decorationId.isEmpty()) working.decoration = decorationId;
        if (zoomValue >= 0) working.zoom = zoomValue;
        if (radiusValue >= 1) working.search_radius = radiusValue;
        return true;
    }

    private void save() {
        if (!sync(true)) return;
        working.modified = true;
        target.map_generation = working.copy();
        minecraft.setScreen(parent);
    }

    private static String trimTag(String value) {
        String result = value == null ? "" : value.trim();
        return result.startsWith("#") ? result.substring(1) : result;
    }

    private static boolean validId(String value) {
        try { new ResourceLocation(value); return true; }
        catch (RuntimeException ignored) { return false; }
    }

    private static int number(String value, int fallback) {
        try { return Integer.parseInt(value); }
        catch (RuntimeException ignored) { return fallback; }
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int left = Math.max(12, width / 2 - 250);
        context.drawCenteredString(font, title, width / 2, 14, ScreenStyle.TEXT);
        context.drawString(font, new TranslationTextComponent("customloottables.maps.editing_item",
                ClientLootStacks.fromEntry(target).getHoverName()), left, 34, ScreenStyle.TEXT);
        label(context, "customloottables.maps.destination", left, 92);
        label(context, "customloottables.maps.decoration", left, 122);
        label(context, "customloottables.maps.zoom", left, 152);
        label(context, "customloottables.maps.radius", left, 182);
        if (!error.isEmpty()) context.drawCenteredString(font, new StringTextComponent(error), width / 2, 236, 0xFFFF5555);
    }

    private void label(GuiGraphics context, String key, int x, int y) {
        context.drawString(font, new TranslationTextComponent(key), x, y, ScreenStyle.MUTED);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}

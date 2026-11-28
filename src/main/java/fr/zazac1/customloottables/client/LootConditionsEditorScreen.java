package fr.zazac1.customloottables.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.zazac1.customloottables.LootEntryDefinition;
import fr.zazac1.customloottables.LootPoolDefinition;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.EditBox;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import java.util.List;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import org.lwjgl.glfw.GLFW;

/** Legacy-compatible condition editor with Minecraft-style Tab completion and lossless JSON editing. */
final class LootConditionsEditorScreen extends StyledScreen {
    private static final Gson GSON = new Gson();
    private static final Preset[] PRESETS = Preset.values();
    private final Screen parent;
    private final LootEntryDefinition entry;
    private final LootPoolDefinition pool;
    private JsonArray conditions;
    private int presetIndex;
    private EditBox argument;
    private EditBox json;
    private String error = "";

    LootConditionsEditorScreen(Screen parent, LootEntryDefinition entry) {
        this(parent, entry, null);
    }

    private LootConditionsEditorScreen(Screen parent, LootEntryDefinition entry, LootPoolDefinition pool) {
        super(new TranslationTextComponent("customloottables.conditions.title"));
        this.parent = parent;
        this.entry = entry;
        this.pool = pool;
        try { conditions = new JsonParser().parse(entry.conditions_json).getAsJsonArray(); }
        catch (RuntimeException ignored) { conditions = new JsonArray(); }
    }

    static LootConditionsEditorScreen forPool(Screen parent, LootPoolDefinition pool) {
        LootEntryDefinition bridge = new LootEntryDefinition();
        bridge.conditions_json = pool.conditions_json;
        bridge.conditions_modified = pool.conditions_modified;
        return new LootConditionsEditorScreen(parent, bridge, pool);
    }

    static int conditionCount(String json) {
        try { return new JsonParser().parse(json).getAsJsonArray().size(); }
        catch (RuntimeException ignored) { return 0; }
    }

    @Override protected void init() {
        int left = Math.max(12, width / 2 - 280), fieldWidth = Math.min(560, width - 24);
        addRenderableWidget(Button.builder(new StringTextComponent(PRESETS[presetIndex].label), button -> {
            presetIndex = (presetIndex + 1) % PRESETS.length; rebuildWidgets();
        }).bounds(left, 42, fieldWidth, 20).build());
        argument = new EditBox(font, left, 70, fieldWidth, 20, new TranslationTextComponent("customloottables.conditions.add_title"));
        argument.setMaxLength(256); argument.setHint(new StringTextComponent(PRESETS[presetIndex].hint)); addRenderableWidget(argument);
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.conditions.add"), button -> addPreset())
                .bounds(left, 96, fieldWidth, 20).build());
        json = new EditBox(font, left, 132, fieldWidth, 20, new StringTextComponent("JSON"));
        json.setMaxLength(32767); json.setValue(GSON.toJson(conditions)); addRenderableWidget(json);
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.conditions.apply_json"), button -> applyJson())
                .bounds(left, 158, fieldWidth, 20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.button.cancel"), button -> onClose())
                .bounds(width / 2 - 104, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(new TranslationTextComponent("customloottables.button.save"), button -> save())
                .bounds(width / 2 + 4, height - 28, 100, 20).build());
    }

    private void addPreset() {
        Preset preset = PRESETS[presetIndex];
        String value = argument.getValue().trim();
        JsonObject condition = preset.build(value);
        if (condition == null) { error = "A value is required."; return; }
        conditions.add(condition); json.setValue(GSON.toJson(conditions)); error = "";
    }

    private void applyJson() {
        try { conditions = new JsonParser().parse(json.getValue()).getAsJsonArray(); error = ""; }
        catch (RuntimeException failure) { error = "Invalid condition JSON: " + failure.getMessage(); }
    }

    private void save() {
        applyJson(); if (!error.isEmpty()) return;
        entry.conditions_json = GSON.toJson(conditions);
        entry.conditions_modified = true;
        if (pool != null) {
            pool.conditions_json = entry.conditions_json;
            pool.conditions_modified = true;
        }
        minecraft.setScreen(parent);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_TAB && argument != null && argument.isFocused()) {
            Preset preset = PRESETS[presetIndex];
            if (preset.kind != null) {
                List<String> matches = ConditionSuggestionCatalog.matches(ConditionSuggestionCatalog.values(preset.kind), argument.getValue(), 1);
                if (!matches.isEmpty()) argument.setValue(matches.get(0));
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredString(font, title, width / 2, 16, ScreenStyle.TEXT);
        int left = Math.max(12, width / 2 - 280);
        context.drawString(font, "Configured conditions: " + conditions.size(), left, 120, ScreenStyle.MUTED);
        int y = 190;
        for (String line : LootConditionDescriptions.describe(GSON.toJson(conditions))) {
            if (!line.startsWith("JSON:")) { context.drawString(font, font.plainSubstrByWidth(line, Math.min(560, width - 24)), left, y, ScreenStyle.TEXT); y += 12; }
        }
        if (!error.isEmpty()) context.drawCenteredString(font, error, width / 2, height - 44, ScreenStyle.RED);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }

    private enum Preset {
        KILLED("Killed by player", "", null) { JsonObject build(String v) { return simple("minecraft:killed_by_player"); } },
        CHANCE("Random chance", "0.0 - 1.0", null) { JsonObject build(String v) { try { JsonObject o=simple("minecraft:random_chance"); o.addProperty("chance", Double.parseDouble(v)); return o; } catch(Exception e){ return null; } } },
        TOOL("Tool is item", "minecraft:diamond_pickaxe", ConditionSuggestionCatalog.Kind.ITEM) { JsonObject build(String v) { if(v.isEmpty())return null; JsonObject o=simple("minecraft:match_tool"), p=new JsonObject(); p.addProperty("item", v); o.add("predicate",p); return o; } },
        ENTITY("Killed by entity type", "minecraft:zombie", ConditionSuggestionCatalog.Kind.ENTITY) { JsonObject build(String v) { if(v.isEmpty())return null; JsonObject o=simple("minecraft:entity_properties"),p=new JsonObject(); o.addProperty("entity","killer"); p.addProperty("type",v); o.add("predicate",p); return o; } },
        BIOME("Location is in biome", "minecraft:plains", ConditionSuggestionCatalog.Kind.BIOME) { JsonObject build(String v) { return selector("customloottables:biome_location", "biomes", v); } },
        DIMENSION("Location is in dimension", "minecraft:the_nether", ConditionSuggestionCatalog.Kind.DIMENSION) { JsonObject build(String v) { return location("dimension",v); } },
        STRUCTURE("Location is in structure", "minecraft:village", ConditionSuggestionCatalog.Kind.STRUCTURE) { JsonObject build(String v) { return selector("customloottables:structure_area", "structures", v); } },
        SURVIVES("Survives explosion", "", null) { JsonObject build(String v) { return simple("minecraft:survives_explosion"); } };
        final String label, hint; final ConditionSuggestionCatalog.Kind kind;
        Preset(String label, String hint, ConditionSuggestionCatalog.Kind kind) { this.label=label; this.hint=hint; this.kind=kind; }
        abstract JsonObject build(String value);
        static JsonObject simple(String id) { JsonObject o=new JsonObject(); o.addProperty("condition",id); return o; }
        static JsonObject location(String key,String value) { if(value.isEmpty())return null; JsonObject o=simple("minecraft:location_check"),p=new JsonObject(); p.addProperty(key,value); o.add("predicate",p); return o; }
        static JsonObject selector(String condition, String key, String value) { if(value.isEmpty())return null; JsonObject o=simple(condition); o.addProperty(key,value); return o; }
    }
}

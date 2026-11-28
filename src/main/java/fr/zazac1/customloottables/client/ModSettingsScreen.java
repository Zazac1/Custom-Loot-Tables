package fr.zazac1.customloottables.client;

import net.minecraft.ChatFormatting;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.network.chat.Component;

/** Same settings flow and reset controls as Custom Recipes. */
final class ModSettingsScreen extends StyledScreen {
    private final ConfigScreen parent;

    ModSettingsScreen(ConfigScreen parent) {
        super(new net.minecraft.network.chat.TranslatableComponent("customloottables.settings.title"));
        this.parent = parent;
    }

    @Override
    protected boolean usesVanillaBackground() { return true; }

    @Override
    protected void init() {
        int x = width / 2 - 150;
        int y = height / 2 - 54;
        addRenderableWidget(Button.builder(autoScaleLabel(), button -> {
            parent.config().automatic_gui_scale = !parent.config().automatic_gui_scale;
            ClientInit.setEditorAutomaticGuiScale(parent.config().automatic_gui_scale);
            button.setMessage(autoScaleLabel());
        }).tooltip(Tooltip.create(new net.minecraft.network.chat.TranslatableComponent("customloottables.settings.auto_scale.tooltip")))
                .bounds(x, y, 276, 20).build());
        addResetButton(x + 280, y, () -> {
            parent.config().automatic_gui_scale = true;
            ClientInit.setEditorAutomaticGuiScale(true);
        });

        addRenderableWidget(Button.builder(defaultTargetLabel(), button -> minecraft.setScreen(
                LootTargetSelectScreen.forSettings(this, parent, (id, name) -> {
                    parent.config().default_editor_target_id = id.isBlank() ? "global" : id;
                    parent.config().default_editor_target_name = name;
                    return new ModSettingsScreen(parent);
                }))).tooltip(Tooltip.create(new net.minecraft.network.chat.TranslatableComponent("customloottables.settings.default_target.tooltip")))
                .bounds(x, y + 28, 276, 20).build());
        addResetButton(x + 280, y + 28, () -> {
            parent.config().default_editor_target_id = "global";
            parent.config().default_editor_target_name = new net.minecraft.network.chat.TranslatableComponent("customloottables.target.global").getString();
        });

        addRenderableWidget(Button.builder(preloadLabel(), button -> {
            parent.config().preload_loot_tables_on_startup = !parent.config().preload_loot_tables_on_startup;
            ClientInit.refreshPreloadedCatalog(parent.config().preload_loot_tables_on_startup);
            button.setMessage(preloadLabel());
        }).tooltip(Tooltip.create(new net.minecraft.network.chat.TranslatableComponent("customloottables.settings.preload.tooltip")))
                .bounds(x, y + 56, 276, 20).build());
        addResetButton(x + 280, y + 56, () -> {
            parent.config().preload_loot_tables_on_startup = true;
            ClientInit.refreshPreloadedCatalog(true);
        });

        int saveX = width / 2 - 100;
        int saveY = y + 96;
        addRenderableWidget(Button.builder(new net.minecraft.network.chat.TranslatableComponent("customloottables.button.save"), button -> onClose())
                .bounds(saveX, saveY, 200, 22).build());
    }

    private void addResetButton(int x, int y, Runnable reset) {
        addRenderableWidget(Button.builder(new net.minecraft.network.chat.TextComponent(""), button -> {
            reset.run();
            minecraft.setScreen(new ModSettingsScreen(parent));
        }).tooltip(Tooltip.create(new net.minecraft.network.chat.TranslatableComponent("customloottables.settings.reset")))
                .bounds(x, y, 20, 20).build());
        addLegacyRenderable((ctx, mouseX, mouseY, delta) ->
                CustomLootTableSprites.draw(ctx, CustomLootTableSprites.RESET, x + 2, y + 2, 16, 16));
    }

    private Component autoScaleLabel() {
        return new net.minecraft.network.chat.TranslatableComponent("customloottables.settings.auto_scale", yesNo(parent.config().automatic_gui_scale));
    }

    private Component defaultTargetLabel() {
        String name = "global".equals(parent.config().default_editor_target_id)
                ? new net.minecraft.network.chat.TranslatableComponent("customloottables.target.global").getString()
                : parent.config().default_editor_target_name;
        return new net.minecraft.network.chat.TranslatableComponent("customloottables.settings.default_target", name);
    }

    private Component preloadLabel() {
        return new net.minecraft.network.chat.TranslatableComponent("customloottables.settings.preload",
                yesNo(parent.config().preload_loot_tables_on_startup));
    }

    private Component yesNo(boolean value) {
        return new net.minecraft.network.chat.TranslatableComponent(value ? "customloottables.state.on" : "customloottables.state.off")
                .withStyle(value ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredString(font, title, width / 2, height / 2 - 86, ScreenStyle.TEXT);
        context.drawCenteredString(font,
                new net.minecraft.network.chat.TranslatableComponent("customloottables.settings.preload_hint"),
                width / 2, height / 2 + 26, ScreenStyle.MUTED);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}

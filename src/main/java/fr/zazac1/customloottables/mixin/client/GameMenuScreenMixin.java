package fr.zazac1.customloottables.mixin.client;

import fr.zazac1.customloottables.CustomLootTablesMod;
import fr.zazac1.customloottables.client.ConfigScreen;
import net.neoforged.fml.ModList;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PauseScreen.class, remap = false)
public abstract class GameMenuScreenMixin extends Screen {
    private static final Identifier CUSTOM_LOOT_TABLES_LOGO =
            Identifier.fromNamespaceAndPath(CustomLootTablesMod.MOD_ID, "icon.png");

    protected GameMenuScreenMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"), remap = false)
    private void customloottables$addEditorButton(CallbackInfo ci) {
        if (minecraft == null || minecraft.getSingleplayerServer() == null) return;
        int x = width - 28;
        // Custom Recipe owns the bottom-right slot. When both mods are loaded,
        // keep the two independent buttons and stack this one just above it.
        int y = height - (ModList.get().isLoaded("customrecipe") ? 52 : 28);
        addRenderableWidget(Button.builder(Component.empty(),
                button -> minecraft.setScreen(ConfigScreen.fromPauseMenu((Screen) (Object) this)))
                .tooltip(Tooltip.create(Component.translatable("customloottables.tooltip.open")))
                .bounds(x, y, 20, 20).build());
        addRenderableOnly((context, mouseX, mouseY, delta) -> context.blit(
                RenderPipelines.GUI_TEXTURED, CUSTOM_LOOT_TABLES_LOGO,
                x + 2, y + 2, 0, 0, 16, 16, 16, 16));
    }
}

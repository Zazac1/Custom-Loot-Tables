package fr.zazac1.customloottables.mixin.client;

import fr.zazac1.customloottables.CustomLootTablesMod;
import fr.zazac1.customloottables.client.ConfigScreen;
import net.minecraftforge.fml.ModList;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
    private static final ResourceLocation CUSTOM_LOOT_TABLES_LOGO =
            new ResourceLocation(CustomLootTablesMod.MOD_ID, "icon.png");

    protected GameMenuScreenMixin(Component title) { super(title); }

    @Inject(method = "createPauseMenu", at = @At("TAIL"))
    private void customloottables$addEditorButton(CallbackInfo ci) {
        if (minecraft == null || minecraft.getSingleplayerServer() == null) return;
        int x = width - 28;
        // Custom Recipe owns the bottom-right slot. When both mods are loaded,
        // keep the two independent buttons and stack this one just above it.
        int y = height - (ModList.get().isLoaded("customrecipe") ? 52 : 28);
        addRenderableWidget(Button.builder(new net.minecraft.network.chat.TextComponent(""),
                button -> minecraft.setScreen(ConfigScreen.fromPauseMenu((Screen) (Object) this)))
                .tooltip(Tooltip.create(new net.minecraft.network.chat.TranslatableComponent("customloottables.tooltip.open")))
                .bounds(x, y, 20, 20).build());
        addRenderableOnly((context, mouseX, mouseY, delta) -> new GuiGraphics(context).blit(
                CUSTOM_LOOT_TABLES_LOGO,
                x + 2, y + 2, 16, 16,
                0.0F, 0.0F, 512, 512, 512, 512));
    }
}


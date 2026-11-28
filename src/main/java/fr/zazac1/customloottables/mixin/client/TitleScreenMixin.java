package fr.zazac1.customloottables.mixin.client;

import fr.zazac1.customloottables.CustomLootTablesMod;
import fr.zazac1.customloottables.client.ConfigScreen;
import net.minecraftforge.fml.ModList;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    private static final ResourceLocation CUSTOM_LOOT_TABLES_LOGO =
            new ResourceLocation(CustomLootTablesMod.MOD_ID, "icon.png");

    protected TitleScreenMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void customloottables$addTitleEditorButton(CallbackInfo ci) {
        if (minecraft == null || ModList.get().isLoaded("modmenu")) return;
        int x = width - 28;
        // Match Custom Recipe's title-screen slot, with a four-pixel gap when both mods are installed.
        int y = height - (ModList.get().isLoaded("customrecipe") ? 64 : 40);
        addRenderableWidget(Button.builder(new net.minecraft.network.chat.TextComponent(""),
                button -> minecraft.setScreen(ConfigScreen.fromModMenu((Screen) (Object) this)))
                .tooltip(Tooltip.create(new net.minecraft.network.chat.TranslatableComponent("customloottables.tooltip.open")))
                .bounds(x, y, 20, 20).build());
        addRenderableOnly((context, mouseX, mouseY, delta) -> new GuiGraphics(context).blit(
                CUSTOM_LOOT_TABLES_LOGO,
                x + 2, y + 2, 16, 16,
                0.0F, 0.0F, 512, 512, 512, 512));
    }
}

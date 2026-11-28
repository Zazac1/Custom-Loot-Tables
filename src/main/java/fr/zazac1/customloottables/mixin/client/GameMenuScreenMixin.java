package fr.zazac1.customloottables.mixin.client;

import fr.zazac1.customloottables.CustomLootTablesMod;
import fr.zazac1.customloottables.client.ConfigScreen;
import net.minecraftforge.fml.ModList;
import fr.zazac1.customloottables.client.compat.Button;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.Tooltip;
import net.minecraft.client.gui.screen.IngameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.matrix.MatrixStack;

@Mixin(IngameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
    private static final ResourceLocation CUSTOM_LOOT_TABLES_LOGO =
            new ResourceLocation(CustomLootTablesMod.MOD_ID, "icon.png");

    protected GameMenuScreenMixin(ITextComponent title) { super(title); }

    @Inject(method = "createPauseMenu", at = @At("TAIL"))
    private void customloottables$addEditorButton(CallbackInfo ci) {
        if (minecraft == null || minecraft.getSingleplayerServer() == null) return;
        int x = width - 28;
        // Custom Recipe owns the bottom-right slot. When both mods are loaded,
        // keep the two independent buttons and stack this one just above it.
        int y = height - (ModList.get().isLoaded("customrecipe") ? 52 : 28);
        addButton(Button.builder(new net.minecraft.util.text.StringTextComponent(""),
                button -> minecraft.setScreen(ConfigScreen.fromPauseMenu((Screen) (Object) this)))
                .tooltip(Tooltip.create(new net.minecraft.util.text.TranslationTextComponent("customloottables.tooltip.open")))
                .bounds(x, y, 20, 20).build());
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void customloottables$drawEditorButton(MatrixStack pose, int mouseX, int mouseY,
                                                   float delta, CallbackInfo ci) {
        if (minecraft == null || minecraft.getSingleplayerServer() == null) return;
        int x = width - 28;
        int y = height - (ModList.get().isLoaded("customrecipe") ? 52 : 28);
        new GuiGraphics(pose).blit(CUSTOM_LOOT_TABLES_LOGO, x + 2, y + 2,
                0.0F, 0.0F, 16, 16, 512, 512);
    }
}

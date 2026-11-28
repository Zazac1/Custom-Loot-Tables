package fr.zazac1.customloottables.mixin.client;

import fr.zazac1.customloottables.CustomLootTablesMod;
import fr.zazac1.customloottables.client.ConfigScreen;
import net.minecraftforge.fml.ModList;
import net.minecraft.client.gui.widget.button.Button;
import fr.zazac1.customloottables.client.compat.GuiGraphics;
import net.minecraft.client.gui.screen.MainMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.matrix.MatrixStack;

@Mixin(MainMenuScreen.class)
public abstract class TitleScreenMixin extends Screen {
    private static final ResourceLocation CUSTOM_LOOT_TABLES_LOGO =
            new ResourceLocation(CustomLootTablesMod.MOD_ID, "icon.png");

    protected TitleScreenMixin(ITextComponent title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void customloottables$addTitleEditorButton(CallbackInfo ci) {
        if (minecraft == null || ModList.get().isLoaded("modmenu")) return;
        int x = width - 28;
        // Match Custom Recipe's title-screen slot, with a four-pixel gap when both mods are installed.
        int y = height - (ModList.get().isLoaded("customrecipe") ? 64 : 40);
        // MainMenuScreen is verified before mod client initialization. Keep its
        // widget type vanilla so that no mod widget hierarchy is loaded early.
        addButton(new Button(x, y, 20, 20, new net.minecraft.util.text.StringTextComponent(""),
                button -> minecraft.setScreen(ConfigScreen.fromModMenu((Screen) (Object) this)),
                (button, pose, mouseX, mouseY) -> renderComponentTooltip(pose,
                        java.util.Collections.singletonList(new net.minecraft.util.text.TranslationTextComponent(
                                "customloottables.tooltip.open")), mouseX, mouseY)));
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void customloottables$drawTitleEditorButton(MatrixStack pose, int mouseX, int mouseY,
                                                   float delta, CallbackInfo ci) {
        if (minecraft == null || ModList.get().isLoaded("modmenu")) return;
        int x = width - 28;
        int y = height - (ModList.get().isLoaded("customrecipe") ? 64 : 40);
        new GuiGraphics(pose).blit(CUSTOM_LOOT_TABLES_LOGO, x + 2, y + 2, 16, 16,
                0.0F, 0.0F, 512, 512, 512, 512);
    }
}

package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.client.compat.GuiGraphics;
import fr.zazac1.customloottables.client.compat.LegacyScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;

/** Matches Custom Recipes' background policy for editor and modal screens. */
abstract class StyledScreen extends LegacyScreen {
    protected int backgroundMouseX;
    protected int backgroundMouseY;

    protected StyledScreen(ITextComponent title) {
        super(title);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        backgroundMouseX = mouseX;
        backgroundMouseY = mouseY;
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void renderBackground(GuiGraphics context) {
        if (usesVanillaBackground()) super.renderBackground(context);
        else ScreenStyle.background(this, context);
    }

    /** World/settings screens keep Minecraft's blur; editors draw one dark layer. */
    protected boolean usesVanillaBackground() { return false; }
}

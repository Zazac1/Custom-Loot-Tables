package fr.zazac1.customloottables.client.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/** Rendering adapter for the PoseStack GUI used before Minecraft 1.20. */
public final class GuiGraphics extends GuiComponent {
    private final PoseStack pose;
    public GuiGraphics(PoseStack pose) { this.pose = pose; }
    public PoseStack pose() { return pose; }
    public void hLine(int x1, int x2, int y, int color) { super.hLine(pose,x1,x2,y,color); }
    public void vLine(int x, int y1, int y2, int color) { super.vLine(pose,x,y1,y2,color); }
    public void fill(int x1, int y1, int x2, int y2, int color) { fill(pose, x1, y1, x2, y2, color); }
    public void fillGradient(int x1, int y1, int x2, int y2, int top, int bottom) { fillGradient(pose, x1, y1, x2, y2, top, bottom); }
    public void drawCenteredString(Font font, Component text, int x, int y, int color) { drawCenteredString(pose, font, text, x, y, color); }
    public void drawCenteredString(Font font, String text, int x, int y, int color) { drawCenteredString(pose, font, text, x, y, color); }
    public int drawString(Font font, Component text, int x, int y, int color) { return drawString(font, text, x, y, color, true); }
    public int drawString(Font font, String text, int x, int y, int color) { return drawString(font, text, x, y, color, true); }
    public int drawString(Font font, Component text, int x, int y, int color, boolean shadow) { return shadow ? font.drawShadow(pose, text, x, y, color) : font.draw(pose, text, x, y, color); }
    public int drawString(Font font, String text, int x, int y, int color, boolean shadow) { return shadow ? font.drawShadow(pose, text, x, y, color) : font.draw(pose, text, x, y, color); }
    public void blit(ResourceLocation texture, int x, int y, float u, float v, int w, int h, int tw, int th) {
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        blit(pose, x, y, u, v, w, h, tw, th);
    }
    public void blit(ResourceLocation texture, int x, int y, int width, int height,
                     float u, float v, int uWidth, int vHeight, int textureWidth, int textureHeight) {
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        blit(pose, x, y, width, height, u, v, uWidth, vHeight, textureWidth, textureHeight);
    }
    public void renderItem(ItemStack stack, int x, int y) { Minecraft.getInstance().getItemRenderer().renderAndDecorateItem(stack, x, y); }
    public void renderFakeItem(ItemStack stack, int x, int y) { renderItem(stack, x, y); }
    public void renderItemDecorations(Font font, ItemStack stack, int x, int y) { renderItemDecorations(font, stack, x, y, null); }
    public void renderItemDecorations(Font font, ItemStack stack, int x, int y, String count) { Minecraft.getInstance().getItemRenderer().renderGuiItemDecorations(font, stack, x, y, count); }
    public void renderTooltip(Font font, Component text, int x, int y) {
        if (Minecraft.getInstance().screen != null) Minecraft.getInstance().screen.renderTooltip(pose, text, x, y);
    }
    public void renderTooltip(Font font, ItemStack stack, int x, int y) {
        Minecraft client = Minecraft.getInstance();
        if (client.screen != null) {
            client.screen.renderComponentTooltip(pose, client.screen.getTooltipFromItem(stack), x, y);
        }
    }
    public void renderComponentTooltip(Font font, List<? extends Component> lines, int x, int y) {
        if (Minecraft.getInstance().screen != null) {
            Minecraft.getInstance().screen.renderComponentTooltip(pose, List.copyOf(lines), x, y);
        }
    }
    public void renderOutline(int x, int y, int width, int height, int color) {
        fill(x, y, x + width, y + 1, color);
        fill(x, y + height - 1, x + width, y + height, color);
        fill(x, y, x + 1, y + height, color);
        fill(x + width - 1, y, x + width, y + height, color);
    }
    public void enableScissor(int x1, int y1, int x2, int y2) {
        Window window = Minecraft.getInstance().getWindow();
        double scale = window.getGuiScale();
        int x = (int) Math.floor(x1 * scale);
        int y = (int) Math.floor(window.getHeight() - y2 * scale);
        int width = (int) Math.ceil((x2 - x1) * scale);
        int height = (int) Math.ceil((y2 - y1) * scale);
        RenderSystem.enableScissor(x, y, width, height);
    }
    public void disableScissor() { RenderSystem.disableScissor(); }
}

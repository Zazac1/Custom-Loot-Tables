package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Shared styling base which keeps Minecraft's native blurred/world background visible. */
abstract class StyledScreen extends Screen {
    private static final long TOOLTIP_DELAY_MS = 350L;
    private static final int TOOLTIP_MOVE_TOLERANCE = 6;
    private static final Duration SUPPRESSED_TOOLTIP_DELAY = Duration.ofDays(1);

    private AbstractWidget hoveredTooltipWidget;
    private long widgetHoverStartedAt;
    private int widgetTooltipAnchorX;
    private int widgetTooltipAnchorY;
    private String hoveredTooltipKey;
    private long tooltipHoverStartedAt;
    private int tooltipAnchorX;
    private int tooltipAnchorY;
    private boolean customTooltipRequestedLastFrame;

    protected StyledScreen(Component title) {
        super(Minecraft.getInstance(), Minecraft.getInstance() == null ? null : Minecraft.getInstance().font, title);
    }

    @Override
    protected <T extends GuiEventListener & Renderable & NarratableEntry> T addRenderableWidget(T drawableElement) {
        if (drawableElement instanceof AbstractWidget widget) {
            widget.setTooltipDelay(SUPPRESSED_TOOLTIP_DELAY);
        }
        return super.addRenderableWidget(drawableElement);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        updateWidgetTooltipDelay(mouseX, mouseY);
        if (!customTooltipRequestedLastFrame) resetCustomTooltipDelay();
        customTooltipRequestedLastFrame = false;
        if (usesVanillaBackground()) super.extractBackground(context, mouseX, mouseY, delta);
        else ScreenStyle.background(this, context);
    }

    /** World/settings screens keep Minecraft's blur; editors draw one dark layer. */
    protected boolean usesVanillaBackground() { return false; }

    private void updateWidgetTooltipDelay(int mouseX, int mouseY) {
        AbstractWidget hovered = null;
        for (GuiEventListener child : children()) {
            if (child instanceof AbstractWidget widget && widget.isMouseOver(mouseX, mouseY)) {
                hovered = widget;
                break;
            }
        }

        long now = Util.getMillis();
        int dx = mouseX - widgetTooltipAnchorX;
        int dy = mouseY - widgetTooltipAnchorY;
        boolean movedTooFar = dx * dx + dy * dy
                > TOOLTIP_MOVE_TOLERANCE * TOOLTIP_MOVE_TOLERANCE;
        if (hovered != hoveredTooltipWidget || movedTooFar) {
            hoveredTooltipWidget = hovered;
            widgetHoverStartedAt = now;
            widgetTooltipAnchorX = mouseX;
            widgetTooltipAnchorY = mouseY;
        }

        boolean ready = hovered != null && now - widgetHoverStartedAt >= TOOLTIP_DELAY_MS;
        for (GuiEventListener child : children()) {
            if (child instanceof AbstractWidget widget) {
                widget.setTooltipDelay(ready && widget == hovered
                        ? Duration.ZERO
                        : SUPPRESSED_TOOLTIP_DELAY);
            }
        }
    }

    /** Custom Recipe-style bounded tooltips: long technical descriptions wrap instead of spanning the screen. */
    protected final void drawWrappedTooltip(GuiGraphicsExtractor context, List<Component> lines, int mouseX, int mouseY) {
        drawDelayedTooltip(context, lines, mouseX, mouseY, false);
    }

    /** Item names are immediate; their technical details use the regular hover delay. */
    protected final void drawProgressiveItemTooltip(GuiGraphicsExtractor context, List<Component> lines,
                                                     int mouseX, int mouseY) {
        drawDelayedTooltip(context, lines, mouseX, mouseY, true);
    }

    private void drawDelayedTooltip(GuiGraphicsExtractor context, List<Component> lines, int mouseX, int mouseY,
                                    boolean showFirstLineImmediately) {
        if (lines.isEmpty()) return;
        customTooltipRequestedLastFrame = true;
        String tooltipKey = lines.stream().map(Component::getString).collect(Collectors.joining("\u0000"));
        int dx = mouseX - tooltipAnchorX;
        int dy = mouseY - tooltipAnchorY;
        boolean movedTooFar = dx * dx + dy * dy
                > TOOLTIP_MOVE_TOLERANCE * TOOLTIP_MOVE_TOLERANCE;
        if (!tooltipKey.equals(hoveredTooltipKey) || movedTooFar) {
            hoveredTooltipKey = tooltipKey;
            tooltipHoverStartedAt = Util.getMillis();
            tooltipAnchorX = mouseX;
            tooltipAnchorY = mouseY;
        }
        boolean ready = Util.getMillis() - tooltipHoverStartedAt >= TOOLTIP_DELAY_MS;
        if (!ready && !showFirstLineImmediately) return;
        List<Component> visibleLines = ready ? lines : List.of(lines.getFirst());

        int maxWidth = Math.max(120, Math.min(300, width - 32));
        var wrapped = new ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (Component line : visibleLines) wrapped.addAll(font.split(line, maxWidth));
        context.setTooltipForNextFrame(font, wrapped, DefaultTooltipPositioner.INSTANCE, mouseX, mouseY, false);
    }

    private void resetCustomTooltipDelay() {
        hoveredTooltipKey = null;
        tooltipHoverStartedAt = 0L;
    }
}



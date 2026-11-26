package fr.zazac1.customloottables.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.Selectable;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.HoveredTooltipPositioner;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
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

    private ClickableWidget hoveredTooltipWidget;
    private long widgetHoverStartedAt;
    private int widgetTooltipAnchorX;
    private int widgetTooltipAnchorY;
    private String hoveredTooltipKey;
    private long tooltipHoverStartedAt;
    private int tooltipAnchorX;
    private int tooltipAnchorY;
    private boolean customTooltipRequestedLastFrame;

    protected StyledScreen(Text title) {
        super(title);
    }

    @Override
    protected <T extends Element & Drawable & Selectable> T addDrawableChild(T drawableElement) {
        if (drawableElement instanceof ClickableWidget widget && widget.getTooltip() != null) {
            widget.setTooltipDelay(SUPPRESSED_TOOLTIP_DELAY);
        }
        return super.addDrawableChild(drawableElement);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        updateWidgetTooltipDelay(mouseX, mouseY);
        if (!customTooltipRequestedLastFrame) resetCustomTooltipDelay();
        customTooltipRequestedLastFrame = false;
        super.renderBackground(context, mouseX, mouseY, delta);
    }

    private void updateWidgetTooltipDelay(int mouseX, int mouseY) {
        ClickableWidget hovered = null;
        for (Element child : children()) {
            if (child instanceof ClickableWidget widget
                    && widget.getTooltip() != null
                    && widget.isMouseOver(mouseX, mouseY)) {
                hovered = widget;
                break;
            }
        }

        long now = Util.getMeasuringTimeMs();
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
        for (Element child : children()) {
            if (child instanceof ClickableWidget widget && widget.getTooltip() != null) {
                widget.setTooltipDelay(ready && widget == hovered
                        ? Duration.ZERO
                        : SUPPRESSED_TOOLTIP_DELAY);
            }
        }
    }

    /** Custom Recipe-style bounded tooltips: long technical descriptions wrap instead of spanning the screen. */
    protected final void drawWrappedTooltip(DrawContext context, List<Text> lines, int mouseX, int mouseY) {
        drawDelayedTooltip(context, lines, mouseX, mouseY, false);
    }

    /** Item names are immediate; their technical details use the regular hover delay. */
    protected final void drawProgressiveItemTooltip(DrawContext context, List<Text> lines,
                                                     int mouseX, int mouseY) {
        drawDelayedTooltip(context, lines, mouseX, mouseY, true);
    }

    private void drawDelayedTooltip(DrawContext context, List<Text> lines, int mouseX, int mouseY,
                                    boolean showFirstLineImmediately) {
        if (lines.isEmpty()) return;
        customTooltipRequestedLastFrame = true;
        String tooltipKey = lines.stream().map(Text::getString).collect(Collectors.joining("\u0000"));
        int dx = mouseX - tooltipAnchorX;
        int dy = mouseY - tooltipAnchorY;
        boolean movedTooFar = dx * dx + dy * dy
                > TOOLTIP_MOVE_TOLERANCE * TOOLTIP_MOVE_TOLERANCE;
        if (!tooltipKey.equals(hoveredTooltipKey) || movedTooFar) {
            hoveredTooltipKey = tooltipKey;
            tooltipHoverStartedAt = Util.getMeasuringTimeMs();
            tooltipAnchorX = mouseX;
            tooltipAnchorY = mouseY;
        }
        boolean ready = Util.getMeasuringTimeMs() - tooltipHoverStartedAt >= TOOLTIP_DELAY_MS;
        if (!ready && !showFirstLineImmediately) return;
        List<Text> visibleLines = ready ? lines : List.of(lines.getFirst());

        int maxWidth = Math.max(120, Math.min(300, width - 32));
        var wrapped = new ArrayList<net.minecraft.text.OrderedText>();
        for (Text line : visibleLines) wrapped.addAll(textRenderer.wrapLines(line, maxWidth));
        context.drawTooltip(textRenderer, wrapped, HoveredTooltipPositioner.INSTANCE, mouseX, mouseY);
    }

    private void resetCustomTooltipDelay() {
        hoveredTooltipKey = null;
        tooltipHoverStartedAt = 0L;
    }
}

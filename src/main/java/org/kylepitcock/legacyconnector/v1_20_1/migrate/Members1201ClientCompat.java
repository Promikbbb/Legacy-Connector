package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.BelowOrAboveWidgetTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.MenuTooltipPositioner;

/**
 * Client-side members of 1.20.1 game classes whose shape changed in 1.21.1 (mc-calls.tsv rows of the 2026-12-15 member audit). Client only: every
 * method names client classes.
 */
public final class Members1201ClientCompat {
    private Members1201ClientCompat() {}

    /** A read of 1.20.1's {@code AbstractWidget.tooltip} field (a {@code Tooltip}; 1.21.1 keeps it in a private holder): the widget's tooltip, or null. */
    public static Tooltip tooltip(AbstractWidget widget) {
        return widget.getTooltip();
    }

    /**
     * 1.20.1's {@code AbstractWidget.createTooltipPositioner()} (1.21.1 moved it, private, into the tooltip holder): below or above the widget when it
     * was reached with the keyboard, else next to the mouse.
     */
    public static ClientTooltipPositioner createTooltipPositioner(AbstractWidget widget) {
        return !widget.isHovered() && widget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()
                ? new BelowOrAboveWidgetTooltipPositioner(widget.getRectangle())
                : new MenuTooltipPositioner(widget.getRectangle());
    }
}

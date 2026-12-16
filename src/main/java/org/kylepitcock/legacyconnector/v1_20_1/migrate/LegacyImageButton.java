package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Stands in for 1.20.1's {@code ImageButton} (a region of a texture, drawn with an offset when hovered). 1.21.1's takes sprites from the GUI atlas; this subclass
 * keeps the old constructors and drawing, so mods' screens that draw their buttons from their own texture sheets look the same.
 */
public class LegacyImageButton extends ImageButton {
    private static final WidgetSprites NONE = new WidgetSprites(ResourceLocation.withDefaultNamespace("widget/button"), ResourceLocation.withDefaultNamespace("widget/button_disabled"),
            ResourceLocation.withDefaultNamespace("widget/button_highlighted"));

    protected final ResourceLocation resourceLocation;
    /** Public and not final: legacy access transformers widen vanilla's {@code ImageButton.xTexStart} and {@code yTexStart}. */
    public int xTexStart;
    public int yTexStart;
    protected final int yDiffTex;
    protected final int textureWidth;
    protected final int textureHeight;

    public LegacyImageButton(int x, int y, int w, int h, int xTexStart, int yTexStart, ResourceLocation texture, Button.OnPress onPress) {
        this(x, y, w, h, xTexStart, yTexStart, h, texture, 256, 256, onPress);
    }

    public LegacyImageButton(int x, int y, int w, int h, int xTexStart, int yTexStart, int yDiffTex, ResourceLocation texture, Button.OnPress onPress) {
        this(x, y, w, h, xTexStart, yTexStart, yDiffTex, texture, 256, 256, onPress);
    }

    public LegacyImageButton(int x, int y, int w, int h, int xTexStart, int yTexStart, int yDiffTex, ResourceLocation texture, int textureWidth, int textureHeight,
                             Button.OnPress onPress) {
        this(x, y, w, h, xTexStart, yTexStart, yDiffTex, texture, textureWidth, textureHeight, onPress, CommonComponents.EMPTY);
    }

    public LegacyImageButton(int x, int y, int w, int h, int xTexStart, int yTexStart, int yDiffTex, ResourceLocation texture, int textureWidth, int textureHeight,
                             Button.OnPress onPress, Component message) {
        super(x, y, w, h, NONE, onPress, message);
        this.resourceLocation = texture;
        this.xTexStart = xTexStart;
        this.yTexStart = yTexStart;
        this.yDiffTex = yDiffTex;
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
    }

    /**
     * 1.20.1's {@code AbstractWidget.updateTooltip()} (private there, widened by mods that override it): hands the tooltip to the screen while the button is
     * hovered, or focused by keyboard. 1.21.1's {@code render} shows the tooltip itself and never calls this; a mod's override reaches it with
     * {@code super.updateTooltip()}, which then does what it did in 1.20.1 (setting the screen's tooltip twice in a frame shows it once). The widget's
     * tooltip delay is not applied on this path (1.21.1 keeps it private in the holder; the default is none).
     */
    public void updateTooltip() {
        net.minecraft.client.gui.components.Tooltip tooltip = getTooltip();
        if (tooltip == null) return;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        boolean shown = this.isHovered() || this.isFocused() && mc.getLastInputType().isKeyboard();
        if (shown && mc.screen != null) {
            mc.screen.setTooltipForNextRenderPass(tooltip, Members1201ClientCompat.createTooltipPositioner(this), this.isFocused());
        }
    }

    public void setPosition(int x, int y) {
        this.setX(x);
        this.setY(y);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int v = this.yTexStart;
        if (!this.isActive()) v += this.yDiffTex * 2;
        else if (this.isHoveredOrFocused()) v += this.yDiffTex;
        graphics.blit(this.resourceLocation, this.getX(), this.getY(), (float) this.xTexStart, (float) v, this.width, this.height, this.textureWidth, this.textureHeight);
    }
}

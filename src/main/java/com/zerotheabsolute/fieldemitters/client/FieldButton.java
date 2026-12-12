package com.zerotheabsolute.fieldemitters.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Shared controls for emitter settings and remote field management. */
final class FieldButton extends Button {
  private final boolean selected;
  private final Integer swatch;
  private String subtitle;
  private Tooltip hoverTooltip, clippedTooltip;
  private String clippedText;

  FieldButton(int x, int y, int w, int h, Component title, OnPress action, boolean selected) {
    this(x, y, w, h, title, action, selected, null);
  }

  FieldButton(
      int x,
      int y,
      int w,
      int h,
      Component title,
      OnPress action,
      boolean selected,
      Integer swatch) {
    super(x, y, w, h, title, action, DEFAULT_NARRATION);
    this.selected = selected;
    this.swatch = swatch;
  }

  FieldButton withTooltip(String text) {
    setTooltip(Tooltip.create(Component.literal(text)));
    return this;
  }

  FieldButton detail(String text) {
    subtitle = text;
    return this;
  }

  @Override
  public void setTooltip(Tooltip tooltip) {
    hoverTooltip = tooltip;
    super.setTooltip(isHovered() ? tooltip : null);
  }

  @Override
  protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
    super.setTooltip(isHovered() ? hoverTooltip != null ? hoverTooltip : clippedTooltip() : null);
    int border =
        !active
            ? 0xFF243441
            : isHoveredOrFocused() ? 0xFF87ECFF : selected ? 0xFF53BBCB : 0xFF354D63;
    g.fill(getX(), getY(), getX() + width, getY() + height, border);
    g.fill(
        getX() + 1,
        getY() + 1,
        getX() + width - 1,
        getY() + height - 1,
        !active ? 0xFF142330 : isHoveredOrFocused() ? 0xFF2B495C : selected ? 0xFF214755 : 0xFF1B2D3E);
    if (active && selected && swatch == null)
      g.fill(getX() + 1, getY() + 2, getX() + 3, getY() + height - 2, 0xFFE5A267);
    if (swatch != null)
      g.fill(
          getX() + 2,
          getY() + height - 4,
          getX() + width - 2,
          getY() + height - 2,
          0xFF000000 | swatch);
    var font = net.minecraft.client.Minecraft.getInstance().font;
    int textColor = !active ? 0xFF92A9BB : selected ? 0xFFA0F5FF : 0xFFD8E6F3;
    int padding = subtitle == null ? 8 : 16;
    String fullText = getMessage().getString();
    String text = fullText;
    if (font.width(fullText) > width - padding) {
      String ellipsis = "…";
      text =
          font.plainSubstrByWidth(fullText, Math.max(0, width - padding - font.width(ellipsis)))
              + ellipsis;
    }
    g.drawString(
        font,
        text,
        getX() + (subtitle == null ? (width - font.width(text)) / 2 : 8),
        getY() + (subtitle == null ? (height - font.lineHeight) / 2 : 4),
        textColor,
        false);
    if (subtitle != null)
      g.drawString(
          font,
          font.plainSubstrByWidth(subtitle, width - 16),
          getX() + 8,
          getY() + 16,
          active ? 0xFFA9BECF : 0xFF92A9BB,
          false);
  }

  /** The full label and subtitle, shown only when either is cut off. */
  private Tooltip clippedTooltip() {
    var font = net.minecraft.client.Minecraft.getInstance().font;
    String title = getMessage().getString();
    boolean clipped = font.width(title) > width - (subtitle == null ? 8 : 16)
        || subtitle != null && font.width(subtitle) > width - 16;
    if (!clipped) return null;
    String text = subtitle == null ? title : title + "\n" + subtitle;
    if (!text.equals(clippedText)) {
      clippedText = text;
      clippedTooltip = Tooltip.create(Component.literal(text));
    }
    return clippedTooltip;
  }
}

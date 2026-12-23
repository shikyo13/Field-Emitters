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
  private ControlTab navigation;
  private boolean setting;
  private boolean silent;
  private java.util.function.BooleanSupplier playing;
  FieldButton quiet() { silent=true;return this; }
  FieldButton playing(java.util.function.BooleanSupplier active) { playing=active;return quiet(); }

  @Override public void playDownSound(net.minecraft.client.sounds.SoundManager manager) {
    if (silent) return;
    float pitch=.98f+java.util.concurrent.ThreadLocalRandom.current().nextFloat()*.04f;
    manager.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),pitch,.085f));
  }

  FieldButton navigation(ControlTab tab) {
    navigation = tab;
    return this;
  }

  FieldButton setting() {
    setting = true;
    return this;
  }
  /** Free space left and right of a centered label, together. A longer label is cut short. */
  private static final int LABEL_MARGIN = 4;
  private Tooltip hoverTooltip, clippedTooltip;
  /**
   * Where the pointer was at the last click. Help stays hidden until it moves, so it never covers
   * the row or message the click just changed. Shared because a click often rebuilds the page.
   */
  private static int clickedX = Integer.MIN_VALUE, clickedY = Integer.MIN_VALUE;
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
    super.setTooltip(null);
  }

  @Override
  public void onClick(double mx, double my) {
    clickedX = (int) mx;
    clickedY = (int) my;
    super.onClick(mx, my);
  }

  @Override
  protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
    boolean clickedHere = mx == clickedX && my == clickedY;
    if (!clickedHere && isHovered()) clickedX = clickedY = Integer.MIN_VALUE;
    super.setTooltip(
        isHovered() && !clickedHere
            ? hoverTooltip != null ? hoverTooltip : clippedTooltip()
            : null);
    var font = net.minecraft.client.Minecraft.getInstance().font;
    if (navigation != null) {
      int x = getX(), y = getY();
      int ink = !active ? 0xFF647E90 : selected ? 0xFFBEFAFF : isHoveredOrFocused() ? 0xFFF1FCFF : 0xFFBBCBDA;
      if (isHoveredOrFocused() || selected)
        g.fill(x, y, x + width, y + height, isHoveredOrFocused() ? 0xFF28485C : 0xFF1A3C4D);
      if (selected) g.fill(x, y + 2, x + 2, y + height - 2, 0xFF64E8EE);
      navigation.drawIcon(g, x + 9, y + (height - 9) / 2, selected ? 0xFF6DEEF2 : ink);
      String label = getMessage().getString();
      if (font.width(label) > width - 30)
        label = font.plainSubstrByWidth(label, width - 30 - font.width("…")) + "…";
      g.drawString(font, label, x + 25, y + (height - font.lineHeight) / 2, ink, false);
      return;
    }
    boolean selected=this.selected || playing!=null && playing.getAsBoolean();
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
      g.fill(getX() + 1, getY() + 2, getX() + 3, getY() + height - 2, 0xFF71E6ED);
    if (swatch != null && width <= 32) {
      g.fill(getX()+3,getY()+3,getX()+width-3,getY()+height-3,0xFF000000|swatch);
      return;
    }
    if (swatch != null)
      g.fill(
          getX() + 2,
          getY() + height - 4,
          getX() + width - 2,
          getY() + height - 2,
          0xFF000000 | swatch);
    int textColor = !active ? 0xFF92A9BB : selected ? 0xFFA0F5FF : 0xFFD8E6F3;
    int padding = subtitle == null ? LABEL_MARGIN : 16;
    String fullText = getMessage().getString();
    if (setting && font.width(fullText) <= width - 30) {
      int split = fullText.indexOf(':');
      if (split < 0) split = fullText.indexOf('：');
      if (split > 0 && split < fullText.length() - 1) {
        String label = fullText.substring(0, split).stripTrailing();
        String value = fullText.substring(split + 1).stripLeading();
        int baseline = getY() + (height - font.lineHeight) / 2;
        g.drawString(font, label, getX() + 8, baseline, textColor, false);
        g.drawString(font, value, getX() + width - 8 - font.width(value), baseline,
            active ? 0xFF87EBF2 : textColor, false);
        return;
      }
    }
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
    boolean clipped = font.width(title) > width - (navigation != null ? 30 : subtitle == null ? LABEL_MARGIN : 16)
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

package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.client.FittedScreen;
import com.zerotheabsolute.fieldemitters.client.tutorial.FieldTutorial;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The four sections follow the same chapter order as the lesson player. */
final class LessonIndex extends FittedScreen {
  private static final int WIDTH = 516, HEIGHT = 390, COLUMNS = 2;
  private static final int[] START = {0, 5, 11, 16};
  private static final String[] TITLES = {"build", "rules", "manage", "extras"};
  private final Screen parent;
  private int left, top;

  LessonIndex(Screen parent) {
    super(FieldTutorial.text("title"));
    this.parent = parent;
  }

  @Override public boolean isPauseScreen() { return false; }
  @Override public void onClose() { minecraft.setScreen(parent); }
  @Override public void renderBackground(GuiGraphics graphics, int x, int y, float partial) {}

  private int column(int group) { return left + 12 + group % COLUMNS * 250; }
  private int row(int group) { return top + 32 + group / COLUMNS * 144; }

  @Override protected void init() {
    fit(WIDTH, HEIGHT);
    left = (width - WIDTH) / 2;
    top = (height - HEIGHT) / 2;
    for (int i = 0; i < FieldTutorial.CHAPTERS.size(); i++) {
      String id = FieldTutorial.CHAPTERS.get(i);
      int group = 0;
      while (group + 1 < START.length && i >= START[group + 1]) group++;
      addRenderableWidget(new FieldButton(column(group), row(group) + 16 + (i - START[group]) * 21,
          242, 20, FieldTutorial.text(id + ".title"), b -> FieldTutorial.open(this, id), false)
          .withTooltip(FieldTutorial.text(id + ".step1").getString()));
    }
    addRenderableWidget(new FieldButton(left + WIDTH - 94, top + HEIGHT - 28, 82, 20,
        Component.translatable("screen.fieldemitters.access.back"), b -> onClose(), false));
  }

  @Override public void render(GuiGraphics graphics, int x, int y, float partial) {
    beginFit(graphics);
    try {
      graphics.fill(0, 0, width, height, 0xB0101723);
      graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xFF101E2A);
      graphics.fill(left, top, left + WIDTH, top + 2, 0xFF62D7DA);
      graphics.drawString(font, title, left + 12, top + 12, 0xFFE6F8FF, false);
      for (int i = 0; i < TITLES.length; i++)
        graphics.drawString(font, FieldTutorial.text("index." + TITLES[i]),
            column(i), row(i), 0xFF87E9EB, false);
      graphics.drawString(font, font.plainSubstrByWidth(FieldTutorial.text("keys").getString(), WIDTH - 120),
          left + 12, top + HEIGHT - 22, 0xFFB0CADB, false);
      super.render(graphics, fitMouse(x), fitMouse(y), partial);
    } finally { endFit(graphics); }
  }
}

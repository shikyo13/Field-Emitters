package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.EmitterEntity;
import com.zerotheabsolute.fieldemitters.FieldEmitters;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Renders the real tuner widgets against a detached emitter; no input is forwarded. */
public final class TutorialTunerPreview {
  private static final double TAB_CLICK_SECONDS = 1.0;
  private static final double ZOOM_SECONDS = .6;
  private static final double CONTROL_HOLD_SECONDS = 2.5;
  private static final double EXAMPLE_SECONDS = 1.8;
  private static final double SUBMENU_SECONDS = 2.2;
  private static final float WIDTH = 480, HEIGHT = 180;
  private ControlScreen screen;
  private String chapter;
  private net.minecraft.client.gui.screens.Screen panel;
  private int previousPhase=-1;
  private int windowWidth, windowHeight;

  public static double minimumSeconds(String lesson) {
    return (submenu(lesson) ? SUBMENU_SECONDS : EXAMPLE_SECONDS) + ZOOM_SECONDS + CONTROL_HOLD_SECONDS;
  }

  public void render(GuiGraphics graphics, String lesson, double seconds) {
    var minecraft = Minecraft.getInstance();
    int width = minecraft.getWindow().getGuiScaledWidth();
    int height = minecraft.getWindow().getGuiScaledHeight();
    if (screen == null || !lesson.equals(chapter) || width != windowWidth || height != windowHeight) {
      var block = lesson.equals("towers") ? FieldEmitters.TOWER.get()
          : lesson.equals("rails") ? FieldEmitters.RAIL.get() : FieldEmitters.EMITTER.get();
      var emitter = new EmitterEntity(BlockPos.ZERO, block.defaultBlockState());
      emitter.setLevel(minecraft.level);
      emitter.networkCapacity = (emitter.isTower() ? 1L : 2L) * com.zerotheabsolute.fieldemitters.FieldConfig.capacity();
      emitter.networkEnergy = emitter.networkCapacity * 3 / 4;
      emitter.networkDemand = 35L * com.zerotheabsolute.fieldemitters.FieldConfig.energyPerCell();
      emitter.powered = true;
      emitter.operationStatus = "field_running";
      screen = ControlScreen.tutorialPreview(emitter);
      screen.init(minecraft, width, height);
      chapter = lesson;
      previousPhase=-1;
      windowWidth = width;
      windowHeight = height;
    }
    if (lesson.startsWith("sound-") && !lesson.equals("sound-master")) seconds += EXAMPLE_SECONDS - .45;
    int phase = seconds < TAB_CLICK_SECONDS ? 0 : seconds < (submenu(lesson) ? SUBMENU_SECONDS : EXAMPLE_SECONDS) ? 1 : 2;
    screen.tutorialExample(lesson, phase);
    var page = page(lesson);
    boolean applying = lesson.equals("cards-apply") || lesson.equals("checkpoint-apply");
    boolean opened = applying || seconds >= TAB_CLICK_SECONDS;
    screen.tutorialTab(opened ? page : ControlTab.OVERVIEW);
    if(phase!=previousPhase) {
      panel=screen.lessonPanel(lesson,phase);
      if(panel!=screen)panel.init(minecraft,width,height);
      previousPhase=phase;
    }
    AbstractWidget target = applying ? screen.tutorialApply() : !opened ? null :
        panel instanceof SetupScreen rules ? rules.focus(lesson,phase) :
        panel instanceof AppearanceScreen appearance ? appearance.focus(lesson) :
        lesson.equals("items") ? screen.tutorialItemAdd() : screen.tutorialControl(control(lesson));
    if (target == null) {
      String label = Component.translatable(page.translationKey()).getString();
      target = screen.children().stream().filter(AbstractWidget.class::isInstance)
          .map(AbstractWidget.class::cast).filter(widget -> widget.getMessage().getString().equals(label))
          .findFirst().orElseThrow();
    }
    int[] bounds = screen.tutorialBounds();
    float fit = (float) width / screen.width;
    float overviewScale = Math.min((WIDTH - 12) / bounds[2], (HEIGHT - 8) / bounds[3]);
    float progress = (float) Math.max(0, Math.min(1, (seconds - TAB_CLICK_SECONDS) / ZOOM_SECONDS));
    progress = progress * progress * (3 - 2 * progress);
    float zoom = overviewScale + (.88f - overviewScale) * progress;
    int[] focus = lesson.equals("items") && phase >= 2 ? screen.tutorialItemListBounds()
        : new int[] {target.getX(), target.getY(), target.getWidth(), target.getHeight()};
    float ty = focus[1] + focus[3] / 2f;
    float cx = bounds[0] + bounds[2] / 2f, cy = bounds[1] + bounds[3] / 2f;
    float cameraY=ty;
    float side=WIDTH/(2*zoom);
    float cameraX=Math.max(bounds[0]+side,Math.min(bounds[0]+bounds[2]-side,focus[0]+focus[2]/2f));
    cx+=(cameraX-cx)*progress;
    float margin = HEIGHT / (2 * zoom);
    cameraY = Math.max(bounds[1] + margin, Math.min(bounds[1] + bounds[3] - margin, cameraY));
    cy += (cameraY - cy) * progress;
    graphics.pose().pushPose();
    try {
      graphics.pose().translate(WIDTH / 2, HEIGHT / 2, 500);
      graphics.pose().scale(zoom / fit, zoom / fit, 1);
      graphics.pose().translate(-cx * fit, -cy * fit, 0);
      panel.render(graphics, -10000, -10000, 0);
      graphics.pose().scale(fit, fit, 1);
      int x = focus[0], y = focus[1], w = focus[2], h = focus[3];
      graphics.fill(x - 2, y - 2, x + w + 2, y, 0xFF00D9ED);
      graphics.fill(x - 2, y + h, x + w + 2, y + h + 2, 0xFF00D9ED);
      graphics.fill(x - 2, y, x, y + h, 0xFF00D9ED);
      graphics.fill(x + w, y, x + w + 2, y + h, 0xFF00D9ED);
      float approach = (float) Math.min(1, seconds / .8);
      int cursorX = (int) (focus[0] + focus[2] - 13 + 26 * (1 - approach));
      int cursorY = (int) (ty + Math.min(6, h / 2 - 2) + 18 * (1 - approach));
      for (int line = 0; line < 8; line++)
        graphics.fill(cursorX, cursorY + line, cursorX + 1 + line / 2, cursorY + line + 1, 0xFFFFFFFF);
      graphics.flush();
    } finally { graphics.pose().popPose(); }
  }

  private static boolean submenu(String lesson) {
    return lesson.equals("items") || lesson.equals("age");
  }

  private static ControlTab page(String chapter) {
    return switch (chapter) {
      case "rails" -> ControlTab.PRESETS;
      case "towers" -> ControlTab.FIELD;
      case "sound-master", "sound-power", "sound-impact", "sound-style" -> ControlTab.SOUNDS;
      case "blocking", "directions", "age", "items" -> ControlTab.BLOCKING;
      case "sensor" -> ControlTab.SENSOR;
      case "damage" -> ControlTab.DAMAGE;
      case "cards", "checkpoint", "cards-apply", "checkpoint-apply" -> ControlTab.ACCESS;
      case "studio", "appearance", "formations" -> ControlTab.APPEARANCE;
      default -> ControlTab.OVERVIEW;
    };
  }

  private static Control control(String chapter) {
    return switch (chapter) {
      case "sound-master" -> Control.ALL_FIELD_SOUNDS;
      case "sound-power" -> Control.POWER_ON_OFF_SOUNDS;
      case "sound-impact" -> Control.IMPACT_SOUNDS;
      case "sound-style" -> Control.SOUND_PALETTE;
      case "rails" -> Control.BRIDGE_PRESET;
      case "towers" -> Control.SHAPE;
      case "blocking" -> Control.HOSTILE;
      case "directions" -> Control.RULES_FOR;
      case "age" -> Control.AGE;
      case "items" -> Control.DROPS;
      case "sensor" -> Control.SIGNAL;
      case "damage" -> Control.HIT_INTERVAL;
      case "cards" -> Control.ISSUE_AND_REVOKE_BADGES;
      case "checkpoint" -> Control.INVENTORY_CHECKPOINT;
      case "appearance" -> Control.PATTERN;
      case "formations" -> Control.FORMATION;
      case "setup" -> Control.FIELD;
      default -> Control.TURN_ON;
    };
  }
}

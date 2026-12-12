package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Client budgets never affect which entities a field lets through. */
final class FieldVisuals {
  static final int GLASS = 4, AURORA = 5, STARS = 6, LIQUID = 7, FLUX = 8, CIRCUIT = 9,
      PRISM = 10, HORIZON = 11, SILK = 12, RUNES = 13, STEALTH = 14, OCEAN = 15, FIREFLIES = 16;
  private static final int[] SKY = {0x49FFCD, 0xFF882F, 0x6465FF, 0x86DFFF, 0xB375FF};
  private static final int[] CROWN = {0x8375FF, 0xFFF4C2, 0xAD52F7, 0xF5FFFF, 0xFF84CD};

  static int quality() {
    return FieldConfig.CLIENT_SPEC.isLoaded() ? FieldConfig.VISUAL_QUALITY.get() : 2;
  }

  static int finish() {
    return FieldConfig.CLIENT_SPEC.isLoaded() ? FieldConfig.HARDWARE_FINISH.get() : 0;
  }

  static int finish(EmitterEntity emitter) {
    return emitter.controls.finish==0 ? finish() : emitter.controls.finish;
  }

  static int detail() {
    int q = quality();
    return q == 4 ? FieldConfig.DETAIL.get() : q;
  }

  static int detail(EmitterEntity e) {
    if (FieldRenderClock.preview(e)) return FieldRenderClock.previewDetail;
    int q = detail();
    if (q == 0) return 0;
    var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    double d = e.renderBounds().distanceToSqr(camera);
    return d > 9216 ? 0 : d > 4096 ? Math.min(1, q) : q;
  }

  static float intensity(ControlSettings s) {
    return s.intensity == 0 ? .55f : s.intensity == 2 ? 1.29f : 1;
  }

  static int tint(ControlSettings s, int color) {
    return s.pattern == AURORA && s.palette < 5 ? SKY[s.palette] : color;
  }

  static int accent(ControlSettings s, int color) {
    if (s.pattern == AURORA && s.palette < 5) return CROWN[s.palette];
    return s.pattern == STARS && !s.customAccent ? 0xFFD087 : s.accentColor(color);
  }

  private FieldVisuals() {}
}

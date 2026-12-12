package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.animation.HexFieldPattern;
import com.zeromods.core.animation.ImpactWaves;

/** World-aligned strokes for renderers that replace the material shader. */
final class FieldLattice {
  private static final float[] X = new float[6], Y = new float[6];

  static {
    for (int i = 0; i < 6; i++) {
      X[i] = (float) Math.cos(i * Math.PI / 3);
      Y[i] = (float) Math.sin(i * Math.PI / 3);
    }
  }

  private FieldLattice() {}

  static void draw(float left, float right, float bottom, float top, float ticks,
      ImpactWaves waves, int color, int accent, FieldPattern.Stroke stroke) {
    var style = HexFieldPattern.Style.forAccent(accent);
    for (int col = (int)Math.floor((left - .301f) / .45f); col <= (right + .301f) / .45f; col++) {
      float cx = col * .45f;
      if (cx + .301f < left) continue;
      float offset = (col & 1) * .25980762f;
      int first = (int)Math.ceil((bottom - offset - .301f) / .51961524f);
      for (int row = first; row <= (top - offset + .301f) / .51961524f; row++) {
        float cy = row * .51961524f + offset;
        float hit = waves == ImpactWaves.NONE ? 0 : waves.sample(cx, cy, style);
        float glint = .5f + .5f * (float) Math.cos(cx * .76f - cy * .89f + ticks * .04418f);
        glint *= glint;
        // Opposing cells share an edge. Keep a single owner even during a ripple.
        for (int k = 0; k < 3; k++)
          stroke.draw(cx + X[k]*.30f, cy + Y[k]*.30f, cx + X[k+1]*.30f, cy + Y[k+1]*.30f,
              .012f + hit * .012f, hit > .28f ? style.impactColor() : color,
              Math.min(1, .33f + .16f * glint * glint + .55f * hit));
        if (hit > .12f)
          for (int k = 0; k < 3; k++)
            stroke.draw(cx + X[k]*.25f, cy + Y[k]*.25f, cx + X[k+3]*.25f, cy + Y[k+3]*.25f,
                .018f, accent, hit * .33f);
      }
    }
    if (waves != ImpactWaves.NONE) waves.rings(left, right, bottom, top, accent, style, stroke);
  }
}

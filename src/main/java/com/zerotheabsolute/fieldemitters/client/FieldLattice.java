package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.animation.EnergyColors;
import com.zeromods.core.animation.HexFieldPattern;
import com.zeromods.core.animation.ImpactWaves;
import net.minecraft.util.Mth;

/** World-aligned strokes for renderers that replace the material shader. */
final class FieldLattice {
  private static final float COLUMN = .45f, ROW = .51961524f, CELL = .30f, REACH = CELL + .001f;
  /** The faint second outline inside a cell that the charge is passing through. */
  private static final float INNER_CELL = .245f, INNER_WIDTH = .006f;
  /** Length and width of the lit tips where three edges meet. */
  private static final float JUNCTION = .052f, JUNCTION_WIDTH = .013f;
  /** One edge in this many carries a travelling spark at any moment. */
  private static final int SPARK_SPACING = 7;
  private static final float SPARK_TICKS = 26, SPARK_LENGTH = .62f;
  /** A spark thins and fades towards its tail in this many steps. */
  private static final int SPARK_PARTS = 4;
  private static final float SPARK_WIDTH = .016f, SPARK_ALPHA = .9f;
  /** Blocks from the camera at which sparks, and the finer corners and outlines, fade and end. */
  private static final float SPARK_NEAR = 14, SPARK_FAR = 28, FINE_NEAR = 6, FINE_FAR = 13;
  /** Anything fainter than this is not worth drawing. */
  private static final float FAINT = .06f;
  private static final float[] X = new float[7], Y = new float[7];

  static {
    for (int i = 0; i < 7; i++) {
      X[i] = (float) Math.cos(i * Math.PI / 3);
      Y[i] = (float) Math.sin(i * Math.PI / 3);
    }
  }

  private FieldLattice() {}

  static void draw(float left, float right, float bottom, float top, float ticks, DetailFocus detail,
      ImpactWaves waves, int color, int accent, FieldPattern.Stroke stroke) {
    var style = HexFieldPattern.Style.forAccent(accent);
    int bright = EnergyColors.highlight(accent, .72f);
    for (int col = (int)Math.floor((left - REACH) / COLUMN); col <= (right + REACH) / COLUMN; col++) {
      float cx = col * COLUMN;
      if (cx + REACH < left) continue;
      float offset = (col & 1) * ROW * .5f;
      int first = (int)Math.ceil((bottom - offset - REACH) / ROW);
      for (int row = first; row <= (top - offset + REACH) / ROW; row++) {
        float cy = row * ROW + offset;
        float hit = waves == ImpactWaves.NONE ? 0 : waves.sample(cx, cy, style);
        float charge = .5f + .5f * Mth.cos(cx * .76f - cy * .89f + ticks * .04418f);
        charge *= charge;
        charge *= charge;
        // Opposing cells share an edge. Keep a single owner even during a ripple.
        for (int k = 0; k < 3; k++)
          stroke.draw(cx + X[k]*CELL, cy + Y[k]*CELL, cx + X[k+1]*CELL, cy + Y[k+1]*CELL,
              .010f + .004f * charge + hit * .012f,
              hit > .28f ? style.impactColor() : EnergyColors.mix(color, bright, .55f * charge),
              Math.min(1, .30f + .34f * charge + .55f * hit));
        if (hit > .12f)
          for (int k = 0; k < 3; k++)
            stroke.draw(cx + X[k]*.25f, cy + Y[k]*.25f, cx + X[k+3]*.25f, cy + Y[k+3]*.25f,
                .018f, accent, hit * .33f);
        if (detail.level() == 0) continue;
        float spark = detail.at(cx, cy, SPARK_NEAR, SPARK_FAR);
        if (spark > 0) sparks(cx, cy, hash(col, row), ticks, bright, spark, stroke);
        float near = detail.at(cx, cy, FINE_NEAR, FINE_FAR);
        if (near == 0) continue;
        float tips = near * Math.min(1, .8f * charge + .6f * hit);
        if (tips > FAINT) junctions(cx, cy, tips, bright, stroke);
        float inner = near * (.30f * charge + .5f * hit);
        if (detail.level() > 1 && inner > FAINT)
          for (int k = 0; k < 6; k++)
            stroke.draw(cx + X[k]*INNER_CELL, cy + Y[k]*INNER_CELL,
                cx + X[k+1]*INNER_CELL, cy + Y[k+1]*INNER_CELL, INNER_WIDTH, color, inner);
      }
    }
    if (waves != ImpactWaves.NONE) waves.rings(left, right, bottom, top, accent, style, stroke);
  }

  /** Each cell owns two of its corners, so every corner is drawn once. */
  private static void junctions(float cx, float cy, float alpha, int color, FieldPattern.Stroke stroke) {
    for (int k = 0; k < 2; k++) {
      float x = cx + X[k]*CELL, y = cy + Y[k]*CELL;
      // The three edges at a corner leave it 120 degrees apart, one of them straight outward.
      for (int edge = k; edge < 6; edge += 2)
        stroke.draw(x, y, x + X[edge]*JUNCTION, y + Y[edge]*JUNCTION, JUNCTION_WIDTH, color, alpha);
    }
  }

  private static void sparks(float cx, float cy, int seed, float ticks, int color, float strength,
      FieldPattern.Stroke stroke) {
    if (ticks == 0) return;
    float clock = ticks / SPARK_TICKS + (seed >>> 20) / 4096f;
    int turn = Mth.floor(clock);
    int pick = hash(seed, turn);
    if (Math.floorMod(pick, SPARK_SPACING) != 0) return;
    int k = Math.floorMod(pick >>> 8, 3);
    boolean reverse = (pick & 0x4000) != 0;
    float head = (clock - turn) * (1 + SPARK_LENGTH), tail = head - SPARK_LENGTH;
    float x = cx + X[k]*CELL, y = cy + Y[k]*CELL;
    float dx = (X[k+1] - X[k])*CELL, dy = (Y[k+1] - Y[k])*CELL;
    float step = SPARK_LENGTH / SPARK_PARTS;
    for (int part = 0; part < SPARK_PARTS; part++) {
      float from = Math.max(0, tail + step*part), to = Math.min(1, tail + step*(part + 1));
      if (to <= from) continue;
      if (reverse) {
        from = 1 - from;
        to = 1 - to;
      }
      float shape = (part + 1f) / SPARK_PARTS;
      stroke.draw(x + dx*from, y + dy*from, x + dx*to, y + dy*to, SPARK_WIDTH * shape, color,
          SPARK_ALPHA * strength * shape * shape);
    }
  }

  private static int hash(int a, int b) {
    int h = a * 0x9E3779B1 ^ b * 0x85EBCA77;
    h = (h ^ h >>> 15) * 0x2C1B3C6D;
    return h ^ h >>> 13;
  }
}

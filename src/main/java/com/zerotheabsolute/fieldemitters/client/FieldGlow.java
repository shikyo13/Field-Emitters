package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zeromods.core.animation.HexFieldPattern;
import com.zeromods.core.animation.ImpactWaves;
import com.zerotheabsolute.fieldemitters.EmitterEntity;
import com.zerotheabsolute.fieldemitters.FieldEmitters;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;

/** Colored light that a field casts on the ground beside it and on the posts that project it. */
final class FieldGlow {
  /** Distance from the field and strength of the light there. The last one fades to nothing. */
  private static final float[] REACH = {0, .22f, .5f, 1.05f}, STRENGTH = {.34f, .17f, .075f, 0};
  /** Rings of the profile that stay on the block under the field. */
  private static final int OWN_BLOCK = 2;
  private static final float LIFT = .012f, IMPACT_GAIN = 2.2f;
  /** Distance from the middle of a post and strength of the glow there. It rises behind the housing. */
  private static final float[] POST_REACH = {.22f, .36f, .54f, .84f}, POST_STRENGTH = {0, .40f, .13f, 0};
  /** A block edit beside a field shows in its light within this many ticks. */
  private static final int SURVEY_TICKS = 20;
  private static final float NO_SURFACE = Float.NaN;

  /** Surface heights under one field: its own column and the columns on either side. */
  private record Survey(List<EmitterEntity.Link> links, long time, float[][] heights) {}

  private static final Map<EmitterEntity, Survey> SURVEYS = new WeakHashMap<>();

  private FieldGlow() {}

  private static Survey survey(EmitterEntity e) {
    var old = SURVEYS.get(e);
    long now = e.getLevel().getGameTime();
    if (old != null && old.links == e.links && now - old.time >= 0 && now - old.time < SURVEY_TICKS)
      return old;
    var heights = new float[e.links.size()][];
    for (int n = 0; n < heights.length; n++) {
      var link = e.links.get(n);
      var side = Direction.fromAxisAndDirection(link.normal(), Direction.AxisDirection.POSITIVE);
      heights[n] = new float[3 * (link.length() + 1)];
      for (int i = 0; i <= link.length(); i++) {
        var cell = link.cell(e.getBlockPos(), i, 0);
        heights[n][3*i] = surface(e.getLevel(), cell.relative(side, -1));
        heights[n][3*i + 1] = surface(e.getLevel(), cell);
        heights[n][3*i + 2] = surface(e.getLevel(), cell.relative(side));
      }
    }
    var fresh = new Survey(e.links, now, heights);
    SURVEYS.put(e, fresh);
    return fresh;
  }

  /** The top of the ground below a field cell, or no surface when it is open or walled in. */
  private static float surface(Level level, BlockPos cell) {
    var state = level.getBlockState(cell);
    var here = state.getCollisionShape(level, cell);
    if (!here.isEmpty() && !state.is(FieldEmitters.FIELD.get())) {
      double top = here.max(Direction.Axis.Y);
      return top <= .25 ? (float)(cell.getY() + top) : NO_SURFACE;
    }
    var below = cell.below();
    var ground = level.getBlockState(below).getCollisionShape(level, below);
    if (ground.isEmpty()) return NO_SURFACE;
    double top = ground.max(Direction.Axis.Y);
    return top >= .5 && top <= 1 ? (float)(below.getY() + top) : NO_SURFACE;
  }

  static void ground(EmitterEntity e, int index, float from, float to, float time, float originU,
      float direction, float height, ImpactWaves waves, int color, float strength,
      VertexConsumer v, Matrix4f m) {
    if (!e.controls.light || FieldRenderClock.preview(e)) return;
    var link = e.links.get(index);
    var heights = survey(e).heights[index];
    float breath = strength * (.92f + .08f * Mth.sin(time * .06f));
    for (int i = Math.max(0, Mth.floor(from + .5f)); i <= link.length() && i - .5f < to; i++) {
      float own = heights[3*i + 1];
      if (Float.isNaN(own)) continue;
      float a = Math.max(from, i - .5f), b = Math.min(to, i + .5f);
      float hit = waves == ImpactWaves.NONE ? 0
          : waves.sample(originU + i * direction, height, HexFieldPattern.Style.FIELD);
      float power = breath * (1 + IMPACT_GAIN * hit);
      for (int side = -1; side <= 1; side += 2) {
        boolean open = Math.abs(heights[3*i + 1 + side] - own) < .001f;
        float y = own - e.getBlockPos().getY() + LIFT;
        for (int r = 0; r < (open ? REACH.length - 1 : OWN_BLOCK); r++)
          band(v, m, link, a, b, y, side * REACH[r], side * REACH[r+1],
              color, Math.min(.8f, power * STRENGTH[r]), Math.min(.8f, power * STRENGTH[r+1]));
      }
    }
  }

  /** The field is brightest where it leaves a post. */
  static void post(VertexConsumer v, Matrix4f m, EmitterEntity.Link link, boolean far,
      float bottom, float top, int color, float progress) {
    for (int r = 0; r < POST_REACH.length - 1; r++) {
      float a = POST_REACH[r], b = POST_REACH[r+1];
      upright(v, m, link, far ? link.length() - a : a, far ? link.length() - b : b, bottom, top,
          color, POST_STRENGTH[r] * progress, POST_STRENGTH[r+1] * progress);
    }
  }

  private static void upright(VertexConsumer v, Matrix4f m, EmitterEntity.Link link, float a, float b,
      float bottom, float top, int color, float near, float far) {
    vertex(v, m, link, a, bottom, 0, color, near);
    vertex(v, m, link, b, bottom, 0, color, far);
    vertex(v, m, link, b, top, 0, color, far);
    vertex(v, m, link, a, top, 0, color, near);
  }

  private static void band(VertexConsumer v, Matrix4f m, EmitterEntity.Link link, float a, float b,
      float y, float inner, float outer, int color, float near, float far) {
    vertex(v, m, link, a, y, inner, color, near);
    vertex(v, m, link, b, y, inner, color, near);
    vertex(v, m, link, b, y, outer, color, far);
    vertex(v, m, link, a, y, outer, color, far);
  }

  private static void vertex(VertexConsumer v, Matrix4f m, EmitterEntity.Link link, float along,
      float y, float across, int color, float alpha) {
    boolean alongX = link.dx() != 0;
    float x = .5f + along * link.dx() + (alongX ? 0 : across);
    float z = .5f + along * link.dz() + (alongX ? across : 0);
    v.vertex(m, x, y, z)
        .color((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha)
        .uv(.5f, .5f)
        .overlayCoords(OverlayTexture.NO_OVERLAY)
        .uv2(0xF000F0)
        .normal(0, 1, 0)
        .endVertex();
  }
}

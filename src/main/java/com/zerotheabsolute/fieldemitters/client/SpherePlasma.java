package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zeromods.core.animation.EnergyColors;
import com.zerotheabsolute.fieldemitters.EmitterEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Contours are sampled in 3D so they meet at the seam and both poles. */
final class SpherePlasma {
  private static final float LEVEL = .5f;

  private SpherePlasma() {}

  static void triangle(
      EmitterEntity e,
      VertexConsumer v,
      Matrix4f m,
      ShellMesh mesh, int ai, int bi, int ci,
      float[] energy,
      float progress,
      float opacity,
      double minimum) {
    float an = mesh.noise[ai], bn = mesh.noise[bi], cn = mesh.noise[ci];
    if ((an < LEVEL) == (bn < LEVEL) && (bn < LEVEL) == (cn < LEVEL)) return;
    float hit = energy == null ? 0 : Math.min(1, .55f * (energy[ai] + energy[bi] + energy[ci]));
    Vec3 a = mesh.points[ai].position(), b = mesh.points[bi].position(), c = mesh.points[ci].position();
    if ((an < LEVEL) == (bn < LEVEL)) {
      Vec3 swap = a;
      a = c;
      c = b;
      b = swap;
      float n = an;
      an = cn;
      cn = bn;
      bn = n;
    } else if ((an < LEVEL) == (cn < LEVEL)) {
      Vec3 swap = a;
      a = b;
      b = c;
      c = swap;
      float n = an;
      an = bn;
      bn = cn;
      cn = n;
    }
    Vec3 start = a.lerp(b, (LEVEL - an) / (bn - an)), end = a.lerp(c, (LEVEL - an) / (cn - an));
    Vec3 normal = start.add(end).scale(.5).subtract(.5, 0, .5).normalize();
    float mask =
        SphereRenderer.coverage(
            e,
            Math.atan2(normal.z, normal.x),
            Math.asin(Mth.clamp(normal.y, -1, 1)),
            minimum,
            progress);
    if (mask <= 0) return;
    start = raised(start);
    end = raised(end);
    int tint = e.controls.accentColor(e.color);
    float fade = opacity * mask;
    SphereRenderer.ray(v, m, start, end, tint, .065f + .054f * hit, (.08f + .39f * hit) * fade);
    int core = hit > 0 ? EnergyColors.highlight(tint, .84f * hit) : tint;
    SphereRenderer.ray(v, m, start, end, core, .014f + .035f * hit, (.5f + .50f * hit) * fade);
  }

  private static Vec3 raised(Vec3 p) {
    return p.add(p.subtract(.5, 0, .5).normalize().scale(.025));
  }
}

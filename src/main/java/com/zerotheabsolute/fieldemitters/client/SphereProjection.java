package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zeromods.core.animation.SphereFormation;
import com.zerotheabsolute.fieldemitters.TowerBlock;
import com.zerotheabsolute.fieldemitters.DomeTerrain;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Construction guides have no world entities or collision. */
final class SphereProjection {
  private static final int ARC_SEGMENTS = 64, FAN_RAYS = 12;
  private static final float CORE_WIDTH = .024f, HALO_WIDTH = .10f;
  private static final double SURFACE_OFFSET = .025;
  private static final int CORE_COLOR = 0xE0FFFF;

  private SphereProjection() {}

  static void render(
      SphereFormation style,
      VertexConsumer v,
      Matrix4f matrix,
      int radius,
      double minimum,
      float progress,
      int color, DomeTerrain.Profile terrain) {
    double range = Math.PI / 2 - minimum;
    double front = style.front(progress);
    float fade = Math.min(1, (1 - progress) * 12);
    switch (style) {
      case LASER_CURTAIN -> {
        if (front >= 1) return;
        Vec3 tip = new Vec3(.5, TowerBlock.HEIGHT - .25, .5);
        for (int sign = -1; sign <= 1; sign += 2) {
          double azimuth = sign * front * Math.PI;
          Vec3 previous = SphereRenderer.point(radius, azimuth, minimum);
          for (int i = 0; i <= FAN_RAYS; i++) {
            Vec3 target = SphereRenderer.point(radius, azimuth, minimum + range * i / FAN_RAYS);
            if (terrain == null) SphereRenderer.quad(v, matrix, tip, previous, target, tip, color, .035f * fade);
            else DomeSurface.clip(terrain, List.of(tip, previous, target), polygon -> {
              for (int k = 1; k + 1 < polygon.size(); k++)
                SphereRenderer.quad(v, matrix, polygon.get(0), polygon.get(k), polygon.get(k + 1),
                    polygon.get(k + 1), color, .035f * fade);
            }, null);
            glow(v, matrix, tip, target, color, .3f * fade, terrain);
            previous = target;
          }
          meridian(v, matrix, radius, azimuth, minimum, Math.PI / 2, color, fade, terrain);
        }
      }
      case RISING_RING -> ring(v, matrix, radius, minimum + range * front, color, fade, terrain);
      case PROJECTED_SEED -> {
        if (progress < .27f) {
          Vec3 tip = new Vec3(.5, TowerBlock.HEIGHT - .25, .5);
          Vec3 crown = SphereRenderer.point(radius, 0, Math.PI / 2);
          float strength = Math.min(1, progress / .08f) * Math.min(1, (.27f - progress) / .08f);
          glow(v, matrix, tip, crown, color, strength, terrain);
        }
        if (progress > .13f) ring(v, matrix, radius, Math.PI / 2 - range * front, color, fade, terrain);
      }
      case MERIDIAN_SWEEP -> {
        double end = minimum + range * Math.min(1, progress / .65);
        for (int i = 0; i < SphereFormation.MERIDIANS; i++)
          meridian(
              v,
              matrix,
              radius,
              i * SphereFormation.TAU / SphereFormation.MERIDIANS,
              minimum,
              end,
              color,
              fade, terrain);
      }
      case HEX_ASSEMBLY, PLASMA_DISSOLVE -> {}
    }
  }

  private static void ring(
      VertexConsumer v, Matrix4f m, int radius, double latitude, int color, float alpha, DomeTerrain.Profile terrain) {
    for (int i = 0; i < ARC_SEGMENTS; i++) {
      Vec3 a =
          SphereRenderer.point(
              radius + SURFACE_OFFSET, i * SphereFormation.TAU / ARC_SEGMENTS, latitude);
      Vec3 b =
          SphereRenderer.point(
              radius + SURFACE_OFFSET, (i + 1) * SphereFormation.TAU / ARC_SEGMENTS, latitude);
      glow(v, m, a, b, color, alpha, terrain);
    }
  }

  private static void meridian(
      VertexConsumer v,
      Matrix4f m,
      int radius,
      double azimuth,
      double start,
      double end,
      int color,
      float alpha, DomeTerrain.Profile terrain) {
    for (int i = 0; i < ARC_SEGMENTS / 2; i++) {
      Vec3 a =
          SphereRenderer.point(
              radius + SURFACE_OFFSET, azimuth, start + (end - start) * i * 2 / ARC_SEGMENTS);
      Vec3 b =
          SphereRenderer.point(
              radius + SURFACE_OFFSET, azimuth, start + (end - start) * (i + 1) * 2 / ARC_SEGMENTS);
      glow(v, m, a, b, color, alpha, terrain);
    }
  }

  private static void glow(VertexConsumer v, Matrix4f m, Vec3 a, Vec3 b, int color, float alpha,
      DomeTerrain.Profile terrain) {
    if (terrain != null) {
      clipRay(terrain, a, b, edge -> glow(v, m, edge.a(), edge.b(), color, alpha, null));
      return;
    }
    SphereRenderer.ray(v, m, a, b, color, HALO_WIDTH, .12f * alpha);
    SphereRenderer.ray(v, m, a, b, CORE_COLOR, CORE_WIDTH, .75f * alpha);
  }
  private static void clipRay(DomeTerrain.Profile t, Vec3 a, Vec3 b,
      java.util.function.Consumer<DomeSurface.Edge> draw) {
    var cuts = new java.util.TreeSet<Double>(); cuts.add(0.0); cuts.add(1.0);
    for (int axis : new int[] {0, 2}) {
      double start = axis == 0 ? a.x : a.z, end = axis == 0 ? b.x : b.z;
      if (Math.abs(end - start) < 1e-9) continue;
      for (int i = t.cell(Math.min(start, end)) + 1; i <= t.cell(Math.max(start, end)); i++) {
        double f = (t.edge(i) - start) / (end - start);
        if (f > 0 && f < 1) cuts.add(f);
      }
    }
    double previous = 0;
    for (double f : cuts) {
      if (f <= previous) continue;
      Vec3 p = a.lerp(b, previous), q = a.lerp(b, f), middle = p.lerp(q, .5);
      double floor = t.height(middle.x, middle.z);
      if (p.y >= floor && q.y >= floor) draw.accept(new DomeSurface.Edge(p, q));
      else if ((p.y > floor) != (q.y > floor)) {
        Vec3 cut = p.lerp(q, (floor - p.y) / (q.y - p.y));
        draw.accept(p.y > floor ? new DomeSurface.Edge(p, cut) : new DomeSurface.Edge(cut, q));
      }
      previous = f;
    }
  }

}

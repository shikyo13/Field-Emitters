package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.*;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

final class PlasmaDomeRenderer {
  private static final int LONGITUDES = 128, LATITUDES = 64;

  private record MeshKey(int radius, double minimum) {}
  private static final Map<MeshKey, Vec3[][]> MESHES = new HashMap<>();
  private record Ripple(Vec3 normal, double radius, float fade, double minDot, double maxDot, double width) {}

  private static List<Ripple> ripples(EmitterEntity emitter, float partial) {
    var result = new ArrayList<Ripple>();
    double now = FieldRenderClock.time(emitter, partial);
    var center = SphereField.center(emitter);
    for (var wave : emitter.impactWaves) {
      double seconds = (now - wave.time()) / 20.0;
      double lifetime = emitter.controls.pattern == 2 ? 1.25 : 2;
      if (seconds < 0 || seconds >= lifetime) continue;
      double speed = switch (emitter.controls.pattern) { case 0 -> 6.5; case 2 -> 5; case 3 -> 7; default -> 9; };
      double width = emitter.controls.pattern == 3 ? 1.0 : .6;
      double radius = seconds * speed;
      double low = Math.max(0, (radius - width * 3) / emitter.controls.sphereRadius);
      double high = Math.min(Math.PI, (radius + width * 3) / emitter.controls.sphereRadius);
      result.add(new Ripple(wave.position().subtract(center).normalize(), radius,
          (float) (1 - seconds / lifetime), Math.cos(high), Math.cos(low), width));
    }
    return result;
  }

  private PlasmaDomeRenderer() {}

  static void render(EmitterEntity e, float partial, PoseStack pose, MultiBufferSource buffers) {
    if (!e.controls.visible) return;
    float age = (float) (FieldRenderClock.time(e, partial) - e.transition);
    float progress = e.powered ? Mth.clamp(age / SphereField.FORMATION_TICKS, 0, 1) : 1;
    float opacity = e.powered ? 1 : FieldShutdown.remaining(age);
    if (opacity <= 0) return;
    var vertices = buffers.getBuffer(com.zeromods.core.client.EnergyRenderTypes.SURFACE);
    var matrix = pose.last().pose();
    int radius = e.controls.sphereRadius;
    double depth = Math.min(SphereField.DOME_DEPTH,
        Math.max(0, e.getBlockPos().getY() - e.getLevel().getMinBuildHeight()));
    double minimum = e.controls.dome ? Math.asin(-depth / radius) : -Math.PI / 2;
    double range = Math.PI / 2 - minimum;
    var waves = ripples(e, partial);
    var terrain = e.controls.dome ? DomeSurface.terrain(e) : null;
    DomeSurface.Mesh shell = terrain == null ? null : DomeSurface.mesh(e, terrain, LONGITUDES, LATITUDES);
    if (shell != null) {
      for (var face : shell.faces()) {
        var middle = face.a().add(face.b()).add(face.c()).scale(1.0 / 3).subtract(.5, 0, .5);
        double reference = Math.atan2(middle.z, middle.x);
        for (var p : List.of(face.a(), face.b(), face.c(), face.c())) {
          var normal = p.subtract(.5, 0, .5).normalize();
          double azimuth = Math.atan2(normal.z, normal.x);
          if (azimuth - reference > Math.PI) azimuth -= Math.PI * 2;
          if (azimuth - reference < -Math.PI) azimuth += Math.PI * 2;
          surfaceVertex(e, vertices, matrix, p, azimuth,
              Math.asin(Mth.clamp(normal.y, -1, 1)), progress, opacity, impact(normal, waves, radius));
        }
      }
    } else {
    var mesh = MESHES.computeIfAbsent(new MeshKey(radius, minimum), key -> {
      var points = new Vec3[LONGITUDES + 1][LATITUDES + 1];
      for (int x = 0; x <= LONGITUDES; x++)
        for (int y = 0; y <= LATITUDES; y++)
          points[x][y] = point(radius, x * Math.PI * 2 / LONGITUDES, minimum + range * y / LATITUDES);
      return points;
    });
    var glow = new float[LONGITUDES + 1][LATITUDES + 1];
    for (int x = 0; x <= LONGITUDES; x++)
      for (int y = 0; y <= LATITUDES; y++)
        glow[x][y] = impact(mesh[x][y].subtract(.5, 0, .5).scale(1.0 / radius), waves, radius);
    for (int x = 0; x < LONGITUDES; x++)
      for (int y = 0; y < LATITUDES; y++) {
        surfaceVertex(e, vertices, matrix, mesh[x][y], (x) * Math.PI * 2 / LONGITUDES, minimum + range * (y) / LATITUDES, progress, opacity, glow[x][y]);
        surfaceVertex(e, vertices, matrix, mesh[x+1][y], (x+1) * Math.PI * 2 / LONGITUDES, minimum + range * (y) / LATITUDES, progress, opacity, glow[x+1][y]);
        surfaceVertex(e, vertices, matrix, mesh[x+1][y+1], (x+1) * Math.PI * 2 / LONGITUDES, minimum + range * (y+1) / LATITUDES, progress, opacity, glow[x+1][y+1]);
        surfaceVertex(e, vertices, matrix, mesh[x][y+1], (x) * Math.PI * 2 / LONGITUDES, minimum + range * (y+1) / LATITUDES, progress, opacity, glow[x][y+1]);
      }
    }
    if (shell != null) SphereRenderer.renderRim(e, buffers.getBuffer(FieldRenderType.ENERGY),
        matrix, shell, progress, opacity, minimum);
    if (e.powered && progress < 1 && e.controls.animation)
      SphereProjection.render(e.controls.projection, buffers.getBuffer(FieldRenderType.ENERGY),
          matrix, radius, minimum, progress, e.color, terrain);
  }

  private static float impact(Vec3 normal, List<Ripple> waves, int radius) {
    float strongest = 0, total = 0;
    for (var wave : waves) {
      double dot = normal.dot(wave.normal());
      if (dot < wave.minDot() || dot > wave.maxDot()) continue;
      double arc = Math.acos(Mth.clamp(dot, -1, 1)) * radius;
      double band = (arc - wave.radius()) / wave.width();
      float crest = (float) Math.exp(-band * band) * wave.fade();
      strongest = Math.max(strongest, crest);
      total += crest;
    }
    return strongest + (1 - strongest) * (float) (1 - Math.exp(-(total - strongest)));
  }

  private static void surfaceVertex(EmitterEntity e, VertexConsumer v, Matrix4f matrix,
      Vec3 p, double azimuth, double elevation, float progress, float opacity, float impact) {
    int flags = e.controls.pattern | 4 | (e.controls.dome ? 0 : 8) | (e.controls.animation ? 0 : 16);
    int formation = e.controls.projection.ordinal();
    int accent = e.controls.accentColor(e.color);
    double depth = Math.min(SphereField.DOME_DEPTH,
        Math.max(0, e.getBlockPos().getY() - e.getLevel().getMinBuildHeight()));
    double minimum = e.controls.dome ? Math.asin(-depth / e.controls.sphereRadius) : -Math.PI / 2;
    float reveal = SphereRenderer.coverage(e, azimuth, elevation, minimum, progress);
    float edge = e.controls.animation && progress > 0 && progress < 1
        ? e.controls.projection.edge(azimuth, (elevation - minimum) / (Math.PI / 2 - minimum),
            SphereRenderer.shellNoise(p.subtract(.5, 0, .5).normalize(), 0), progress) : 0;
    int color = com.zeromods.core.animation.EnergyColors.mix(e.color, 0xFFFFFF, edge * .65f);
    impact = Math.max(impact, edge * .65f);
    v.addVertex(matrix, (float)p.x, (float)p.y, (float)p.z)
        .setColor((color >> 16 & 255)/255f, (color >> 8 & 255)/255f, (color & 255)/255f, opacity * reveal)
        .setUv((float)azimuth, (float)elevation)
        .setOverlay((Math.round(impact * 32767) << 16) | formation)
        .setLight((32767 << 16) | flags)
        .setNormal((accent >> 16 & 255)/255f, (accent >> 8 & 255)/255f, (accent & 255)/255f);
  }

  private static Vec3 point(double radius, double azimuth, double elevation) {
    double horizontal = Math.cos(elevation) * radius;
    return new Vec3(.5 + Math.cos(azimuth) * horizontal, Math.sin(elevation) * radius,
        .5 + Math.sin(azimuth) * horizontal);
  }
}

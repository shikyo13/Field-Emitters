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


final class SphereRenderer {
  private static final float IDLE_ALPHA = .085f;

  record Ripple(Vec3 normal, double radius, float fade, double minDot, double maxDot) {}

  private static List<Ripple> ripples(EmitterEntity emitter, float partial) {
    if (emitter.impactWaves.isEmpty()) return List.of();
    var result = new ArrayList<Ripple>();
    double now = FieldRenderClock.time(emitter, partial);
    var center = SphereField.center(emitter);
    for (var wave : emitter.impactWaves) {
      double seconds = (now - wave.time()) / 20.0;
      if (seconds < 0 || seconds >= 2) continue;
      double radius = seconds * switch (emitter.controls.pattern) {
        case 0 -> 5.5;
        case 2 -> 4.0;
        case 3 -> 7.0;
        case 4, 6, 10 -> 13.7;
        default -> 9.0;
      };
      double low = Math.max(0, (radius - 2.7) / emitter.controls.sphereRadius);
      double high = Math.min(Math.PI, (radius + 2.7) / emitter.controls.sphereRadius);
      result.add(new Ripple(wave.position().subtract(center).normalize(), radius,
          (float) (1 - seconds / 2), Math.cos(high), Math.cos(low)));
    }
    return result;
  }

  private SphereRenderer() {}

  static void render(EmitterEntity e, float partial, PoseStack pose, MultiBufferSource buffers) {
    if (!e.controls.visible) return;
    float age = (float) (FieldRenderClock.time(e, partial) - e.transition);
    float progress = e.powered ? Mth.clamp(age / SphereField.FORMATION_TICKS, 0, 1) : 1;
    float opacity = e.powered ? 1 : FieldShutdown.remaining(age);
    if (opacity <= 0) return;
    var matrix = pose.last().pose();
    int radius = e.controls.sphereRadius;
    var terrain = e.controls.dome ? DomeSurface.terrain(e) : null;
    double minimum = terrain == null ? -Math.PI / 2 : Math.asin(terrain.bottom / radius);
    var mesh = ShellMesh.get(e, terrain, minimum);
    var material = (FieldMaterial.supported() || e.controls.pattern >= 4) ? new FieldMaterial(e, partial, matrix, buffers) : null;
    var vertices = material == null ? buffers.getBuffer(FieldRenderType.ENERGY) : material.vertices();
    var waves = ripples(e, partial);
    boolean forming = progress < 1 && e.controls.animation;
    boolean impacts = !waves.isEmpty();
    boolean plasma = material == null && e.controls.pattern == 3;
    float seconds = e.controls.animation ? FieldRenderClock.phase(e, partial) / 20 : 0;
    if (forming || impacts || plasma) {
      for (int i = 0; i < mesh.points.length; i++) {
        var p = mesh.points[i];
        if (forming)
          mesh.reveal[i] = e.controls.projection.coverage(p.angle(), p.height(),
              e.controls.projection == com.zeromods.core.animation.SphereFormation.PLASMA_DISSOLVE
                  ? shellNoise(p.normal(), 0) : 0, progress);
        if (impacts) mesh.impact[i] = ripple(p.normal(), waves, radius);
        if (plasma) mesh.noise[i] = shellNoise(p.normal(), seconds);
      }
    }
    int accent = e.controls.accentColor(e.color);
    Vec3 eye = material == null && !FieldRenderClock.preview(e)
        ? net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
            .subtract(SphereField.center(e)).scale(1.0/radius) : null;
    double eyeDistance = eye == null ? 0 : eye.lengthSqr();
    for (int i : mesh.indices) {
      var sample = mesh.points[i];
      var p = sample.position();
      float reveal = forming ? mesh.reveal[i] : progress;
      float edge = forming ? 4 * reveal * (1 - reveal) : 0;
      float hit = impacts ? mesh.impact[i] : 0;
      if (material != null) {
        var n = sample.normal();
        material.vertex((float)p.x, (float)p.y, (float)p.z, (float)n.x, (float)n.y, (float)n.z,
            opacity * reveal, hit, edge);
      } else {
        int color = hit > 0 || edge > 0
            ? com.zeromods.core.animation.EnergyColors.mix(e.color, accent, Math.max(hit, edge)) : e.color;
        float rim = 0;
        if (eye != null) {
          double dot = sample.normal().dot(eye);
          float grazing = 1 - (float)(Math.abs(1 - dot) / Math.sqrt(Math.max(1e-9, eyeDistance + 1 - 2*dot)));
          rim = grazing * grazing * (e.controls.pattern == 1 ? .35f : .14f);
        }
        vertex(vertices, matrix, p, color,
            Math.min(1, (IDLE_ALPHA + rim + hit * .60f) * reveal + .48f * edge) * opacity);
      }
    }
    if (plasma) {
      for (int j = 0; j < mesh.indices.length; j += 4) {
        int a = mesh.indices[j], b = mesh.indices[j+1], c = mesh.indices[j+2], d = mesh.indices[j+3];
        SpherePlasma.triangle(e, vertices, matrix, mesh, a, b, c, progress, opacity, minimum);
        if (c != d) SpherePlasma.triangle(e, vertices, matrix, mesh, a, c, d, progress, opacity, minimum);
      }
    }
    if (impacts && e.controls.pattern == 1 && progress >= 1)
      ShellDetails.rings(e, vertices, matrix, terrain, waves, opacity);
    if (terrain != null) renderRim(e, vertices, matrix, mesh, progress, opacity, minimum);
    if (material == null && (e.controls.pattern == 0 || e.controls.pattern == 2))
      ShellDetails.draw(e, vertices, matrix, mesh, seconds, progress, opacity, minimum, waves, terrain);
    if (e.controls.pattern >= 4)
      SurfaceDetails.draw(e,mesh,vertices,matrix,terrain,minimum,progress,opacity,seconds,waves);
    if (forming) SphereProjection.render(e.controls.projection, vertices, matrix, radius, minimum,
        progress, e.color, terrain);
  }

  static float ripple(Vec3 normal, List<Ripple> waves, int radius) {
    float energy = 0;
    for (int i = 0; i < waves.size(); i++) {
      var wave = waves.get(i);
      double dot = normal.dot(wave.normal());
      if (dot < wave.minDot() || dot > wave.maxDot()) continue;
      double arc = Math.acos(Mth.clamp(dot, -1, 1)) * radius;
      double band = (arc - wave.radius()) / Math.max(.54, radius * .042);
      float crest = (float)Math.exp(-band * band) * wave.fade();
      energy += (1 - energy) * crest;
    }
    return energy;
  }

  private static void renderRim(EmitterEntity e, VertexConsumer v, Matrix4f matrix, ShellMesh mesh,
      float progress, float opacity, double minimum) {
    int core = com.zeromods.core.animation.EnergyColors.mix(e.color, 0xFFFFFF, .65f);
    for (var rim : mesh.rim) {
      float fade = opacity * ShellDetails.visibility(e, rim.direction(), minimum, progress);
      if (fade <= 0) continue;
      rim.halo().draw(v,matrix,e.color,.24f * fade);
      rim.haloCross().draw(v,matrix,e.color,.24f * fade);
      rim.core().draw(v,matrix,core,.95f * fade);
      rim.coreCross().draw(v,matrix,core,.95f * fade);
    }
  }

  static float shellNoise(Vec3 normal, float seconds) {
    return com.zeromods.core.animation.PlasmaSurface.noise(
        normal.x * 3, normal.y * 3, normal.z * 3, seconds);
  }

  static void ray(
      VertexConsumer vertices,
      Matrix4f matrix,
      Vec3 start,
      Vec3 end,
      int color,
      float width,
      float alpha) {
    var direction = end.subtract(start).normalize();
    var across = direction.cross(new Vec3(0, 1, 0));
    if (across.lengthSqr() < .001) across = direction.cross(new Vec3(1, 0, 0));
    across = across.normalize().scale(width);
    var other = direction.cross(across).normalize().scale(width);
    quad(
        vertices,
        matrix,
        start.subtract(across),
        end.subtract(across),
        end.add(across),
        start.add(across),
        color,
        alpha);
    quad(
        vertices,
        matrix,
        start.subtract(other),
        end.subtract(other),
        end.add(other),
        start.add(other),
        color,
        alpha);
  }

  static float coverage(
      EmitterEntity e, double azimuth, double elevation, double minimum, float progress) {
    if (progress >= 1) return 1;
    if (progress <= 0) return 0;
    if (!e.controls.animation) return progress;
    Vec3 normal = point(1, azimuth, elevation).subtract(.5, 0, .5);
    return e.controls.projection.coverage(
        azimuth, (elevation - minimum) / (Math.PI / 2 - minimum), shellNoise(normal, 0), progress);
  }

  static Vec3 point(double radius, double azimuth, double elevation) {
    double horizontal = Math.cos(elevation) * radius;
    return new Vec3(
        .5 + Math.cos(azimuth) * horizontal,
        Math.sin(elevation) * radius,
        .5 + Math.sin(azimuth) * horizontal);
  }

  static void quad(
      VertexConsumer v, Matrix4f matrix, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float alpha) {
    vertex(v, matrix, a, color, alpha);
    vertex(v, matrix, b, color, alpha);
    vertex(v, matrix, c, color, alpha);
    vertex(v, matrix, d, color, alpha);
  }

  private static void vertex(VertexConsumer v, Matrix4f matrix, Vec3 p, int color, float alpha) {
    v.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z)
        .setColor(
            (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha)
        .setUv(.5f, .5f)
        .setOverlay(OverlayTexture.NO_OVERLAY)
        .setLight(0xF000F0)
        .setNormal(0, 1, 0);
  }
}

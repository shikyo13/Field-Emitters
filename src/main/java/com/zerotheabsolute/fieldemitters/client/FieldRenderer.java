package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.*;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.*;
import org.joml.Matrix4f;

/** One depth-tested alpha pass: no consumer survives a buffer switch, no additive whiteout. */
public final class FieldRenderer implements BlockEntityRenderer<EmitterEntity> {
  public FieldRenderer(BlockEntityRendererProvider.Context c) {}

  public boolean shouldRenderOffScreen(EmitterEntity e) {
    return true;
  }

  public int getViewDistance() {
    return FieldConfig.fieldRenderDistance();
  }

  @Override
  public boolean shouldRender(EmitterEntity e, Vec3 camera) {
    if (Vec3.atCenterOf(e.getBlockPos()).distanceToSqr(camera) <= 128 * 128) return true;
    return fieldInRange(e, camera);
  }

  private boolean fieldInRange(EmitterEntity e, Vec3 camera) {
    // A nearby part of a long field remains visible even when its owning post is farther away.
    var bounds = e.renderBounds();
    double x = Math.max(bounds.minX - camera.x, Math.max(0, camera.x - bounds.maxX));
    double y = Math.max(bounds.minY - camera.y, Math.max(0, camera.y - bounds.maxY));
    double z = Math.max(bounds.minZ - camera.z, Math.max(0, camera.z - bounds.maxZ));
    double distance = getViewDistance();
    return x * x + y * y + z * z <= distance * distance;
  }

  public AABB getRenderBoundingBox(EmitterEntity e) {
    return e.renderBounds();
  }

  public void renderPreview(EmitterEntity emitter, float ticks, PoseStack pose,
      MultiBufferSource buffers) {
    FieldRenderClock.preview(emitter, ticks, () -> renderProjection(emitter, 0, pose, buffers));
  }

  public void renderPreviewHardware(EmitterEntity emitter, float ticks, PoseStack pose,
      MultiBufferSource buffers) {
    FieldRenderClock.preview(emitter, ticks, () -> renderHardware(emitter, 0, pose, buffers,
        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY));
  }

  private void renderHardware(EmitterEntity e, float partial, PoseStack pose,
      MultiBufferSource buffers, int light, int overlay) {
    if (e.isRail()) RailHardwareRenderer.render(e, partial, pose, buffers, light, overlay);
    else EmitterHardwareRenderer.render(e, partial, pose, buffers, light, overlay);
  }

  public void render(
      EmitterEntity e,
      float partial,
      PoseStack pose,
      MultiBufferSource buffers,
      int light,
      int overlay) {
    if (e.getLevel() == null) return;
    if (!FieldRenderClock.preview(e) && !FieldRenderTracking.current(e)) return;
    if (!FieldRenderClock.preview(e)) FieldRenderTracking.rendered(e);
    renderHardware(e, partial, pose, buffers, light, overlay);
    renderProjection(e, partial, pose, buffers);
  }

  private void renderProjection(EmitterEntity e, float partial, PoseStack pose, MultiBufferSource buffers) {
    if (FieldRenderClock.age(e, FieldRenderClock.time(e, partial)) < HardwareAssembly.duration(e)) return;
    if (!FieldRenderClock.preview(e) && !fieldInRange(e,
        net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())) return;
    if (!FieldRenderClock.preview(e)) {
      if (com.zeromods.core.client.ShaderPackCompat.shadowPass()) return;
      if (FieldEffects.defer(e, pose,
          (copy, target) -> drawProjection(e, partial, copy, target))) return;
    }
    drawProjection(e, partial, pose, buffers);
  }

  private void drawProjection(EmitterEntity e, float partial, PoseStack pose, MultiBufferSource buffers) {
    FieldPower.render(e,partial,pose,buffers);
    if (e.isTower()) {
      if (!FieldRenderClock.preview(e)) FieldGuide.render(e, pose, buffers);
      SphereRenderer.render(e, partial, pose, buffers);
      return;
    }
    if (e.isRail()) {
      if (!FieldRenderClock.preview(e)) FieldGuide.render(e, pose, buffers);
      RailRenderer.render(e, partial, pose, buffers);
      return;
    }
    float time = e.controls.animation && FieldPower.motion() && FieldPower.nearby(e,40)
        ? FieldRenderClock.phase(e, partial) : 0;
    float age = (float) (FieldRenderClock.time(e, partial) - e.transition);
    float charge = e.powered ? Mth.clamp(age / 12, 0, 1) : FieldShutdown.remaining(age);
    if (!FieldRenderClock.preview(e)) FieldGuide.render(e, pose, buffers);
    if (!e.powered && charge == 0) return;
    var m = pose.last().pose();
    var material = (FieldMaterial.supported() || e.controls.pattern >= 4) ? new FieldMaterial(e, partial, m, buffers) : null;
    var v = material == null ? buffers.getBuffer(FieldRenderType.ENERGY) : material.vertices();
    int color = FieldVisuals.tint(e.controls,e.color);
    // An exposed lens, segmented calibration orbit and rising charge packets animate the hardware.
    for (int side = 0; side < 4; side++) {
      pose.pushPose();
      pose.translate(.5, 0, .5);
      pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * 90));
      var railMatrix = pose.last().pose();
      // Each sleeve has a shorter perimeter and its own recessed light pipe.
      for (int i = 0; i < 5; i++) {
        float local = Mth.clamp(charge * 5 - i, 0, 1);
        if (local == 0) break;
        float radius = .286f - i * .018f;
        float half = (radius - .044f) * .16f;
        float start = .127f + (i + 1) * .7022f;
        float phase = Mth.frac(time * .018f - i * .21f);
        float y = start + .150f + phase * .340f;
        float z = -radius - .006f;
        float glow = local * Mth.sin(phase * Mth.PI);
        quad(v, railMatrix, -half, y, z, half, y, z, half, y + .076f, z, -half, y + .076f, z,
            color, glow * .66f);
        half *= 1.55f;
        z -= .001f;
        quad(v, railMatrix, -half, y - .017f, z, half, y - .017f, z, half, y + .093f, z,
            -half, y + .093f, z, color, glow * .14f);
      }
      pose.popPose();
    }
    float lensY = 4.760f + charge * (.018f + Mth.sin(time * .035f) * .014f);
    // The four gaps between the conductors frame a travelling pair of arcs.
    for (int ring = 0; ring < 2; ring++) {
      for (int i = 0; i < 32; i++) {
        double a = (i / 8) * Math.PI / 2 + (i % 8 - 4) * .105;
        float pulse = Mth.sin(i * Mth.PI / 4 + time * (ring == 0 ? .075f : -.075f));
        ring(v, m, a, a + .088, .201f + ring * .08f, lensY + (ring == 0 ? -.042f : .042f),
            color, charge * (.50f + .24f * pulse));
      }
    }
    pose.pushPose();
    pose.translate(.5, lensY, .5);
    pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(time * .8f));
    var lensMatrix = pose.last().pose();
    for (int side = 0; side < 4; side++) {
      double a = side * Math.PI / 2, b = (side + 1) * Math.PI / 2;
      float x1 = (float) Math.cos(a) * .125f,
          z1 = (float) Math.sin(a) * .125f,
          x2 = (float) Math.cos(b) * .125f,
          z2 = (float) Math.sin(b) * .125f;
      quad(v, lensMatrix, 0, .170f, 0, x1, 0, z1, x2, 0, z2, 0, .170f, 0, 0xC9F8FF, charge * .68f);
      quad(v, lensMatrix, 0, -.155f, 0, x2, 0, z2, x1, 0, z1, 0, -.155f, 0, color, charge * .65f);
    }
    pose.popPose();
    if (!e.controls.visible) return;
    float progress = FieldPattern.progress(e, age);
    if (progress <= 0) return;
    boolean glowing = FieldVisuals.detail(e) > 0 && e.controls.pattern != FieldVisuals.STEALTH;
    float glow = progress * FieldVisuals.intensity(e.controls);
    for (int n = 0; n < e.links.size(); n++) {
      var link = e.links.get(n);
      if (progress>=1) FieldWeather.plane(e,link,v,m,partial,1);
      float extent = e.controls.formation != 0 ? link.length()
          : e.powered ? Math.min(link.length(), age / 2) : link.length() * FieldShutdown.remaining(age);
      if (extent <= .5f) continue;
      var uAxis = link.dx() != 0 ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1);
      var vAxis = new Vec3(0, 1, 0);
      var detail = DetailFocus.of(e, link, uAxis, vAxis);
      var waves = FieldPattern.waves(e, link, uAxis, vAxis, partial);
      float originU = (link.dx() != 0 ? e.getBlockPos().getX() - e.root.getX()
          : e.getBlockPos().getZ() - e.root.getZ()) + .5f;
      float direction = link.dx() != 0 ? link.dx() : link.dz();
      float originY = e.getBlockPos().getY() - e.root.getY();
      // Each level run shares one surface, including partial ends of a moving front.
      for (int i = 0; i <= link.length(); ) {
        int first = i;
        int ground = link.ground()[i++];
        while (i <= link.length() && link.ground()[i] == ground) i++;
        float from = Math.max(0, first - .5f), to = Math.min(i - .5f, extent);
        if (to <= from) break;
        float floor = ground - e.getBlockPos().getY() + .035f, top = floor + 4.93f;
        float left = originU + Math.min(from * direction, to * direction);
        float right = originU + Math.max(from * direction, to * direction);
        FieldPattern.Stroke stroke = (x1, y1, x2, y2, w, tint, alpha) -> clippedStrip(v, m, link,
            (x1 - originU) * direction, y1 - originY, (x2 - originU) * direction, y2 - originY,
            w, tint, alpha, from, to, floor, top);
        boolean projected = FieldPattern.projected(e);
        var frame = projected && progress < 1
            ? new com.zeromods.core.animation.PlanarProjection.Frame(
                Math.min(originU, originU + link.length() * direction),
                Math.max(originU, originU + link.length() * direction),
                floor + originY, top + originY, originU, top + originY - .25f, false)
            : null;

        if (material != null) {
          material.plane(link.normal());
          material.sheet(left, right, floor + originY, top + originY, progress, e, waves,
              frame, false, link.length()*5, (u, h, alpha, hit, front, ink) -> {
                float distance = (u - originU) * direction;
                material.vertex(.5f + distance * link.dx(), h - originY, .5f + distance * link.dz(),
                    u, h, ink, alpha, hit, front);
              });
          FieldPattern.guides(e, frame, progress, stroke);
        } else if (frame != null) {
          FieldPattern.project(left, right, floor + originY, top + originY, time, detail, waves,
              color, e.controls, progress, frame, (x, y, X, Y, tint, a, b, d, f) -> {
                projectionVertex(v, m, link, (x - originU) * direction, y - originY, tint, a);
                projectionVertex(v, m, link, (X - originU) * direction, y - originY, tint, b);
                projectionVertex(v, m, link, (X - originU) * direction, Y - originY, tint, d);
                projectionVertex(v, m, link, (x - originU) * direction, Y - originY, tint, f);
              }, stroke);
        } else {
          FieldPattern.render(left, right, floor + originY, top + originY, time, detail, waves,
              color, e.controls, progress, stroke);
        }
        if (glowing) {
          FieldGlow.ground(e, n, from, to, time, originU, direction, floor + originY, waves,
              color, glow, v, m);
          if (first == 0) FieldGlow.post(v, m, link, false, floor, top, color, glow);
          if (i > link.length() && extent >= link.length())
            FieldGlow.post(v, m, link, true, floor, top, color, glow);
        }
        if (projected) continue;
        fieldEdge(v, m, link, from, to, top, -1, color, progress);
        fieldEdge(v, m, link, from, to, floor, 1, color, progress);
        if (first > 0) {
          float previous = link.ground()[first - 1] - e.getBlockPos().getY() + .035f;
          strip(v, m, link, from, previous + 4.93f, from, top, EDGE_RADIUS, color, EDGE_ALPHA * progress);
          strip(v, m, link, from, previous, from, floor, EDGE_RADIUS, color, EDGE_ALPHA * progress);
        }
        if (extent < link.length() && extent > from && extent <= to) {
          float fade = Math.min(1, (link.length() - extent) * 3) * progress;
          float trail = Math.max(from, extent - .32f);
          strip(v, m, link, trail, floor, trail, top, .035f, color, .23f * fade);
          strip(v, m, link, extent, floor, extent, top, .14f, color, .30f * fade);
          strip(v, m, link, extent, floor, extent, top, .022f,
              com.zeromods.core.animation.EnergyColors.highlight(e.controls.accentColor(color), .55f), .90f * fade);
        }
      }
    }
  }

  private static final float EDGE_RADIUS = .015f;
  private static final float EDGE_ALPHA = .80f;

  // Both borders cast their glow into the field, clear of the ground and ceiling.
  private static void fieldEdge(VertexConsumer v, Matrix4f m, EmitterEntity.Link link,
      float from, float to, float edge, int inward, int color, float progress) {
    float start = edge + inward * EDGE_RADIUS;
    float end = edge + inward * .225f;
    float glow = .26f * progress;
    projectionVertex(v, m, link, from, start, color, glow);
    projectionVertex(v, m, link, to, start, color, glow);
    projectionVertex(v, m, link, to, end, color, 0);
    projectionVertex(v, m, link, from, end, color, 0);
    strip(v, m, link, from, edge, to, edge, EDGE_RADIUS, color, EDGE_ALPHA * progress);
  }

  private static void projectionVertex(
      VertexConsumer v,
      Matrix4f m,
      EmitterEntity.Link link,
      float x,
      float y,
      int color,
      float alpha) {
    vertex(v, m, .5f + x * link.dx(), y, .5f + x * link.dz(), color, alpha);
  }

  private static void clippedStrip(
      VertexConsumer v,
      Matrix4f m,
      EmitterEntity.Link l,
      float x1,
      float y1,
      float x2,
      float y2,
      float w,
      int c,
      float a,
      float left,
      float right,
      float bottom,
      float top) {
    float dx = x2 - x1, dy = y2 - y1, lo = 0, hi = 1;
    if (Math.abs(dx) < .00001) {
      if (x1 < left || x1 > right) return;
    } else {
      float t1 = (left - x1) / dx, t2 = (right - x1) / dx;
      lo = Math.max(lo, Math.min(t1, t2));
      hi = Math.min(hi, Math.max(t1, t2));
    }
    if (Math.abs(dy) < .00001) {
      if (y1 < bottom || y1 > top) return;
    } else {
      float t1 = (bottom - y1) / dy, t2 = (top - y1) / dy;
      lo = Math.max(lo, Math.min(t1, t2));
      hi = Math.min(hi, Math.max(t1, t2));
    }
    if (hi > lo) strip(v, m, l, x1 + dx * lo, y1 + dy * lo, x1 + dx * hi, y1 + dy * hi, w, c, a);
  }

  private static void ring(
      VertexConsumer v, Matrix4f m, double a, double b, float r, float y, int c, float alpha) {
    float w = .017f;
    quad(
        v,
        m,
        .5f + (float) Math.cos(a) * (r - w),
        y,
        .5f + (float) Math.sin(a) * (r - w),
        .5f + (float) Math.cos(b) * (r - w),
        y,
        .5f + (float) Math.sin(b) * (r - w),
        .5f + (float) Math.cos(b) * (r + w),
        y,
        .5f + (float) Math.sin(b) * (r + w),
        .5f + (float) Math.cos(a) * (r + w),
        y,
        .5f + (float) Math.sin(a) * (r + w),
        c,
        alpha);
  }

  private static void panel(
      VertexConsumer v,
      Matrix4f m,
      EmitterEntity.Link l,
      float x1,
      float y1,
      float x2,
      float y2,
      int c,
      float a) {
    plane(v, m, l, x1, y1, x2, y1, x2, y2, x1, y2, c, a);
  }

  private static void strip(
      VertexConsumer v,
      Matrix4f m,
      EmitterEntity.Link l,
      float x1,
      float y1,
      float x2,
      float y2,
      float w,
      int c,
      float a) {
    float dx = x2 - x1, dy = y2 - y1, len = (float) Math.sqrt(dx * dx + dy * dy);
    if (len < .0001) return;
    float px = -dy / len * w, py = dx / len * w;
    plane(v, m, l, x1 + px, y1 + py, x2 + px, y2 + py, x2 - px, y2 - py, x1 - px, y1 - py, c, a);
  }

  private static void plane(
      VertexConsumer v,
      Matrix4f m,
      EmitterEntity.Link l,
      float x1,
      float y1,
      float x2,
      float y2,
      float x3,
      float y3,
      float x4,
      float y4,
      int c,
      float a) {
    quad(
        v,
        m,
        .5f + x1 * l.dx(),
        y1,
        .5f + x1 * l.dz(),
        .5f + x2 * l.dx(),
        y2,
        .5f + x2 * l.dz(),
        .5f + x3 * l.dx(),
        y3,
        .5f + x3 * l.dz(),
        .5f + x4 * l.dx(),
        y4,
        .5f + x4 * l.dz(),
        c,
        a);
  }

  private static void quad(
      VertexConsumer v,
      Matrix4f m,
      float x1,
      float y1,
      float z1,
      float x2,
      float y2,
      float z2,
      float x3,
      float y3,
      float z3,
      float x4,
      float y4,
      float z4,
      int c,
      float a) {
    vertex(v, m, x1, y1, z1, c, a);
    vertex(v, m, x2, y2, z2, c, a);
    vertex(v, m, x3, y3, z3, c, a);
    vertex(v, m, x4, y4, z4, c, a);
  }

  private static void vertex(
      VertexConsumer v, Matrix4f m, float x, float y, float z, int c, float a) {
    v.vertex(m, x, y, z)
        .color((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, a)
        .uv(.5f, .5f)
        .overlayCoords(OverlayTexture.NO_OVERLAY)
        .uv2(0xF000F0)
        .normal(0, 1, 0).endVertex();
  }
}

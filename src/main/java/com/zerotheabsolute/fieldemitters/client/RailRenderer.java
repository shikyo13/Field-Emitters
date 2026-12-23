package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.*;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class RailRenderer {
  private static final float FIELD_START = RailBeamGeometry.START;
  /** Half width and strength of the thin outline around a field. */
  private static final float EDGE_WIDTH = .012f, EDGE_ALPHA = .75f;
  /** Half width and strength of the bright front that leads a field as it sweeps open. */
  private static final float FRONT_WIDTH = .025f, FRONT_ALPHA = .9f;
  /** Blocks before the far rail over which the front fades into the outline. */
  private static final float FRONT_FADE = 1 / 3f;

  private static float fieldEnd(EmitterEntity.Link link) {
    return RailBeamGeometry.end(link);
  }

  /** Strength of the moving front: 1 while it travels, 0 once it has reached the far rail. */
  private static float front(EmitterEntity.Link link, float end) {
    return Math.max(0, Math.min(1, (fieldEnd(link) - end) / FRONT_FADE));
  }

  public static void render(
      EmitterEntity e, float partial, PoseStack pose, MultiBufferSource buffers) {
    if (!e.controls.visible) return;
    double now = FieldRenderClock.time(e, partial);
    float reveal = RailActivation.progress(e, now);
    if (reveal <= 0) return;
    // Sweep clips the geometry. Only the other formations need a surface mask.
    boolean sweep = e.controls.formation == 0;
    float progress = sweep ? 1 : reveal;
    var material = (FieldMaterial.supported() || e.controls.pattern >= 4) ? new FieldMaterial(e, partial, pose.last().pose(), buffers) : null;
    var v = material == null ? buffers.getBuffer(FieldRenderType.ENERGY) : material.vertices();
    for (var link : e.links) {
      // Projected formations use the wall or floor axes for the entire animation.
      var l = FieldPattern.projected(e) ? link : RailBeamGeometry.materialLink(e, link);
      var surface = RailBeamGeometry.surface(e, l, now);
      if (material != null) material.plane(link.normal());
      var m = new Matrix4f(pose.last().pose());
      float end = sweep ? FIELD_START + (fieldEnd(l) - FIELD_START) * reveal : fieldEnd(l);
      boolean symmetric = sweep && RailFormation.symmetric(e, link);
      var regions = symmetric ? RailFormation.regions(l.length(), l.width(), reveal)
          : java.util.List.of(new RailFormation.Region(FIELD_START, end, -.5f, l.width() - .5f));
      for (var region : regions)
        renderRegion(e, l, surface, progress, symmetric, partial, m, v, region, material);
      if (reveal >= 1) FieldWeather.plane(e, link, v, m, partial, 1);
      if (sweep && !symmetric && reveal < 1) {
        float trail = Math.min(.15f, (end - FIELD_START) * .5f);
        line(v, m, surface, end - trail, -.5f, end - trail, .5f, trail, e.color, .24f * front(l, end));
      }
      if (symmetric && reveal < 1) {
        float x = (fieldEnd(l) - FIELD_START) * reveal / 2;
        float low = -.5f + (l.width() > 1 ? l.width() * reveal / 2 : 0);
        float high = l.width() - .5f - (l.width() > 1 ? l.width() * reveal / 2 : 0);
        float a = FIELD_START + x, b = fieldEnd(l) - x;
        float alpha = .9f * Math.min(1, (1 - reveal) * 12);
        line(v,m,surface,a,low,a,high,.018f,e.color,alpha);
        line(v,m,surface,b,low,b,high,.018f,e.color,alpha);
        if (l.width() > 1) {
          line(v,m,surface,a,low,b,low,.018f,e.color,alpha);
          line(v,m,surface,a,high,b,high,.018f,e.color,alpha);
        }
      }
    }
  }

  private static void renderRegion(EmitterEntity e, EmitterEntity.Link l, RailBeamGeometry.Surface surface,
      float progress, boolean symmetric, float partial, Matrix4f m, VertexConsumer v,
      RailFormation.Region region, FieldMaterial material) {
      float start = region.start(), end = region.end(), low = region.low(), high = region.high();
      if (end <= start || high <= low) return;
      var along = new Vec3(l.dx(), l.dy(), l.dz());
      var normal =
          Vec3.atLowerCornerOf(
              Direction.fromAxisAndDirection(l.normal(), Direction.AxisDirection.POSITIVE)
                  .getNormal());
      var across = normal.cross(along).scale(l.acrossSign());
      var joinedAcross = worldAcross(e, l);
      float leading = symmetric ? 0 : front(l, end);
      if (!FieldPattern.projected(e)) {
        float alpha = EDGE_ALPHA * progress;
        if (start == FIELD_START) line(v,m,surface,start,low,start,high,EDGE_WIDTH,e.color,alpha);
        if (!symmetric || end == fieldEnd(l))
          line(v,m,surface,end,low,end,high,EDGE_WIDTH,e.color,alpha * (1 - leading));
      }

      if (!FieldPattern.projected(e) && low == -.5f && (l.width() > 1 || !joined(e, l, joinedAcross.scale(-1))))
        line(
            v,
            m,
            surface,
            start,
            low + .01f,
            end,
            low + .01f,
            EDGE_WIDTH,
            e.color,
            EDGE_ALPHA * progress);
      if (!FieldPattern.projected(e) && high == l.width() - .5f && (l.width() > 1 || !joined(e, l, joinedAcross)))
        line(
            v,
            m,
            surface,
            start,
            high - .01f,
            end,
            high - .01f,
            EDGE_WIDTH,
            e.color,
            EDGE_ALPHA * progress);
      // The same world-space lattice and clock are used by every coplanar strip.
      float time = e.controls.animation ? FieldRenderClock.phase(e, partial) : 0;
      var origin = materialOrigin(e, l, surface);
      var uAxis = l.normal() == Direction.Axis.X ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
      var vAxis = l.normal() == Direction.Axis.Y ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
      float u0 = (float) origin.dot(uAxis), v0 = (float) origin.dot(vAxis);
      float au = (float) along.dot(uAxis), av = (float) along.dot(vAxis);
      float bu = (float) across.dot(uAxis), bv = (float) across.dot(vAxis);
      float left = u0 + Math.min(start * au, end * au) + Math.min(low * bu, high * bu);
      float right = u0 + Math.max(start * au, end * au) + Math.max(low * bu, high * bu);
      float bottom = v0 + Math.min(start * av, end * av) + Math.min(low * bv, high * bv);
      float top = v0 + Math.max(start * av, end * av) + Math.max(low * bv, high * bv);
      final float projectedEnd = end;
      FieldPattern.Stroke stroke =
          (x1, y1, x2, y2, w, color, alpha) ->
              clippedLine(
                  v,
                  m,
                  surface,
                  (x1 - u0) * au + (y1 - v0) * av,
                  (x1 - u0) * bu + (y1 - v0) * bv,
                  (x2 - u0) * au + (y2 - v0) * av,
                  (x2 - u0) * bu + (y2 - v0) * bv,
                  w,
                  color,
                  alpha,
                  start,
                  projectedEnd,
                  low,
                  high);
      var frame = FieldPattern.projected(e) && progress < 1
          ? projectionFrame(e, l, across, uAxis, vAxis, origin) : null;
      var detail = DetailFocus.of(e, l, uAxis, vAxis);
      var impacts = waves(e, l, surface, partial, u0, v0, au, av, bu, bv);
      if (material != null) {
        material.sheet(left, right, bottom, top, progress, e, impacts, frame, surface.twisted(),
            l.length()*l.width(),
            (u, h, alpha, hit, front, ink) -> {
              var p = surface.point((u - u0) * au + (h - v0) * av, (u - u0) * bu + (h - v0) * bv);
              material.vertex((float)p.x, (float)p.y, (float)p.z, u, h, ink, alpha, hit, front);
            });
        FieldPattern.guides(e, frame, progress, stroke);
      } else if (frame != null) {
        FieldPattern.project(
            left,
            right,
            bottom,
            top,
            time,
            detail,
            impacts,
            e.color,
            e.controls,
            progress,
            frame,
            (x, y, X, Y, color, a, b, c, d) -> patch(v, m, surface,
                (x - u0) * au + (y - v0) * av, (x - u0) * bu + (y - v0) * bv,
                (X - u0) * au + (y - v0) * av, (X - u0) * bu + (y - v0) * bv,
                (X - u0) * au + (Y - v0) * av, (X - u0) * bu + (Y - v0) * bv,
                (x - u0) * au + (Y - v0) * av, (x - u0) * bu + (Y - v0) * bv,
                color, a, b, c, d),
            stroke);
      } else
        FieldPattern.render(
            left,
            right,
            bottom,
            top,
            time,
            detail,
            impacts,
            e.color,
            e.controls,
            progress,
            stroke);
      if (!FieldPattern.projected(e) && leading > 0)
        line(
            v,
            m,
            surface,
            end,
            low,
            end,
            high,
            FRONT_WIDTH,
            e.color,
            FRONT_ALPHA * leading * progress);
  }

  private static com.zeromods.core.animation.PlanarProjection.Frame projectionFrame(
      EmitterEntity e, EmitterEntity.Link link, Vec3 across, Vec3 uAxis, Vec3 vAxis, Vec3 origin) {
    int low = 0, high = link.width() - 1;
    if (link.width() == 1) {
      var joinedAcross = worldAcross(e, link);
      while (joined(e, link, joinedAcross.scale(low - 1))) low--;
      while (joined(e, link, joinedAcross.scale(high + 1))) high++;
    }
    var along = new Vec3(link.dx(), link.dy(), link.dz());
    Vec3 a = origin.add(along.scale(FIELD_START)).add(across.scale(low - .5));
    Vec3 b = origin.add(along.scale(fieldEnd(link))).add(across.scale(high + .5));
    Vec3 source = origin.add(along.scale(FIELD_START)).add(across.scale((low + high) / 2.0));
    return new com.zeromods.core.animation.PlanarProjection.Frame(
        (float) Math.min(a.dot(uAxis), b.dot(uAxis)),
        (float) Math.max(a.dot(uAxis), b.dot(uAxis)),
        (float) Math.min(a.dot(vAxis), b.dot(vAxis)),
        (float) Math.max(a.dot(vAxis), b.dot(vAxis)),
        (float) source.dot(uAxis),
        (float) source.dot(vAxis),
        link.normal() == Direction.Axis.Y);
  }

  private static boolean joined(EmitterEntity e, EmitterEntity.Link link, Vec3 offset) {
    var delta =
        new net.minecraft.core.BlockPos(
            (int) Math.round(offset.x), (int) Math.round(offset.y), (int) Math.round(offset.z));
    var pos = e.getBlockPos().offset(delta);
    var neighbor = FieldRenderClock.preview(e)
        ? e.network == null ? null : e.network.stream()
            .filter(candidate -> candidate.getBlockPos().equals(pos)).findFirst().orElse(null)
        : e.getLevel().getBlockEntity(pos);
    return neighbor instanceof EmitterEntity other
        && other.powered == e.powered
        && other.controls.visible
        && other.color == e.color
        && other.controls.pattern == e.controls.pattern
        && other.controls.formation == e.controls.formation
        && other.controls.animation == e.controls.animation
        && other.controls.accentColor(other.color) == e.controls.accentColor(e.color)
        && other.links.stream()
            .anyMatch(
                l -> l.target().equals(link.target().offset(delta))
                    && worldAcross(e, link).equals(worldAcross(other, l)));
  }

  private static Vec3 worldAcross(EmitterEntity e, EmitterEntity.Link link) {
    var port = Direction.getNearest(link.dx(), link.dy(), link.dz());
    var normal = RailGeometry.normal(e.controls, e.getBlockState(), port);
    return Vec3.atLowerCornerOf(Direction.fromAxisAndDirection(normal, Direction.AxisDirection.POSITIVE).getNormal())
        .cross(new Vec3(link.dx(), link.dy(), link.dz())).scale(link.acrossSign());
  }

  private static Vec3 materialOrigin(EmitterEntity e, EmitterEntity.Link link, RailBeamGeometry.Surface surface) {
    var origin = Vec3.atCenterOf(e.getBlockPos()).subtract(Vec3.atLowerCornerOf(e.root));
    var along = new Vec3(link.dx(), link.dy(), link.dz());
    var across = Vec3.atLowerCornerOf(link.across().getNormal());
    return along.scale(origin.dot(along)).add(across.scale(origin.dot(surface.nearAcross())));
  }

  private static com.zeromods.core.animation.ImpactWaves waves(EmitterEntity e, EmitterEntity.Link link,
      RailBeamGeometry.Surface surface, float partial, float u0, float v0, float au, float av, float bu, float bv) {
    if (e.impactWaves.isEmpty()) return com.zeromods.core.animation.ImpactWaves.NONE;
    double now = FieldRenderClock.time(e, partial);
    var result = new java.util.ArrayList<com.zeromods.core.animation.ImpactWaves.Wave>();
    var along = new Vec3(link.dx(), link.dy(), link.dz());
    for (var wave : e.impactWaves) {
      float age = (float) (now - wave.time());
      if (age < 0 || age >= 32) continue;
      var point = wave.position().subtract(Vec3.atLowerCornerOf(e.getBlockPos()));
      float x = FIELD_START + (float)point.subtract(surface.near()).dot(along);
      float y = (float)point.subtract(surface.point(x, 0)).dot(surface.axis(x));
      if (point.distanceToSqr(surface.point(x, y)) > .15 * .15) continue;
      result.add(new com.zeromods.core.animation.ImpactWaves.Wave(u0 + x * au + y * bu,
          v0 + x * av + y * bv, age));
    }
    return result.isEmpty() ? com.zeromods.core.animation.ImpactWaves.NONE
        : new com.zeromods.core.animation.ImpactWaves(result);
  }

  private static void clippedLine(
      VertexConsumer v,
      Matrix4f m,
      RailBeamGeometry.Surface surface,
      float x1,
      float y1,
      float x2,
      float y2,
      float w,
      int color,
      float alpha,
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
    if (hi > lo)
      line(v, m, surface, x1 + dx * lo, y1 + dy * lo, x1 + dx * hi, y1 + dy * hi, w, color, alpha);
  }

  private static void patch(VertexConsumer v, Matrix4f m, RailBeamGeometry.Surface surface,
      float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy,
      int color, float aa, float ba, float ca, float da) {
    // Subdivide only when different ends are moving independently. Long border strokes and
    // filled patches then follow the same curved surface as the lattice between them.
    int u = surface.twisted() ? net.minecraft.util.Mth.clamp((int)Math.ceil(Math.max(Math.abs(bx-ax), Math.abs(cx-dx))), 1, 32) : 1;
    int w = surface.twisted() ? net.minecraft.util.Mth.clamp((int)Math.ceil(Math.max(Math.abs(dx-ax), Math.abs(cx-bx))), 1, 32) : 1;
    for (int i = 0; i < u; i++) for (int j = 0; j < w; j++) {
      float a = (float)i/u, b = (float)(i+1)/u, c = (float)j/w, d = (float)(j+1)/w;
      patchVertex(v,m,surface,ax,ay,bx,by,cx,cy,dx,dy,color,aa,ba,ca,da,a,c);
      patchVertex(v,m,surface,ax,ay,bx,by,cx,cy,dx,dy,color,aa,ba,ca,da,b,c);
      patchVertex(v,m,surface,ax,ay,bx,by,cx,cy,dx,dy,color,aa,ba,ca,da,b,d);
      patchVertex(v,m,surface,ax,ay,bx,by,cx,cy,dx,dy,color,aa,ba,ca,da,a,d);
    }
  }

  private static void patchVertex(VertexConsumer v, Matrix4f m, RailBeamGeometry.Surface surface,
      float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy,
      int color, float aa, float ba, float ca, float da, float u, float w) {
    vertex(v,m,surface, blend(ax,bx,cx,dx,u,w), blend(ay,by,cy,dy,u,w), color, blend(aa,ba,ca,da,u,w));
  }

  private static float blend(float a, float b, float c, float d, float u, float v) {
    return (a+(b-a)*u)*(1-v)+(d+(c-d)*u)*v;
  }

  private static void line(
      VertexConsumer v,
      Matrix4f m,
      RailBeamGeometry.Surface surface,
      float x,
      float y,
      float X,
      float Y,
      float w,
      int c,
      float alpha) {
    double length = Math.hypot(X - x, Y - y);
    if (length == 0) return;
    float px = (float) (-(Y - y) / length * w), py = (float) ((X - x) / length * w);
    patch(v,m,surface, x+px,y+py, X+px,Y+py, X-px,Y-py, x-px,y-py,
        c,alpha,alpha,alpha,alpha);
  }

  private static void vertex(
      VertexConsumer v, Matrix4f m, RailBeamGeometry.Surface surface, float x, float y, int c, float alpha) {
    var p = surface.point(x, y);
    v.vertex(m, (float) p.x, (float) p.y, (float) p.z)
        .color((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, alpha)
        .uv(.5f, .5f)
        .overlayCoords(OverlayTexture.NO_OVERLAY)
        .uv2(LightTexture.FULL_BRIGHT)
        .normal(0, 1, 0).endVertex();
  }
}

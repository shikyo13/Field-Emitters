package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.*;
import com.zeromods.core.animation.EnergyColors;
import com.zeromods.core.animation.HexFieldPattern;
import com.zeromods.core.animation.PlasmaSurface;
import com.zeromods.core.animation.SphereFormation;
import com.zeromods.core.animation.ImpactWaves;
import com.zeromods.core.animation.PlanarProjection;
import com.zeromods.core.client.ShaderPackCompat;
import com.zerotheabsolute.fieldemitters.EmitterEntity;
import net.minecraft.client.renderer.*;
import org.joml.Matrix4f;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.Minecraft;
import com.zerotheabsolute.fieldemitters.SphereField;

/** The material and untextured edges share a buffer until the projection pass ends. */
final class FieldMaterial {
  static ShaderInstance shader;
  private static final class Pass extends RenderType {
    private Pass() { super("field_surface", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
        65536, false, true, () -> {}, () -> {}); }

    private static final RenderType MEMBRANE = RenderType.create("field_membrane",
      DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 65536, false, true,
      RenderType.CompositeState.builder()
          .setShaderState(new ShaderStateShard(() -> shader))
          .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
          .setDepthTestState(LEQUAL_DEPTH_TEST).setCullState(NO_CULL)
          .setWriteMaskState(COLOR_WRITE).createCompositeState(false));

  }

  static void register(ShaderInstance program) { FieldOptics.clear(); shader = program; }

  static boolean supported() {
    return shader != null && !ShaderPackCompat.active();
  }

  private final PackSurface pack;
  final SurfaceResponse response;
  private net.minecraft.core.Direction.Axis plane;
  void plane(net.minecraft.core.Direction.Axis normal) { plane=normal; }
  private final VertexConsumer vertices;
  private final Matrix4f transform;
  private final int flags;
  private final int color, accent;
  private final FieldPower.Sweep sweep;

  static VertexConsumer edges(MultiBufferSource buffers) {
    return buffers.getBuffer(supported() ? Pass.MEMBRANE : FieldRenderType.ENERGY);
  }
  private final float red, green, blue;
  private final Vec3 eye, planarEye, nearEye, previewAxis;
  private final int detailLight;
  private final double distanceSquared;

  FieldMaterial(EmitterEntity e, float partial, Matrix4f m, MultiBufferSource buffers) {
    transform = m;
    sweep = FieldPower.recolor(e, partial);
    response = SurfaceResponse.of(e,partial);
    boolean nativeShader = supported();
    vertices = buffers.getBuffer(nativeShader ? Pass.MEMBRANE :
        e.controls.pattern == FieldVisuals.HORIZON ? FieldRenderType.HORIZON : FieldRenderType.ENERGY);
    color = FieldVisuals.tint(e.controls, e.color);
    accent = FieldVisuals.accent(e.controls, color);
    red = (accent >> 16 & 255) / 255f;
    green = (accent >> 8 & 255) / 255f;
    blue = (accent & 255) / 255f;
    // Integer harmonics loop after 64 seconds. Preview scrubbing uses the same clock.
    int phase = e.controls.animation
        ? (int) ((FieldRenderClock.time(e, partial) % 1280.0) * 25.6) & 32767 : 0;
    eye = e.isTower() && !FieldRenderClock.preview(e)
        ? Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
            .subtract(SphereField.center(e)).scale(1.0 / e.controls.sphereRadius)
        : null;
    distanceSquared = eye == null ? 0 : eye.lengthSqr();
    pack = nativeShader ? null : new PackSurface(e,phase,color,accent);
    boolean preview = FieldRenderClock.preview(e);
    // The tuner uses an orthographic camera. Transform its view axis into the model frame.
    previewAxis = preview && e.controls.pattern == FieldVisuals.HORIZON
        ? new Vec3(m.m02(), m.m12(), m.m22()).normalize() : null;
    // Only the native program reads the detail flag. Packs expect the usual full-bright lightmap.
    detailLight = nativeShader && !preview ? 512 : 0xF000F0;
    Vec3 camera = !nativeShader && !e.isTower() && !preview
        ? Minecraft.getInstance().gameRenderer.getMainCamera().getPosition() : null;
    boolean near = camera != null && e.renderBounds().contains(camera);
    Vec3 offset = camera != null && (near || e.controls.pattern == FieldVisuals.HORIZON)
        ? camera.subtract(Vec3.atLowerCornerOf(e.getBlockPos())) : null;
    planarEye = e.controls.pattern == FieldVisuals.HORIZON ? offset : null;
    nearEye = near ? offset : null;
    flags = phase << 16 | 1024 | (e.isTower() ? 32 : 0) | (eye != null || previewAxis != null ? 64 : 0)
        | FieldVisuals.detail(e) << 7 | e.controls.intensity << 11
        | (preview ? 8192 : 0) | e.controls.pattern;
  }

  VertexConsumer vertices() { return vertices; }

  private PackSurface.Samples samples;
  private ShellMesh horizonMesh;
  private int corner;
  private double firstLongitude;

  boolean beginShell(ShellMesh mesh) {
    if (pack == null) return false;
    if (mesh.shades == null) mesh.shades = new PackSurface.Samples(mesh.points.length);
    samples = mesh.shades;
    samples.reset();
    if (pack.horizon()) {
      horizonMesh = mesh;
      samples.prepareBands();
    }
    return pack.hasTraces();
  }

  float phase() { return (flags >>> 16) * (float)(2 * Math.PI / 32768); }

  int traceColor(Vec3 n, int radius, int ink) {
    if (sweep == null) return ink;
    float t = sweep.arrival((float)(.5 + n.x * radius), (float)(n.y * radius), (float)(.5 + n.z * radius));
    return EnergyColors.mix(sweep.from(), ink, t);
  }

  // Let the near surface read through the overlapping lines on the far side.
  float traceOpacity(Vec3 n) {
    if (eye == null || distanceSquared <= 1) return 1;
    double reduction = Math.max(0, Math.min(.7, .35 + (1 - n.dot(eye)) * 1.8));
    return (float)(1 - reduction * Math.min(1, (distanceSquared - 1) * 2));
  }

  // Overlay X packs the hemisphere sign and smooth incidence angle. Deriving the
  // rim from triangle normals instead makes individual latitude bands visible.
  private double facing(float x, float y, float z) {
    if (previewAxis != null) {
      if (plane != null) return plane.choose(previewAxis.x, previewAxis.y, previewAxis.z);
      return x*previewAxis.x + y*previewAxis.y + z*previewAxis.z;
    }
    double dot = x * eye.x + y * eye.y + z * eye.z;
    return (1 - dot) / Math.sqrt(Math.max(1e-12, distanceSquared + 1 - 2*dot));
  }

  private int incidence(float x, float y, float z) {
    if (eye == null && previewAxis == null) return z < 0 ? -1 : 1;
    double facing = facing(x,y,z);
    int packed = 1 + (int)Math.round((Math.max(-1, Math.min(1, facing)) + 1) * 511);
    return z < 0 ? -packed : packed;
  }

  // Overlay Y holds the contact wave and reveal front. Light carries the clock and style.
  void vertex(float x, float y, float z, float u, float v, int ink, float alpha, float hit, float front) {
    int local = response == null ? 0 : response.sample(x,y,z);
    float pressure = (local >> 8)/255f;
    if (plane != null && (pressure>0 || hit>0)) {
      float d = .052f * hit - .132f * pressure;
      switch (plane) {
        case X -> x+=d;
        case Y -> y+=d;
        case Z -> z+=d;
      }
    }
    if (ink < 0) {
      surface(x,y,z,u,v,0,alpha,hit,front,pressure,local & 255,0);
    } else {
      if (sweep != null) ink = EnergyColors.mix(sweep.from(), ink, sweep.arrival(x,y,z));
      float coverage = 1 - Math.min(1, (local & 255)/205f);
      energy(x, y, z, ink, alpha*coverage);
    }
  }

  void surface(float x,float y,float z,float u,float v,float w,float alpha,float hit,float front,
      float pressure,int open,int index) {
    if (samples != null && samples.alpha[index] >= 0) {
      if (horizonMesh != null)
        bandVertex(x, y, z, index, samples.rgb[index], samples.alpha[index]);
      else energy(x, y, z, samples.rgb[index], samples.alpha[index]);
      return;
    }
    int tint=color;
    if (sweep!=null) {
      float arrival=sweep.arrival(x,y,z);
      tint=EnergyColors.mix(sweep.from(),color,arrival);
      front=Math.max(front,arrival*(1-arrival)*3.6f);
    }
    if (pack != null) {
      if (open>0) alpha*=1-Math.min(1,open/205f);
      hit=Math.min(1,hit+.82f*pressure+open*.003f);
      float incidence = 1;
      if (eye != null || previewAxis != null) {
        incidence = pack.horizon() ? (float)facing(u,v,w) : (Math.abs(incidence(u,v,w))-1)/511f-1;
      }
      if (planarEye != null && plane != null) {
        double dx = x-planarEye.x, dy = y-planarEye.y, dz = z-planarEye.z;
        incidence = (float)(Math.abs(plane.choose(dx,dy,dz)) / Math.sqrt(Math.max(1e-12,dx*dx+dy*dy+dz*dz)));
      }
      float power = pack.sample(u,v,w,incidence,hit,front);
      int rgb = sweep==null ? pack.rgb : EnergyColors.mix(tint,pack.rgb,.52f);
      if (samples != null) {
        samples.rgb[index] = rgb;
        samples.alpha[index] = alpha * power;
      }
      if (horizonMesh != null) {
        samples.bands[2*index] = pack.wave;
        samples.bands[2*index+1] = pack.contrast;
        bandVertex(x, y, z, index, rgb, alpha*power);
      } else if (pack.horizon()) {
        energy(x, y, z, rgb, alpha*power, pack.wave, pack.contrast);
      } else energy(x, y, z, rgb, alpha*power);
      return;
    }
    int pulses = Math.round(Math.min(1, hit) * 127) | Math.round(Math.min(1, front) * 15) << 7;
    pulses |= Math.round(Math.min(1, pressure) * 15) << 11;
    int angle=incidence(u,v,w);
    if(open>0) angle+=Integer.signum(angle)*((open >> 3) << 10);
    vertices.vertex(transform, x, y, z)
        .color((tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, alpha)
        .uv(u, v)
        .overlayCoords((angle & 65535) | pulses << 16)
        .uv2(flags)
        .normal(red, green, blue).endVertex();
  }

  private void bandVertex(float x, float y, float z, int index, int rgb, float alpha) {
    // The cached mesh uses atan2(z,x). Unwrap each quad across the meridian before
    // interpolating seven turns around the sphere, including clipped triangles.
    double longitude = horizonMesh.points[index].angle();
    if ((corner++ & 3) == 0) firstLongitude = longitude;
    else if (longitude - firstLongitude > Math.PI) longitude -= 2*Math.PI;
    else if (longitude - firstLongitude < -Math.PI) longitude += 2*Math.PI;
    float u = (float)(1.75 - longitude * (7 / (2*Math.PI))) + samples.bands[2*index];
    energy(x, y, z, rgb, alpha, u, samples.bands[2*index+1]);
  }

  private void energy(float x, float y, float z, int rgb, float alpha) {
    energy(x, y, z, rgb, alpha, .5f, .5f);
  }

  private void energy(float x, float y, float z, int rgb, float alpha, float u, float v) {
    // A pack owns the fragment program. Clear the near plane at the vertices instead.
    if (nearEye != null) {
      double d2 = nearEye.distanceToSqr(x,y,z);
      if (d2 < .64) alpha *= SphereFormation.smooth((float)((d2-.16)/.48));
    }
    vertices.vertex(transform,x,y,z).color((rgb>>16&255)/255f,(rgb>>8&255)/255f,
        (rgb&255)/255f,alpha).uv(u,v)
        .overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
        .uv2(detailLight).normal(0,1,0).endVertex();
  }

  @FunctionalInterface
  interface Plane {
    // Negative ink selects the membrane shader. RGB details share its mapping and buffer.
    void emit(float u, float v, float opacity, float impact, float front, int ink);
  }

  void sheet(float left, float right, float bottom, float top, float progress,
      EmitterEntity e, ImpactWaves waves, PlanarProjection.Frame frame, boolean twisted,
      int panelArea, Plane out) {
    boolean projecting = frame != null && e.controls.animation && progress < 1;
    boolean dissolving = e.controls.formation == 1 && progress < 1 && e.controls.animation;
    var style = projecting ? PlanarProjection.style(e.controls.formation) : null;
    float opacity = projecting || dissolving ? 1 : progress;
    boolean local = SurfaceResponse.active(e,FieldRenderClock.time(e,0));
    int pattern = e.controls.pattern, detail = (flags >> 7) & 3;
    boolean strokes = PlanarDetails.supports(pattern, pack != null);
    float area = (right-left)*(top-bottom);
    // The strokes carry the sharp part of each crest. Keep the denser mesh for openings.
    int density = waves != ImpactWaves.NONE || local ? (area>560 ? 2 : strokes && !local ? 3 : 5) :
        e.controls.approach ? 2 : projecting || dissolving ? 4 : twisted ? 1 : 0;
    if (pack != null && !strokes && pattern != FieldVisuals.STEALTH)
      density = Math.max(density, area>500 ? 1 : 2+detail);
    if (nearEye != null && area <= 512) density = Math.max(density, 2);
    fill(left, right, bottom, top, progress, opacity, waves,
        pattern == FieldVisuals.RUNES ? PlanarDetails.RUNE_SURFACE_WAVE : HexFieldPattern.Style.FIELD,
        style, frame, dissolving, density, out);
    if (!strokes) return;

    float phase = phase();
    // Use the complete span so the pattern never changes scale during a reveal.
    float scale = panelArea > 8192 ? 8 : panelArea > 2048 ? 4 : panelArea > 512 ? 2 : 1;
    var lines = new PlanarDetails(left, right, bottom, top, scale, phase,
        opacity*FieldVisuals.intensity(e.controls),
        detail, color, accent, waves, twisted || projecting || dissolving || local || nearEye != null,
        (u, v, rgb, a, hit) -> out.emit(u, v, a*mask(style,frame,dissolving,progress,u,v), hit, 0, rgb));
    lines.draw(pattern);
  }

  private static float mask(SphereFormation style, PlanarProjection.Frame frame,
      boolean dissolving, float progress, float u, float v) {
    if (dissolving) {
      float noise = PlasmaSurface.noise(u*.75, v*.75, 0, 0);
      return SphereFormation.smooth((progress - .84f*noise)*6.25f);
    }
    return style == null ? 1 : PlanarProjection.coverage(style, frame, u, v, progress);
  }

  private static void fill(float left, float right, float bottom, float top, float progress, float opacity,
      ImpactWaves waves, HexFieldPattern.Style band, SphereFormation style, PlanarProjection.Frame frame, boolean dissolving,
      int density, Plane out) {
    boolean impacts = waves != ImpactWaves.NONE;
    if (density == 0) {
      out.emit(left, bottom, opacity, 0, 0, -1);
      out.emit(right, bottom, opacity, 0, 0, -1);
      out.emit(right, top, opacity, 0, 0, -1);
      out.emit(left, top, opacity, 0, 0, -1);
      return;
    }
    int x0 = (int) Math.floor(left * density), y0 = (int) Math.floor(bottom * density);
    int x1 = (int) Math.ceil(right * density), y1 = (int) Math.ceil(top * density);
    // Reuse adjacent samples across both axes, including narrow cells at a terrain step.
    int rows = y1 - y0 + 1;
    float[] prev = new float[rows * 2], next = new float[rows * 2];
    float lastU = left;
    for (int x = x0; x <= x1; x++) {
      float u = x == x0 ? left : x == x1 ? right : (float)x / density;
      float lastV = bottom;
      for (int y = y0; y <= y1; y++) {
        float v = y == y0 ? bottom : y == y1 ? top : (float)y / density;
        int i = 2 * (y - y0);
        next[i] = mask(style, frame, dissolving, progress, u, v);
        next[i + 1] = impacts ? waves.sample(u, v, band) : 0;
        if (x > x0 && y > y0 && prev[i-2] + next[i-2] + next[i] + prev[i] > 0) {
          sample(out, lastU, lastV, prev, i-2, opacity);
          sample(out, u, lastV, next, i-2, opacity);
          sample(out, u, v, next, i, opacity);
          sample(out, lastU, v, prev, i, opacity);
        }
        lastV = v;
      }
      float[] swap = next;
      next = prev;
      prev = swap;
      lastU = u;
    }
  }

  private static void sample(Plane out, float u, float v, float[] row, int i, float opacity) {
    float mask = row[i];
    out.emit(u, v, opacity * mask, row[i+1], 4 * mask * (1 - mask), -1);
  }
}

package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.*;
import com.zeromods.core.animation.HexFieldPattern;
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
  private final int color;
  private final FieldPower.Sweep sweep;

  static VertexConsumer edges(MultiBufferSource buffers) {
    return buffers.getBuffer(supported() ? Pass.MEMBRANE : FieldRenderType.ENERGY);
  }
  private final float red, green, blue;
  private final Vec3 eye;
  private final double distanceSquared;

  FieldMaterial(EmitterEntity e, float partial, Matrix4f m, MultiBufferSource buffers) {
    transform = m;
    sweep = FieldPower.recolor(e, partial);
    response = SurfaceResponse.of(e,partial);
    boolean nativeShader = supported();
    vertices = buffers.getBuffer(nativeShader ? Pass.MEMBRANE : FieldRenderType.ENERGY);
    color = FieldVisuals.tint(e.controls, e.color);
    int accent = FieldVisuals.accent(e.controls, color);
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
    flags = phase << 16 | 1024 | (e.isTower() ? 32 : 0) | (eye != null ? 64 : 0)
        | FieldVisuals.detail(e) << 7 | e.controls.intensity << 11
        | (FieldRenderClock.preview(e) ? 8192 : 0) | e.controls.pattern;
  }

  VertexConsumer vertices() { return vertices; }

  // Overlay X packs the hemisphere sign and smooth incidence angle. Deriving the
  // rim from triangle normals instead makes individual latitude bands visible.
  private int incidence(float x, float y, float z) {
    if (eye == null) return z < 0 ? -1 : 1;
    double dot = x * eye.x + y * eye.y + z * eye.z;
    double facing = (1 - dot) / Math.sqrt(Math.max(1e-12, distanceSquared + 1 - 2*dot));
    int packed = 1 + (int)Math.round((Math.max(-1, Math.min(1, facing)) + 1) * 511);
    return z < 0 ? -packed : packed;
  }

  // Overlay Y holds the contact wave and reveal front. Light carries the clock and style.
  void vertex(float x, float y, float z, float u, float v, float w, float alpha, float hit, float front) {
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
    surface(x,y,z,u,v,w,alpha,hit,front,pressure,local & 255);
  }

  void surface(float x,float y,float z,float u,float v,float w,float alpha,float hit,float front,
      float pressure,int open) {
    int tint=color;
    if (sweep!=null) {
      float arrival=sweep.arrival(x,y,z);
      tint=com.zeromods.core.animation.EnergyColors.mix(sweep.from(),color,arrival);
      front=Math.max(front,arrival*(1-arrival)*3.6f);
    }
    if (pack != null) {
      if (open>0) alpha*=1-Math.min(1,open/205f);
      hit=Math.min(1,hit+.82f*pressure+open*.003f);
      float incidence = eye == null ? 1 : (Math.abs(incidence(u,v,w))-1)/511f-1;
      float power = pack.sample(u,v,w,incidence,hit,front);
      int rgb = sweep==null ? pack.rgb : com.zeromods.core.animation.EnergyColors.mix(tint,pack.rgb,.52f);
      vertices.addVertex(transform,x,y,z).setColor((rgb>>16&255)/255f,(rgb>>8&255)/255f,
          (rgb&255)/255f,alpha*power).setUv(.5f,.5f)
          .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
          .setLight(0xF000F0).setNormal(0,1,0);
      return;
    }
    int pulses = Math.round(Math.min(1, hit) * 127) | Math.round(Math.min(1, front) * 15) << 7;
    pulses |= Math.round(Math.min(1, pressure) * 15) << 11;
    int angle=incidence(u,v,w);
    if(open>0) angle+=Integer.signum(angle)*((open >> 3) << 10);
    vertices.addVertex(transform, x, y, z)
        .setColor((tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, alpha)
        .setUv(u, v)
        .setOverlay((angle & 65535) | pulses << 16)
        .setLight(flags)
        .setNormal(red, green, blue);
  }

  @FunctionalInterface
  interface Plane {
    void emit(float u, float v, float opacity, float impact, float front);
  }

  /** An undisturbed plane is a single quad. Sample the shared lattice only for live waves and reveals. */
  static void sheet(float left, float right, float bottom, float top, float progress,
      EmitterEntity e, ImpactWaves waves, PlanarProjection.Frame frame, boolean twisted, Plane out) {
    boolean projecting = frame != null && e.controls.animation && progress < 1;
    boolean dissolving = e.controls.formation == 1 && progress < 1 && e.controls.animation;
    boolean impacts = waves != ImpactWaves.NONE;
    boolean local = SurfaceResponse.active(e,FieldRenderClock.time(e,0));
    int density = impacts || local ? ((right-left)*(top-bottom)>560 ? 2 : 5) : e.controls.approach ? 2 : projecting || dissolving ? 4 : twisted ? 1 : 0;
    if (!supported() && e.controls.pattern>=4)
      density = Math.max(density, (right-left)*(top-bottom)>500 ? 1 : 2+FieldVisuals.detail(e));
    float opacity = projecting || dissolving ? 1 : progress;
    if (density == 0) {
      out.emit(left, bottom, opacity, 0, 0);
      out.emit(right, bottom, opacity, 0, 0);
      out.emit(right, top, opacity, 0, 0);
      out.emit(left, top, opacity, 0, 0);
      return;
    }
    int x0 = (int) Math.floor(left * density), y0 = (int) Math.floor(bottom * density);
    int x1 = (int) Math.ceil(right * density), y1 = (int) Math.ceil(top * density);
    var style = projecting ? PlanarProjection.style(e.controls.formation) : null;
    var band = HexFieldPattern.Style.FIELD;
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
        float mask = 1;
        if (projecting) mask = PlanarProjection.coverage(style, frame, u, v, progress);
        if (dissolving) {
          float noise = com.zeromods.core.animation.PlasmaSurface.noise(u * .75, v * .75, 0, 0);
          mask = com.zeromods.core.animation.SphereFormation.smooth((progress - .84f * noise) * 6.25f);
        }
        next[i] = mask;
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
    out.emit(u, v, opacity * mask, row[i+1], 4 * mask * (1 - mask));
  }
}

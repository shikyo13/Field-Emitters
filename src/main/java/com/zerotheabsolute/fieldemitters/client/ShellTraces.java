package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zeromods.core.animation.EnergyColors;
import com.zerotheabsolute.fieldemitters.DomeTerrain;
import com.zerotheabsolute.fieldemitters.EmitterEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Sub-cell details for packs that supply their own fragment program. */
final class ShellTraces {
  private static final double TURN = 2 * Math.PI;
  private static final Vec3 CENTER = new Vec3(.5, 0, .5);
  private record Stroke(ShellDetails.Strip strip, Vec3 normal, float phase, boolean accent, boolean expandable) {}
  private final ArrayList<Stroke> strokes = new ArrayList<>();
  private final DomeTerrain.Profile terrain;
  private final int radius, pattern, detail;

  static boolean supports(int id) {
    return id == FieldVisuals.CIRCUIT || id == FieldVisuals.RUNES
        || id == FieldVisuals.FLUX || id == FieldVisuals.SILK;
  }

  static void draw(EmitterEntity e, ShellMesh mesh, FieldMaterial material, Matrix4f matrix,
      DomeTerrain.Profile terrain, double minimum, float progress, float opacity,
      List<SphereRenderer.Ripple> waves) {
    int id = e.controls.pattern, detail = FieldVisuals.detail(e);
    var lines = mesh.traces;
    if (lines == null || lines.pattern != id || lines.detail != detail)
      lines = mesh.traces = new ShellTraces(terrain, e.controls.sphereRadius, id, detail);
    lines.render(e, material, matrix, minimum, progress, opacity * FieldVisuals.intensity(e.controls), waves);
  }

  ShellTraces(DomeTerrain.Profile terrain, int radius, int pattern, int detail) {
    this.terrain = terrain;
    this.radius = radius;
    this.pattern = pattern;
    this.detail = detail;
    if (pattern == FieldVisuals.CIRCUIT || pattern == FieldVisuals.RUNES) cells();
    else strands();
  }

  // Use a shared longitude at the seam. Equal angular widths would crowd the poles.
  private static Vec3 normal(double x, double y) {
    return new Vec3(Math.cos(x) * Math.cos(y), Math.sin(y), Math.sin(x) * Math.cos(y));
  }

  private void line(Vec3 from, Vec3 to, double width, double phase, boolean accent) {
    Vec3 n = from.add(to).normalize();
    Vec3 edge = from.cross(to).normalize().scale(radius * width);
    Vec3 a = CENTER.add(from.scale(radius)), b = CENTER.add(to.scale(radius));
    var strip = new ShellDetails.Strip(a.subtract(edge), b.subtract(edge), b.add(edge), a.add(edge));
    ShellDetails.clip(terrain, strip, s -> strokes.add(new Stroke(s, n, (float)phase, accent,
        s.equals(strip) && s.expandable(terrain))));
  }

  private void cells() {
    boolean circuit = pattern == FieldVisuals.CIRCUIT;
    int bands = (circuit ? 6 : 5) + detail * 2;
    double step = Math.PI * .5 / bands;
    for (int j = -bands; j < bands; j++) {
      double lat = (j + .5) * step;
      if (terrain != null && Math.sin(lat + .5 * step) * radius < terrain.bottom) continue;
      int count = Math.max(4, (int)Math.round(4 * bands * Math.cos(lat)));
      double pitch = TURN / count;
      for (int i = 0; i < count; i++) {
        double x = i * pitch;
        double seed = Mth.frac(Math.sin(i * 127.1 + j * 311.7 + 3.1) * 43758.5453);
        if (circuit) circuit(x, lat, pitch, step, i, j, seed);
        else rune(x, lat, step, seed);
      }
    }
  }

  // A lane enters and exits at fixed ports. Neighbours meet even when the two
  // intervening elbows and the direction of the pulse differ between lanes.
  private void circuit(double x, double y, double dx, double dy, int i, int j, double seed) {
    double u = x + dx * (.32 + seed * .36);
    double offset = dy * ((j & 1) == 0 ? .21 : -.21);
    double left = y + offset * Math.cos(i * dx * 3);
    double right = y + offset * Math.cos((i + 1) * dx * 3);
    double mid = y + (seed < .5 ? .31 : -.31) * dy;
    double phase = j * 2.4 + x * 6;
    double w = .016 * dy;
    Vec3 a = normal(x, left), b = normal(u, left), c = normal(u, mid);
    Vec3 d = normal(x + .83 * dx, mid), f = normal(x + .83 * dx, right);
    line(a, b, w, phase, false);
    line(b, c, w, phase + dx * 2.5, false);
    line(c, d, w, phase + dx * 4, false);
    line(d, f, w, phase + dx * 4.9, false);
    line(f, normal(x + dx, right), w, phase + dx * 5.5, false);
    if (seed > .37) {
      Vec3 east = new Vec3(-Math.sin(u), 0, Math.cos(u));
      Vec3 north = east.cross(b);
      arc(b, east, north, dy * .097, w, phase + dx * 2, 0, TURN, detail == 0 ? 5 : 8);
    }
  }

  private static Vec3 at(Vec3 n, Vec3 east, Vec3 north, double x, double y) {
    return n.add(east.scale(x)).add(north.scale(y)).normalize();
  }

  private void arc(Vec3 n, Vec3 east, Vec3 north, double r, double width, double phase,
      double start, double span, int steps) {
    Vec3 a = at(n, east, north, r * Math.cos(start), r * Math.sin(start));
    for (int i = 1; i <= steps; i++) {
      double t = start + span * i / steps;
      Vec3 b = at(n, east, north, r * Math.cos(t), r * Math.sin(t));
      line(a, b, width, phase, true);
      a = b;
    }
  }

  private void rune(double x, double y, double size, double seed) {
    Vec3 n = normal(x, y), east = new Vec3(-Math.sin(x), 0, Math.cos(x));
    Vec3 up = east.cross(n);
    double phase = TURN * seed;
    for (int k = 0; k < 3; k++)
      arc(n, east, up, size * .37, size * .011, phase + k * .38,
          phase + k * TURN / 3, 1.36, 2 + detail);
    Vec3 dx = east.scale(seed > .5 ? size : -size), dy = up.scale(size);
    double w = size * .016;
    Vec3 foot = at(n, dx, dy, 0, -.24), arm = at(n, dx, dy, .18, -.06);
    line(foot, at(n, dx, dy, 0, .26), w, phase, false);
    line(foot, arm, w, phase, false);
    line(at(n, dx, dy, -.18, .14), at(n, dx, dy, .13, -.13), w, phase, false);
    if (seed > .33) line(arm, at(n, dx, dy, -.09, .19), w, phase, false);
  }

  // The light travels along each clipped strand. Integral frequencies keep
  // the travelling highlights continuous across the last longitude.
  private void strands() {
    boolean silk = pattern == FieldVisuals.SILK;
    int bands = 8 + detail * 4, steps = 48 + detail * 24;
    double width = (silk ? .0021 : .003) * 16 / bands;
    for (int j = -bands; j < bands; j++) {
      double y = (j + .5) * Math.PI / (2 * bands);
      if (terrain != null && Math.sin(y + .20 * Math.cos(y)) * radius < terrain.bottom) continue;
      Vec3 last = null;
      for (int i = 0; i <= steps; i++) {
        double x = TURN * i / steps;
        double bend = silk ? .047 * Math.sin(12 * x) :
            .135 * Math.sin(6 * x) + .066 * Math.sin(3 * x - 4.5 * y);
        Vec3 next = normal(x, y + bend * Math.cos(y));
        if (last != null) line(last, next, width, x * 8 + j, false);
        last = next;
      }
    }
    if (!silk) return;
    for (int j = 0; j < steps / 2; j++) {
      double x = TURN * 2 * j / steps;
      Vec3 last = null;
      for (int i = -bands; i <= bands; i++) {
        double y = 1.46 * i / bands;
        Vec3 next = normal(x + .05 * Math.sin(y * 11.78), y);
        if (last != null) line(last, next, width, y * 9 + j, true);
        last = next;
      }
    }
  }

  private void render(EmitterEntity e, FieldMaterial material, Matrix4f matrix, double minimum,
      float progress, float opacity, List<SphereRenderer.Ripple> waves) {
    VertexConsumer vertices = material.vertices();
    int color = e.color, accent = FieldVisuals.accent(e.controls, color);
    boolean runes = pattern == FieldVisuals.RUNES, silk = pattern == FieldVisuals.SILK;
    float clock = material.phase() * (runes ? 5 : pattern == FieldVisuals.CIRCUIT ? 13 : 19);
    for (int i = 0; i < strokes.size(); i++) {
      Stroke s = strokes.get(i);
      Vec3 n = s.normal;
      float fade = opacity * material.traceOpacity(n) * ShellDetails.visibility(e, n, minimum, progress);
      if (fade <= 0) continue;
      float hit = waves.isEmpty() ? 0 : SphereRenderer.ripple(n, waves, radius);
      if (material.response != null) {
        int mark = material.response.sample(.5 + n.x * radius, n.y * radius, .5 + n.z * radius);
        fade *= 1 - Math.min(1, (mark & 255) / 205f);
        hit = Math.max(hit, (mark >> 8) / 255f);
      }
      float pulse = .5f + .5f * Mth.cos(s.phase - clock);
      pulse *= pulse * pulse;
      if (!runes) pulse *= pulse;
      float power = silk ? .24f : pattern == FieldVisuals.FLUX ? .32f : .42f;
      if (s.accent) power = runes ? .28f : silk ? .21f : .64f;
      float charge = Math.min(1, hit * 1.7f);
      float alpha = Math.min(.96f, fade * (power + .45f * pulse + .83f * charge));
      int ink = material.traceColor(n, radius, s.accent ? accent : color);
      ink = EnergyColors.mix(ink, 0xFFFFFF, Math.min(.92f, .10f + .49f * pulse + .81f * charge));
      float spread = s.accent ? .48f : silk ? .95f : runes ? .65f : .80f;
      s.strip.pulse(vertices, matrix, ink, alpha, s.expandable ? spread * charge : 0);
    }
  }
}

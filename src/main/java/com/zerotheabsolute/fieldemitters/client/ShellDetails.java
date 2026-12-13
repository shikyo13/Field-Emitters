package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zeromods.core.animation.EnergyColors;
import com.zerotheabsolute.fieldemitters.DomeTerrain;
import com.zerotheabsolute.fieldemitters.EmitterEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Reusable terrain-cut strips for the border and shader pack geometry. */
final class ShellDetails {
  private static final Vec3 Y = new Vec3(0, 1, 0);
  private static final Vec3 X = new Vec3(1, 0, 0);
  private static final int DIVISIONS = 14;

  record Strip(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
    void draw(VertexConsumer v, Matrix4f m, int color, float alpha) {
      SphereRenderer.quad(v, m, a, b, c, d, color, alpha);
    }

    // Bound the full flare once, when the strip is built. At a terrain cut only
    // the light changes, so a clipped edge never expands through a step.
    boolean expandable(DomeTerrain.Profile terrain) {
      if (terrain == null) return true;
      double margin = a.distanceTo(d);
      double low = Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y)) - margin;
      int x0 = terrain.cell(Math.min(a.x, b.x) - 2 * margin);
      int x1 = terrain.cell(Math.max(a.x, b.x) + 2 * margin);
      int z0 = terrain.cell(Math.min(a.z, b.z) - 2 * margin);
      int z1 = terrain.cell(Math.max(a.z, b.z) + 2 * margin);
      for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++)
        if (low <= terrain.height(x, z)) return false;
      return true;
    }

    void pulse(VertexConsumer v, Matrix4f m, int color, float alpha, float spread) {
      if (spread <= .01f) draw(v, m, color, alpha);
      else SphereRenderer.quad(v, m, a.lerp(d, -spread), b.lerp(c, -spread),
          c.lerp(b, -spread), d.lerp(a, -spread), color, alpha);
    }
  }

  record Rim(Vec3 direction, Strip halo, Strip core, Strip haloCross, Strip coreCross) {}
  record Edge(Vec3 direction, Strip line, boolean expandable) {}

  private static Strip strip(Vec3 a, Vec3 b, Vec3 direction, double width) {
    Vec3 r = direction.scale(width);
    return new Strip(a.subtract(r), b.subtract(r), b.add(r), a.add(r));
  }

  static Rim rim(DomeSurface.Edge edge) {
    var a = raised(edge.a());
    var b = raised(edge.b());
    var along = b.subtract(a).normalize();
    var side = across(along);
    var up = along.cross(side).normalize();
    return new Rim(a.lerp(b, .5).subtract(.5, 0, .5).normalize(),
        strip(a,b,side,.079), strip(a,b,side,.016), strip(a,b,up,.066), strip(a,b,up,.016));
  }

  private static Vec3 raised(Vec3 p) {
    return p.add(p.subtract(.5, 0, .5).normalize().scale(.015)).add(0, .012, 0);
  }

  private static Vec3 across(Vec3 direction) {
    return direction.cross(Math.abs(direction.y) > .999 ? X : Y).normalize();
  }

  private static Vec3 grid(Vec3 a, Vec3 b, Vec3 c, double i, double j) {
    return a.scale(DIVISIONS-i-j).add(b.scale(i)).add(c.scale(j)).normalize();
  }

  /** Each face supplies one half of the shared edges at its boundary. */
  static List<Edge> lattice(int radius, DomeTerrain.Profile terrain) {
    var lines = new ArrayList<Edge>();
    double g = (Math.sqrt(5) - 1) * .5, h = 1 - g;
    for (int x : new int[]{-1, 1}) for (int y : new int[]{-1, 1}) for (int z : new int[]{-1, 1}) {
      var a = new Vec3(0, y*g, z*h);
      var b = new Vec3(x*h, 0, z*g);
      var c = new Vec3(x*g, y*h, 0);
      face(a, b, c, radius, terrain, lines);
      if (x > 0) face(a, b, new Vec3(-h, 0, z*g), radius, terrain, lines);
      if (y > 0) face(b, c, new Vec3(x*g, -h, 0), radius, terrain, lines);
      if (z > 0) face(c, a, new Vec3(0, y*g, -h), radius, terrain, lines);
    }
    return List.copyOf(lines);
  }

  private static void face(Vec3 a, Vec3 b, Vec3 c, int radius, DomeTerrain.Profile terrain, List<Edge> lines) {
    for (int i = 0; i < DIVISIONS; i++) for (int j = 0; j < DIVISIONS-i; j++) {
      Vec3 center = grid(a,b,c,i + 1./3,j + 1./3);
      for (int k = 0; k < 3; k++) {
        double u = k == 0 ? i - 1./3 : i + 2./3;
        double v = k == 1 ? j - 1./3 : j + 2./3;
        boolean boundary = u < 0 || v < 0 || u + v > DIVISIONS;
        if (boundary) {
          u = i + (k == 0 ? 0 : .5);
          v = j + (k == 1 ? 0 : .5);
        }
        var end = grid(a,b,c,u,v);
        var normal = center.add(end).normalize();
        var startPoint = center.scale(radius + .015).add(.5,0,.5);
        var endPoint = end.scale(radius + .015).add(.5,0,.5);
        var line = strip(startPoint,endPoint,normal.cross(end.subtract(center)).normalize(),radius * .00185);
        clip(terrain, line, s -> lines.add(new Edge(normal, s, s.equals(line) && s.expandable(terrain))));
      }
    }
  }

  static void clip(DomeTerrain.Profile terrain, Strip strip, java.util.function.Consumer<Strip> out) {
    if (terrain == null) { out.accept(strip); return; }
    DomeSurface.clip(terrain, List.of(strip.a,strip.b,strip.c,strip.d), p -> {
      if (p.size() == 4) out.accept(new Strip(p.get(0),p.get(1),p.get(2),p.get(3)));
      else for (int i = 1; i + 1 < p.size(); i++)
        out.accept(new Strip(p.get(0),p.get(i),p.get(i+1),p.get(i+1)));
    }, null);
  }

  // A thin contour drawn from interpolated impact brightness can break at triangle edges.
  // Use two continuous circles on the sphere and clip the strip to the same terrain as the field.
  static void rings(EmitterEntity e, VertexConsumer v, Matrix4f matrix, DomeTerrain.Profile terrain,
      List<SphereRenderer.Ripple> waves, float opacity) {
    int radius = e.controls.sphereRadius;
    int color = com.zeromods.core.animation.EnergyColors.mix(e.controls.accentColor(e.color), 0xFFFFFF, .48f);
    // Dense overlapping impacts already light the surface. Fade the fine lines out as it fills.
    float strength = Math.min(1, (12 - waves.size()) / 7f);
    if (strength <= 0) return;
    for (var wave : waves) {
      double angle = wave.radius() / radius;
      if (angle <= 0 || angle >= Math.PI) continue;
      float alpha = .78f * opacity * strength * wave.fade() * wave.fade()
          * (float) Math.min(1, Math.sin(angle) * radius * 3);
      if (alpha < .025f) continue;
      Vec3 axis = wave.normal();
      Vec3 a = across(axis);
      Vec3 b = axis.cross(a);
      double width = Math.min(.026 / radius, Math.min(angle, Math.PI - angle) * .45);
      double r = radius + .012;
      double inner = r * Math.sin(angle - width);
      double outer = r * Math.sin(angle + width);
      Vec3 near = axis.scale(r * Math.cos(angle - width)).add(.5, 0, .5);
      Vec3 far = axis.scale(r * Math.cos(angle + width)).add(.5, 0, .5);
      int steps = Math.max(40, (int) Math.ceil(24 * Math.sqrt(r * Math.sin(angle))));
      Vec3 left = near.add(a.scale(inner));
      Vec3 right = far.add(a.scale(outer));
      for (int i = 1; i <= steps; i++) {
        double t = i * (2 * Math.PI / steps);
        Vec3 spoke = a.scale(Math.cos(t)).add(b.scale(Math.sin(t)));
        Vec3 nextLeft = near.add(spoke.scale(inner));
        Vec3 nextRight = far.add(spoke.scale(outer));
        clip(terrain, new Strip(left, nextLeft, nextRight, right), s -> s.draw(v, matrix, color, alpha));
        left = nextLeft;
        right = nextRight;
      }
    }
  }

  static void draw(EmitterEntity e, VertexConsumer v, Matrix4f m, ShellMesh mesh,
      float seconds, float progress, float opacity, double minimum,
      List<SphereRenderer.Ripple> waves, DomeTerrain.Profile terrain) {
    int accent = e.controls.accentColor(e.color);
    if (e.controls.pattern == 0) {
      if (mesh.lattice == null) mesh.lattice = lattice(e.controls.sphereRadius, terrain);
      for (var edge : mesh.lattice) {
        var n = edge.direction;
        float reveal = visibility(e,n,minimum,progress);
        if (reveal <= 0) continue;
        float hit = waves.isEmpty() ? 0 : SphereRenderer.ripple(n, waves, e.controls.sphereRadius);
        float pulse = (float)Math.cos(n.x*6 - n.y*7 + n.z*4 + seconds*.88);
        float charge = Math.min(1, 1.6f * hit);
        int tint = charge > 0 ? EnergyColors.mix(e.color, EnergyColors.highlight(accent, .78f), charge) : e.color;
        edge.line.pulse(v, m, tint, Math.min(1, .34f + .09f*pulse + .71f*charge) * opacity * reveal,
            edge.expandable ? .85f * charge : 0);
      }
    } else if (e.controls.pattern == 2) {
      boolean echoes = !waves.isEmpty() && FieldVisuals.detail(e) > 0;
      // Equal-area rows keep the same density up to the poles.
      for (int i = 0; i < 640; i++) {
        double phase = i*2.39996323;
        double y = (2*i+1)/640. - 1;
        double angle = phase + .024 * Math.sin(phase*17 + seconds*.39);
        double latitude = Math.asin(y) + .025 * Math.cos(phase*11 + seconds*.32);
        var n = SphereRenderer.point(1, angle, latitude).subtract(.5,0,.5);
        float reveal = visibility(e,n,minimum,progress);
        if (reveal <= 0) continue;
        float hit = waves.isEmpty() ? 0 : SphereRenderer.ripple(n, waves, e.controls.sphereRadius);
        float charge = Math.min(1, 2.3f * hit);
        float size = e.controls.sphereRadius * (.0044f + charge * .0018f);
        Vec3 center = n.scale(e.controls.sphereRadius + .015).add(.5,0,.5);
        Vec3 side = across(n);
        Vec3 up = n.cross(side).scale(size);
        float blink = .74f + .22f * (float)Math.sin(phase + seconds*.83);
        float alpha = (blink + (1 - blink) * charge) * opacity * reveal;
        int core = charge > 0 ? EnergyColors.highlight(accent, .93f * charge) : accent;
        if (charge > .04f) {
          // A short halo stays centered on each moving pixel. Keep the solid core small.
          Vec3 halo = up.scale(2.45);
          float power = charge * .41f * opacity * reveal;
          clip(terrain, strip(center.subtract(halo), center.add(halo), side, size * 2.45),
              s -> s.draw(v, m, accent, power));
          if (echoes) {
            // Split the glint along the tangent, keeping the same pixel pitch as it fades.
            Vec3 gap = side.scale(size * (2.8 + 1.6 * charge));
            Vec3 small = up.scale(.69);
            float glint = charge * .88f * opacity * reveal;
            for (int sign = -1; sign <= 1; sign += 2) {
              Vec3 q = center.add(gap.scale(sign));
              clip(terrain, strip(q.subtract(small), q.add(small), side, size * .69),
                  s -> s.draw(v, m, core, glint));
            }
          }
        }
        clip(terrain, strip(center.subtract(up),center.add(up),side,size), s -> s.draw(v,m,core,alpha));
      }
    }
  }

  static float visibility(EmitterEntity e, Vec3 n, double minimum, float progress) {
    if (progress >= 1) return 1;
    return SphereRenderer.coverage(e, Math.atan2(n.z,n.x), Math.asin(Math.max(-1,Math.min(1,n.y))), minimum, progress);
  }
}

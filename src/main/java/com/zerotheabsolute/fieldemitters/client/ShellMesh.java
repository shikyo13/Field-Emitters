package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.DomeTerrain;
import com.zerotheabsolute.fieldemitters.EmitterEntity;
import com.zerotheabsolute.fieldemitters.SphereField;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Immutable topology and reusable per-vertex samples for one curved projection. */
final class ShellMesh {
  private static final Map<EmitterEntity, ShellMesh> CACHE = new WeakHashMap<>();
  private final DomeTerrain.Profile terrain;
  private final int radius, columns;
  private final double minimum;
  final List<ShellDetails.Rim> rim;
  List<ShellDetails.Edge> lattice;
  SurfaceDetails details;
  ShellTraces traces;
  PackSurface.Samples shades;
  final Sample[] points;
  final int[] indices;
  final float[] reveal, impact, noise, pressure;
  final int[] response;

  record Sample(Vec3 position, Vec3 normal, double angle, double height) {
    static Sample at(Vec3 p, double minimum) {
      var n = p.subtract(.5, 0, .5).normalize();
      double h = (Math.asin(Mth.clamp(n.y, -1, 1)) - minimum) / (Math.PI / 2 - minimum);
      return new Sample(p, n, Math.atan2(n.z, n.x), h);
    }
  }

  static ShellMesh get(EmitterEntity e, DomeTerrain.Profile terrain, double minimum) {
    ShellMesh last = CACHE.get(e);
    int radius = e.controls.sphereRadius;
    int columns = radius > 16 ? 112 : 88;
    int detail=FieldVisuals.detail(e);
    if (!FieldRenderClock.preview(e)) {
      double distance = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
          .distanceTo(SphereField.center(e));
      // Different entry and exit distances keep the rim stable while the viewer hovers nearby.
      if (distance > radius * (last != null && last.columns == 56 ? 4.5 : 5.5)) columns = 56;
      else if (detail==2 && distance > radius * (last != null && last.columns==68 ? 2.9 : 3.4)) columns=68;
      else if (detail==2 && radius>16 && distance > radius*(last!=null && last.columns==88?1.65:1.95)) columns=88;
    }
    if (detail==0) columns=Math.min(columns,48);
    if (detail==1) columns=Math.min(columns,72);
    if (last != null && last.terrain == terrain && last.radius == radius
        && last.columns == columns && last.minimum == minimum) return last;
    int rows = terrain == null ? columns / 2 : (int)Math.ceil(columns * (.5 * Math.PI - minimum) / (2*Math.PI));
    var surface = DomeSurface.mesh(e, terrain, columns, rows);
    var mesh = new ShellMesh(surface, terrain, radius, columns, minimum);
    CACHE.put(e, mesh);
    return mesh;
  }

  private ShellMesh(DomeSurface.Mesh shell, DomeTerrain.Profile terrain, int radius, int columns, double minimum) {
    rim = shell.rim().stream().map(ShellDetails::rim).toList();
    this.terrain = terrain;
    this.radius = radius;
    this.columns = columns;
    this.minimum = minimum;
    var faces = shell.faces();
    var unique = new HashMap<Vec3, Integer>();
    int[] ids = new int[faces.size() * 4];
    int cursor = 0;
    for (int i = 0; i < faces.size(); i++) {
      var face = faces.get(i);
      Vec3 d = face.c();
      // Rejoin the two unchanged triangles of a latitude cell. Triangles cut
      // against terrain retain their original diagonal.
      if (i + 1 < faces.size()) {
        var other = faces.get(i + 1);
        if (other.a() == face.a() && other.b() == face.c() && face.a().y == face.b().y
            && face.c().y == other.c().y) {
          d = other.c();
          i++;
        }
      }
      ids[cursor++] = unique.computeIfAbsent(face.a(), k -> unique.size());
      ids[cursor++] = unique.computeIfAbsent(face.b(), k -> unique.size());
      ids[cursor++] = unique.computeIfAbsent(face.c(), k -> unique.size());
      ids[cursor++] = unique.computeIfAbsent(d, k -> unique.size());
    }
    indices = Arrays.copyOf(ids, cursor);
    points = new Sample[unique.size()];
    unique.forEach((p, i) -> points[i] = Sample.at(p, minimum));
    reveal = new float[points.length];
    impact = new float[points.length];
    pressure = new float[points.length];
    response = new int[points.length];
    noise = new float[points.length];
  }
}

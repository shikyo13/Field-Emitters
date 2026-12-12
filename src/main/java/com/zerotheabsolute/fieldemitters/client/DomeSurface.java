package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** Clips the curved shell to terrain columns, preserving the vertical edges of steps. */
final class DomeSurface {
  private static final double EPSILON = 1e-7;
  record Face(Vec3 a, Vec3 b, Vec3 c) {}
  record Edge(Vec3 a, Vec3 b) {}
  record Mesh(List<Face> faces, List<Edge> rim) {}
  private record Cached(DomeTerrain.Profile terrain, int longitudes, int latitudes, Mesh mesh) {}
  private static final Map<EmitterEntity, Cached> CACHE = new WeakHashMap<>();
  private static final Map<Integer, DomeTerrain.Profile> PREVIEWS = new HashMap<>();
  private record PointKey(long x, long y, long z) {
    PointKey(Vec3 p) { this(Math.round(p.x * 1e6), Math.round(p.y * 1e6), Math.round(p.z * 1e6)); }
  }
  private record EdgeKey(PointKey a, PointKey b) {}

  private DomeSurface() {}

  static DomeTerrain.Profile terrain(EmitterEntity e) {
    return FieldRenderClock.preview(e)
        ? PREVIEWS.computeIfAbsent(e.controls.sphereRadius, radius -> DomeTerrain.flat(radius, 0))
        : DomeTerrain.get(e);
  }

  static Mesh mesh(EmitterEntity e, DomeTerrain.Profile terrain, int longitudes, int latitudes) {
    if (terrain == null) return build(e.controls.sphereRadius, null, longitudes, latitudes);
    var old = CACHE.get(e);
    if (old != null && old.terrain == terrain && old.longitudes == longitudes && old.latitudes == latitudes)
      return old.mesh;
    var mesh = build(e.controls.sphereRadius, terrain, longitudes, latitudes);
    CACHE.put(e, new Cached(terrain, longitudes, latitudes, mesh));
    return mesh;
  }

  static Mesh build(int radius, DomeTerrain.Profile terrain, int longitudes, int latitudes) {
    var faces = new ArrayList<Face>();
    var edges = new LinkedHashMap<EdgeKey, Edge>();
    double minimum = terrain == null ? -Math.PI / 2 : Math.asin(terrain.bottom / radius);
    double range = Math.PI / 2 - minimum;
    for (int x = 0; x < longitudes; x++)
      for (int y = 0; y < latitudes; y++) {
        double u = x * Math.PI * 2 / longitudes, next = (x + 1) * Math.PI * 2 / longitudes;
        double v = minimum + range * y / latitudes, up = minimum + range * (y + 1) / latitudes;
        Vec3 a = SphereRenderer.point(radius, u, v), b = SphereRenderer.point(radius, next, v),
            c = SphereRenderer.point(radius, next, up), d = SphereRenderer.point(radius, u, up);
        if (terrain == null) {
          if (y > 0) faces.add(new Face(a, b, c));
          if (y + 1 < latitudes) faces.add(new Face(a, c, d));
          continue;
        }
        clip(terrain, List.of(a, b, c), polygon -> add(faces, polygon), edge -> add(edges, edge));
        clip(terrain, List.of(a, c, d), polygon -> add(faces, polygon), edge -> add(edges, edge));
      }
    return new Mesh(List.copyOf(faces), List.copyOf(edges.values()));
  }

  private static void add(List<Face> faces, List<Vec3> p) {
    for (int i = 1; i + 1 < p.size(); i++)
      if (p.get(i).subtract(p.get(0)).cross(p.get(i + 1).subtract(p.get(0))).lengthSqr() > 1e-16)
        faces.add(new Face(p.get(0), p.get(i), p.get(i + 1)));
  }

  private static void add(Map<EdgeKey, Edge> edges, Edge edge) {
    if (edge.a.distanceToSqr(edge.b) < 1e-12) return;
    var a = new PointKey(edge.a); var b = new PointKey(edge.b);
    if (!edges.containsKey(new EdgeKey(b, a))) edges.putIfAbsent(new EdgeKey(a, b), edge);
  }

  static void clip(DomeTerrain.Profile t, List<Vec3> polygon, Consumer<List<Vec3>> output,
      Consumer<Edge> rim) {
    double minX = Double.POSITIVE_INFINITY, minZ = minX, minY = minX;
    double maxX = Double.NEGATIVE_INFINITY, maxZ = maxX, maxY = maxX;
    for (var p : polygon) {
      minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x);
      minY = Math.min(minY, p.y); maxY = Math.max(maxY, p.y);
      minZ = Math.min(minZ, p.z); maxZ = Math.max(maxZ, p.z);
    }
    int x0 = t.cell(minX + EPSILON), x1 = t.cell(maxX - EPSILON);
    int z0 = t.cell(minZ + EPSILON), z1 = t.cell(maxZ - EPSILON);
    x1 = Math.max(x0, x1); z1 = Math.max(z0, z1);
    double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;
    for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
      double floor = t.height(x, z); low = Math.min(low, floor); high = Math.max(high, floor);
    }
    if (rim != null)
      for (int x = t.cell(minX - EPSILON); x <= t.cell(maxX + EPSILON); x++)
        for (int z = t.cell(minZ - EPSILON); z <= t.cell(maxZ + EPSILON); z++)
          high = Math.max(high, t.height(x, z));
    if (minY > high + EPSILON) { output.accept(polygon); return; }
    if (maxY < low - EPSILON) return;
    for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
      double floor = t.height(x, z);
      if (maxY < floor - EPSILON) continue;
      var p = plane(polygon, 0, t.edge(x), true);
      p = plane(p, 0, t.edge(x + 1), false);
      p = plane(p, 2, t.edge(z), true);
      p = plane(p, 2, t.edge(z + 1), false);
      p = plane(p, 1, floor, true);
      if (p.size() < 3) continue;
      output.accept(p);
      if (rim == null) continue;
      for (int i = 0; i < p.size(); i++) {
        Vec3 a = p.get(i), b = p.get((i + 1) % p.size());
        if (Math.abs(a.y - floor) < EPSILON && Math.abs(b.y - floor) < EPSILON) {
          rim.accept(new Edge(a, b)); continue;
        }
        double neighbor = floor;
        if (on(a.x, b.x, t.edge(x))) neighbor = Math.max(neighbor, t.height(x - 1, z));
        if (on(a.x, b.x, t.edge(x + 1))) neighbor = Math.max(neighbor, t.height(x + 1, z));
        if (on(a.z, b.z, t.edge(z))) neighbor = Math.max(neighbor, t.height(x, z - 1));
        if (on(a.z, b.z, t.edge(z + 1))) neighbor = Math.max(neighbor, t.height(x, z + 1));
        if (neighbor > floor + EPSILON) {
          if (a.y <= neighbor && b.y <= neighbor) rim.accept(new Edge(a, b));
          else if ((a.y < neighbor) != (b.y < neighbor)) {
            Vec3 cut = a.lerp(b, (neighbor - a.y) / (b.y - a.y));
            rim.accept(a.y < neighbor ? new Edge(a, cut) : new Edge(cut, b));
          }
        }
      }
    }
  }

  private static boolean on(double a, double b, double edge) {
    return Math.abs(a - edge) < EPSILON && Math.abs(b - edge) < EPSILON;
  }

  static List<Vec3> plane(List<Vec3> input, int axis, double value, boolean above) {
    if (input.isEmpty()) return input;
    var output = new ArrayList<Vec3>();
    Vec3 a = input.get(input.size() - 1);
    double da = coordinate(a, axis) - value;
    boolean inA = above ? da >= -EPSILON : da <= EPSILON;
    for (var b : input) {
      double db = coordinate(b, axis) - value;
      boolean inB = above ? db >= -EPSILON : db <= EPSILON;
      if (inA != inB) output.add(a.lerp(b, da / (da - db)));
      if (inB) output.add(b);
      a = b; da = db; inA = inB;
    }
    return output;
  }

  private static double coordinate(Vec3 p, int axis) { return axis == 0 ? p.x : axis == 1 ? p.y : p.z; }
}

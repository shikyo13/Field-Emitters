package com.zerotheabsolute.fieldemitters;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Four mutually connected corner rails define one coplanar rectangular field. */
final class RailPanels {
  record Edge(BlockPos a, BlockPos b) {
    static Edge of(BlockPos a, BlockPos b) {
      return a.asLong() < b.asLong() ? new Edge(a, b) : new Edge(b, a);
    }
  }
  record Result(Map<BlockPos, EmitterEntity.Link> panels, Set<Edge> edges) {
    boolean covers(BlockPos a, BlockPos b) { return edges.contains(Edge.of(a, b)); }
  }

  static Result find(List<EmitterEntity> emitters, Map<BlockPos, List<EmitterEntity>> adjacency) {
    var panels = new HashMap<BlockPos, EmitterEntity.Link>();
    var edges = new HashSet<Edge>();
    for (var a : emitters) {
      if (!corner(a)) continue;
      var ports = RailGeometry.ports(a.getBlockState());
      if (ports.size() != 2) continue;
      var u = ports.get(0);
      var v = ports.get(1);
      var b = along(a, u, adjacency);
      var c = along(a, v, adjacency);
      if (!corner(b) || !corner(c)) continue;
      var d = along(b, v, adjacency);
      if (!corner(d) || along(c, u, adjacency) != d) continue;
      var p = a.getBlockPos();
      if (List.of(b, c, d).stream().anyMatch(e -> e.getBlockPos().asLong() < p.asLong())) continue;
      int length = p.distManhattan(b.getBlockPos());
      int width = p.distManhattan(c.getBlockPos());
      if (!d.getBlockPos().equals(p.relative(u, length).relative(v, width))) continue;
      var normal = Arrays.stream(Direction.Axis.values())
          .filter(axis -> axis != u.getAxis() && axis != v.getAxis()).findFirst().orElseThrow();
      boolean compatible = true;
      for (var e : List.of(a, b, c, d))
        for (var port : RailGeometry.ports(e.getBlockState()))
          if (RailGeometry.normal(e.controls, e.getBlockState(), port) != normal
              || normal == Direction.Axis.Y && e.controls.railCentered != a.controls.railCentered)
            compatible = false;
      if (!compatible) continue;
      // The entire panel must be available before its visual or collision geometry is created.
      for (int i = 0; i <= length && compatible; i++)
        for (int j = 0; j <= width; j++)
          if (!a.getLevel().hasChunkAt(p.relative(u, i).relative(v, j))) { compatible = false; break; }
      if (!compatible) continue;
      int[] heights = new int[length + 1];
      for (int i = 0; i <= length; i++) heights[i] = p.getY() + u.getStepY() * i;
      var n = Direction.fromAxisAndDirection(normal, Direction.AxisDirection.POSITIVE).getNormal();
      var cross = n.cross(u.getNormal());
      int sign = cross.getX() * v.getStepX() + cross.getY() * v.getStepY()
          + cross.getZ() * v.getStepZ() > 0 ? 1 : -1;
      panels.put(p, new EmitterEntity.Link(b.getBlockPos(), u.getStepX(), u.getStepZ(), heights,
          u.getStepY(), normal, true, null, a.controls.railCentered, width + 1, sign));
      edges.add(Edge.of(p, b.getBlockPos()));
      edges.add(Edge.of(p, c.getBlockPos()));
      edges.add(Edge.of(b.getBlockPos(), d.getBlockPos()));
      edges.add(Edge.of(c.getBlockPos(), d.getBlockPos()));
    }
    return new Result(panels, edges);
  }

  private static boolean corner(EmitterEntity e) {
    return e != null && e.enabled && HardwareAssembly.ready(e) && e.getBlockState().getBlock() instanceof CornerRailBlock;
  }

  private static EmitterEntity along(EmitterEntity e, Direction direction,
      Map<BlockPos, List<EmitterEntity>> adjacency) {
    if (!RailGeometry.ports(e.getBlockState()).contains(direction)) return null;
    for (var other : adjacency.getOrDefault(e.getBlockPos(), List.of())) {
      int distance = e.getBlockPos().distManhattan(other.getBlockPos());
      if (distance > 0 && other.getBlockPos().equals(e.getBlockPos().relative(direction, distance))
          && RailGeometry.ports(other.getBlockState()).contains(direction.getOpposite())
          && adjacency.getOrDefault(other.getBlockPos(), List.of()).contains(e)) return other;
    }
    return null;
  }
}

package com.zerotheabsolute.fieldemitters;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.Collection;

public final class RailGeometry {
  /** Front surface of the seated emitting strip, measured from its mounting face. */
  public static final float APERTURE_DEPTH = .14378f;
  private RailGeometry() {}

  // The client gets outgoing links, but no server network cache. Index the other
  // mounts so their normal block collision can resolve the owner in constant time.
  private static final Map<Level, Map<BlockPos, Set<BlockPos>>> CLIENT_SOURCES = new WeakHashMap<>();

  static Set<BlockPos> endpoints(EmitterEntity source) {
    var ends = new HashSet<BlockPos>();
    var start = source.getBlockPos();
    for (var link : source.links) {
      if (!link.rail()) continue;
      ends.add(start);
      ends.add(link.target());
      if (link.width() > 1) {
        ends.add(link.cell(start, 0, link.width() - 1));
        ends.add(link.cell(start, link.length(), link.width() - 1));
      }
    }
    return ends;
  }

  static void indexClient(EmitterEntity source, boolean add) {
    var level = source.getLevel();
    if (level == null || !level.isClientSide || source.links.isEmpty() || !source.isRail()) return;
    var index = CLIENT_SOURCES.computeIfAbsent(level, key -> new HashMap<>());
    var start = source.getBlockPos();
    for (var end : endpoints(source)) {
      if (end.equals(start)) continue;
      if (add) {
        index.computeIfAbsent(end, key -> new HashSet<>()).add(start);
      } else {
        var owners = index.get(end);
        if (owners != null && owners.remove(start) && owners.isEmpty()) index.remove(end);
      }
    }
  }

  static Set<BlockPos> clientSources(Level level, BlockPos mount) {
    var index = CLIENT_SOURCES.get(level);
    return index == null ? Set.of() : index.getOrDefault(mount, Set.of());
  }

  public static List<Direction> ports(BlockState state) {
    var first = state.getValue(RailBlock.FACING);
    if (state.getBlock() instanceof CornerRailBlock) {
      var second = state.getValue(CornerRailBlock.SECOND);
      if (first.getAxis() != second.getAxis()) return List.of(first, second);
    }
    return List.of(first);
  }

  public static Direction.Axis normal(ControlSettings settings, Direction port) {
    var normal = Direction.Axis.values()[settings.railNormal];
    return normal == port.getAxis()
        ? (port.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z) : normal;
  }

  public static Direction.Axis normal(ControlSettings settings, BlockState state, Direction port) {
    var ports = ports(state);
    if (ports.size() == 2) {
      for (var axis : Direction.Axis.values())
        if (axis != ports.get(0).getAxis() && axis != ports.get(1).getAxis()) return axis;
    }
    return normal(settings, port);
  }

  public static boolean supportsBridge(BlockState state) {
    return ports(state).stream().noneMatch(port -> port.getAxis() == Direction.Axis.Y);
  }

  public static int planeMask(BlockState state) {
    int mask = (1 << Direction.Axis.values().length) - 1;
    for (var port : ports(state)) mask &= ~(1 << port.getAxis().ordinal());
    return mask;
  }

  /** Every port in a connected pane must lie in its plane, including both corner arms. */
  public static int planeMask(Collection<EmitterEntity> members) {
    int mask = (1 << Direction.Axis.values().length) - 1;
    for (var member : members)
      if (member.isRail()) mask &= planeMask(member.getBlockState());
    return mask;
  }

  public static boolean constrain(ControlSettings settings, int planes) {
    if (planes == 0 || (planes & (1 << settings.railNormal)) != 0) return false;
    settings.railNormal = Integer.numberOfTrailingZeros(planes);
    return true;
  }

  public static boolean aligned(EmitterEntity a, EmitterEntity b, Direction port) {
    var normal = normal(a.controls, a.getBlockState(), port);
    return normal == normal(b.controls, b.getBlockState(), port.getOpposite())
        && (normal != Direction.Axis.Y || a.controls.railCentered == b.controls.railCentered);
  }
}

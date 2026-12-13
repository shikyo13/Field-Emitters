package com.zerotheabsolute.fieldemitters;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.*;

/** The terrain cut shared by dome rendering, collision and detection. Coordinates are emitter-local. */
public final class DomeTerrain {
  public static final int RESOLUTION = 2;
  public static final double STEP = 1.0 / RESOLUTION;
  private static final int REFRESH_TICKS = 10;
  private static final Map<EmitterEntity, Entry> CACHE =
      Collections.synchronizedMap(new WeakHashMap<>());
  private record Entry(long tick, Profile profile) {}

  private DomeTerrain() {}

  public static final class Profile {
    public final int radius, size;
    public final double bottom;
    private final double[] heights;
    private final Map<BlockPos, VoxelShape> collisions = new ConcurrentHashMap<>();

    private Profile(int radius, double bottom, double[] heights) {
      this.radius = radius;
      this.size = (radius * 2 + 1) * RESOLUTION;
      this.bottom = bottom;
      this.heights = heights;
    }

    public double height(int x, int z) {
      return x < 0 || z < 0 || x >= size || z >= size ? bottom : heights[x * size + z];
    }

    public double height(double x, double z) { return height(cell(x), cell(z)); }
    public int cell(double coordinate) { return (int)Math.floor((coordinate + radius) * RESOLUTION); }
    public double edge(int cell) { return cell * STEP - radius; }

    public boolean visible(BlockPos local) {
      for (int x = 0; x < RESOLUTION; x++)
        for (int z = 0; z < RESOLUTION; z++)
          if (height(local.getX() + (x + .5) * STEP, local.getZ() + (z + .5) * STEP)
              < local.getY() + 1) return true;
      return false;
    }

    public VoxelShape collision(BlockPos local, VoxelShape shell) {
      return collisions.computeIfAbsent(local, p -> {
        var above = Shapes.empty();
        for (int x = 0; x < RESOLUTION; x++)
          for (int z = 0; z < RESOLUTION; z++) {
            double floor = Math.max(0, height(p.getX() + (x + .5) * STEP,
                p.getZ() + (z + .5) * STEP) - p.getY());
            if (floor < 1) above = Shapes.or(above,
                Shapes.box(x * STEP, floor, z * STEP, (x + 1) * STEP, 1, (z + 1) * STEP));
          }
        return Shapes.join(shell, above, BooleanOp.AND);
      });
    }
  }

  public static Profile flat(int radius, double bottom) {
    int size = (radius * 2 + 1) * RESOLUTION;
    var heights = new double[size * size];
    Arrays.fill(heights, bottom);
    return new Profile(radius, bottom, heights);
  }

  public static Profile get(EmitterEntity e) {
    var level = e.getLevel();
    int radius = e.controls.sphereRadius;
    double bottom = Math.max(-SphereField.DOME_DEPTH, level.getMinBuildHeight() - e.getBlockPos().getY());
    long now = level.getGameTime();
    var old = CACHE.get(e);
    if (old != null && old.profile.radius == radius && old.profile.bottom == bottom
        && now >= old.tick && now - old.tick < REFRESH_TICKS) return old.profile;
    var next = sample(e, radius, bottom);
    if (old != null && old.profile.radius == radius && old.profile.bottom == bottom
        && Arrays.equals(old.profile.heights, next.heights)) next = old.profile;
    CACHE.put(e, new Entry(now, next));
    return next;
  }

  private static Profile sample(EmitterEntity e, int radius, double bottom) {
    var result = flat(radius, bottom);
    var level = e.getLevel();
    var origin = e.getBlockPos();
    var pos = new BlockPos.MutableBlockPos();
    int lowest = Math.max(level.getMinBuildHeight(), origin.getY() + (int)Math.floor(bottom) - 1);
    for (int x = -radius; x <= radius; x++)
      for (int z = -radius; z <= radius; z++) {
        if (x * x + z * z > (radius + 1) * (radius + 1)) continue;
        pos.set(origin.getX() + x, origin.getY(), origin.getZ() + z);
        if (!level.hasChunkAt(pos)) continue;
        int highest = Math.min(origin.getY(),
            level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - 1);
        int remaining = RESOLUTION * RESOLUTION;
        boolean[] found = new boolean[RESOLUTION * RESOLUTION];
        for (int y = highest; y >= lowest && remaining > 0; y--) {
          pos.setY(y);
          var state = level.getBlockState(pos);
          if (state.isAir() || state.getBlock() instanceof LeavesBlock
              || state.is(FieldEmitters.FIELD.get()) || state.getBlock() instanceof EmitterBlock
              || state.getBlock() instanceof TowerBlock || state.getBlock() instanceof RailBlock
              || state.getBlock() instanceof CornerRailBlock) continue;
          var shape = state.getBlock() instanceof SnowLayerBlock
              ? state.getShape(level, pos) : state.getCollisionShape(level, pos);
          if (shape.isEmpty() || !(Block.isFaceFull(shape, Direction.UP)
              || Block.isFaceFull(shape, Direction.DOWN))) continue;
          var boxes = shape.toAabbs();
          for (int sx = 0; sx < RESOLUTION; sx++)
            for (int sz = 0; sz < RESOLUTION; sz++) {
              int sub = sx * RESOLUTION + sz;
              if (found[sub]) continue;
              double px = (sx + .5) * STEP, pz = (sz + .5) * STEP, top = 0;
              for (var box : boxes)
                if (px >= box.minX && px <= box.maxX && pz >= box.minZ && pz <= box.maxZ)
                  top = Math.max(top, box.maxY);
              if (top <= 0) continue;
              int ix = (x + radius) * RESOLUTION + sx, iz = (z + radius) * RESOLUTION + sz;
              double surface = y + top;
              // Follow solid terrain upward from the emitter's ground level. An air
              // gap ends the ground surface, so roofs cannot remove the field below.
              for (int above = y + 1; above <= origin.getY() + radius
                  && surface >= above - 1.0e-6; above++) {
                pos.setY(above);
                var upperState = level.getBlockState(pos);
                if (upperState.getBlock() instanceof LeavesBlock
                    || upperState.is(FieldEmitters.FIELD.get())
                    || upperState.getBlock() instanceof EmitterBlock
                    || upperState.getBlock() instanceof TowerBlock
                    || upperState.getBlock() instanceof RailBlock
                    || upperState.getBlock() instanceof CornerRailBlock) break;
                var upperShape = upperState.getBlock() instanceof SnowLayerBlock
                    ? upperState.getShape(level, pos) : upperState.getCollisionShape(level, pos);
                if (!(Block.isFaceFull(upperShape, Direction.UP)
                    || Block.isFaceFull(upperShape, Direction.DOWN))) break;
                double next = surface;
                for (var box : upperShape.toAabbs())
                  if (px >= box.minX && px <= box.maxX && pz >= box.minZ && pz <= box.maxZ
                      && above + box.minY <= surface + 1.0e-6)
                    next = Math.max(next, above + box.maxY);
                if (next <= surface) break;
                surface = next;
              }
              pos.setY(y);
              result.heights[ix * result.size + iz] = Math.max(bottom, surface - origin.getY());
              found[sub] = true;
              remaining--;
            }
        }
      }
    return result;
  }
}

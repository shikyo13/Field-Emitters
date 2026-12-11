package com.zerotheabsolute.fieldemitters;

import java.util.List;

/** A corner field closes toward its centre without overlapping its growing surfaces. */
public final class RailFormation {
  public static final float TICKS_PER_BLOCK = 2;
  public static final float START = -.5f + RailGeometry.APERTURE_DEPTH;

  private RailFormation() {}

  public record Region(float start, float end, float low, float high) {}

  public static boolean symmetric(EmitterEntity emitter, EmitterEntity.Link link) {
    if (!link.rail()) return false;
    if (link.width() > 1 || emitter.getBlockState().getBlock() instanceof CornerRailBlock) return true;
    return emitter.getLevel() != null && emitter.getLevel().hasChunkAt(link.target())
        && emitter.getLevel().getBlockState(link.target()).getBlock() instanceof CornerRailBlock;
  }

  public static float end(int length) { return length - START; }

  public static float duration(int length, int width) {
    return TICKS_PER_BLOCK * Math.max(end(length) - START, width > 1 ? width : 0);
  }

  /** Normalized arrival time at a point, shared by the reveal and gameplay activation. */
  public static float arrival(int length, int width, float along, float across) {
    float x = (along - START) / (end(length) - START);
    float distance = 2 * Math.min(x, 1 - x);
    if (width > 1) {
      float y = (across + .5f) / width;
      distance = Math.min(distance, 2 * Math.min(y, 1 - y));
    }
    return net.minecraft.util.Mth.clamp(distance, 0, 1);
  }

  public static List<Region> regions(int length, int width, float progress) {
    float end = end(length), low = -.5f, high = width - .5f;
    if (progress <= 0) return List.of();
    if (progress >= 1) return List.of(new Region(START, end, low, high));
    float x = (end - START) * progress / 2;
    var near = new Region(START, START + x, low, high);
    var far = new Region(end - x, end, low, high);
    if (width == 1) return List.of(near, far);
    float y = width * progress / 2;
    return List.of(near, far,
        new Region(START + x, end - x, low, low + y),
        new Region(START + x, end - x, high - y, high));
  }
}

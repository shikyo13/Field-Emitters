package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import java.util.Objects;

/**
 * Settled hardware is meshed with its chunk, like an ordinary block. The block-entity renderer
 * draws a whole mechanism only while it assembles or moves, and otherwise only its lit materials.
 */
final class HardwareChunks {
  private static long frame;
  /** False where the chunk renderer cannot take custom block models; the block entity then draws all. */
  static java.util.function.BooleanSupplier supported = () -> true;
  private HardwareChunks() {}

  static void beginFrame() { frame++; }

  /** Null while the mechanism moves; otherwise a value naming the settled pose. */
  static Object settled(EmitterEntity emitter, float time) {
    if (emitter.isRail()) return RailHardwareRenderer.settled(emitter, time);
    return HardwareAssembly.age(emitter, time) >= HardwareAssembly.duration(emitter) ? Boolean.TRUE : null;
  }

  /** True until the chunk mesh shows this emitter's settled hardware. */
  static boolean drawAll(EmitterEntity emitter, float time) {
    if (FieldRenderClock.preview(emitter)) return true;
    sync(emitter, time, true);
    // A section marked this frame is rebuilt at the start of the next one.
    return emitter.bakedHardware == null || emitter.bakedFrame == frame;
  }

  /**
   * Hands a newly settled pose to the chunk mesh, or takes the mechanism back when it starts to
   * move. A visible change rebuilds nearby sections on the render thread so nothing blinks.
   */
  static void sync(EmitterEntity emitter, float time, boolean visible) {
    var level = emitter.getLevel();
    if (level == null || !level.isClientSide || FieldRenderClock.preview(emitter) || !supported.getAsBoolean()) return;
    var settled = settled(emitter, time);
    if (Objects.equals(settled, emitter.bakedHardware)) return;
    emitter.bakedHardware = settled;
    emitter.bakedFrame = frame;
    int height = emitter.isTower() ? TowerBlock.HEIGHT : emitter.isRail() ? 1 : 5;
    for (int i = 0; i < height; i++) {
      var pos = emitter.getBlockPos().above(i);
      var state = level.getBlockState(pos);
      level.sendBlockUpdated(pos, state, state, visible ? 8 : 0);
    }
  }
}

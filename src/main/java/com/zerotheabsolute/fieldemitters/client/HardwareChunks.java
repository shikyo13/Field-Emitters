package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Settled hardware is meshed with its chunk, like an ordinary block. The block-entity renderer
 * draws a whole mechanism only while it assembles or moves, and otherwise only its lit materials.
 */
final class HardwareChunks {
  private static volatile long frame;

  /** Each new pose owns a fresh request. A worker finishing an old mesh cannot acknowledge a new pose. */
  static final class Mesh {
    final Object pose;
    final int finish;
    private final AtomicInteger pending;
    private volatile long completed = Long.MAX_VALUE;

    Mesh(Object pose, int height, int finish) {
      this.finish = finish;
      this.pose = pose;
      pending = new AtomicInteger((1 << height) - 1);
    }

    void meshed(int section) {
      int bit = 1 << section;
      if ((pending.get() & bit) != 0 && pending.getAndUpdate(mask -> mask & ~bit) == bit)
        completed = frame;
    }
  }

  /** False where the chunk renderer cannot take custom block models; the block entity then draws all. */
  static java.util.function.BooleanSupplier supported = () -> true;
  private HardwareChunks() {}

  private static boolean shaderPack;

  static void beginFrame() {
    frame++;
    shaderPack = com.zeromods.core.client.ShaderPackCompat.active();
  }

  static boolean livePost(EmitterEntity emitter) {
    return shaderPack && !emitter.isRail() && !emitter.isTower();
  }

  /** Null while the mechanism moves; otherwise a value naming the settled pose. */
  static Object settled(EmitterEntity emitter, double time) {
    if (emitter.isRail()) return RailHardwareRenderer.settled(emitter, time);
    // Mesh light can lag behind the moving front when a shader pack defers
    // terrain updates. A post's metal and light pipes must use the same frame.
    if (livePost(emitter)) return null;
    return FieldRenderClock.age(emitter, time) >= HardwareAssembly.duration(emitter) ? Boolean.TRUE : null;
  }

  /** True until the chunk mesh shows this emitter's settled hardware. */
  static boolean drawAll(EmitterEntity emitter, double time) {
    if (FieldRenderClock.preview(emitter)) return true;
    sync(emitter, time, true);
    // Keep the animated copy through the frame in which the last section submits its quads.
    return !(emitter.bakedHardware instanceof Mesh mesh) || mesh.completed >= frame;
  }

  /**
   * Hands a newly settled pose to the chunk mesh, or takes the mechanism back when it starts to
   * move. A visible change rebuilds nearby sections on the render thread so nothing blinks.
   */
  static void sync(EmitterEntity emitter, double time, boolean visible) {
    var level = emitter.getLevel();
    if (level == null || !level.isClientSide || FieldRenderClock.preview(emitter) || !supported.getAsBoolean()) return;
    var settled = settled(emitter, time);
    var previous = emitter.bakedHardware instanceof Mesh mesh ? mesh.pose : null;
    int finish = FieldVisuals.finish(emitter);
    if (Objects.equals(settled, previous)
        && (!(emitter.bakedHardware instanceof Mesh mesh) || mesh.finish == finish)) return;
    int height = emitter.isTower() ? TowerBlock.HEIGHT : emitter.isRail() ? 1 : 5;
    emitter.bakedHardware = settled == null ? null : new Mesh(settled, height, finish);
    for (int i = 0; i < height; i++) {
      var pos = emitter.getBlockPos().above(i);
      var state = level.getBlockState(pos);
      level.sendBlockUpdated(pos, state, state, visible ? 8 : 0);
    }
  }
}

package com.zerotheabsolute.fieldemitters;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public final class FieldImpacts {
  public static final int LIFETIME = 40;
  private static final int MAX_ACTIVE = 256;
  private static final double MERGE_DISTANCE_SQUARED = .35 * .35;
  private static final int POSITION_SCALE = 256;
  public record Wave(Vec3 position, long time, float strength) {
    public Wave(Vec3 position, long time) { this(position, time, 1); }
  }

  private static float strength(net.minecraft.world.entity.Entity entity) {
    if (entity == null) return 1;
    double area = entity.getBbWidth()*entity.getBbHeight();
    double speed = entity.getDeltaMovement().length();
    return (float)Math.min(1.7, .39 + .52*Math.sqrt(area) + Math.min(.91,speed*.79));
  }

  private FieldImpacts() {}

  static void add(net.minecraft.server.level.ServerLevel level, EmitterEntity emitter,
      List<ImpactSelection.Choice<Vec3>> positions, long now) {
    emitter.impact = positions.get(0).value();
    emitter.impactTime = now;
    emitter.impactWaves.removeIf(wave -> now - wave.time() >= LIFETIME);
    if (!emitter.controls.impactEffects) return;
    for (var choice : positions) {
      Vec3 position = choice.value();
      boolean duplicate = emitter.impactWaves.stream().anyMatch(
          wave -> wave.time() == now && wave.position().distanceToSqr(position) < MERGE_DISTANCE_SQUARED);
      if (!duplicate) emitter.impactWaves.add(new Wave(position, now, strength(level.getEntity(choice.id()))));
    }
    if (emitter.impactWaves.size() > MAX_ACTIVE)
      emitter.impactWaves.subList(0, emitter.impactWaves.size() - MAX_ACTIVE).clear();
    emitter.activityChanged = true;
  }

  static void save(EmitterEntity emitter, CompoundTag tag) {
    var origin = Vec3.atLowerCornerOf(emitter.getBlockPos());
    int[] packed = new int[emitter.impactWaves.size() * 4];
    byte[] energy = new byte[emitter.impactWaves.size()];
    int i = 0;
    for (var wave : emitter.impactWaves) {
      energy[i / 4] = (byte)Math.round(wave.strength()*128);
      var local = wave.position().subtract(origin);
      packed[i++] = (int) Math.round(local.x * POSITION_SCALE);
      packed[i++] = (int) Math.round(local.y * POSITION_SCALE);
      packed[i++] = (int) Math.round(local.z * POSITION_SCALE);
      packed[i++] = (int) (wave.time() - emitter.impactTime);
    }
    tag.putIntArray("ImpactWaves", packed);
    if (energy.length != 0) tag.putByteArray("ImpactEnergy", energy);
  }

  static void load(EmitterEntity emitter, CompoundTag tag) {
    emitter.impactWaves.clear();
    var origin = Vec3.atLowerCornerOf(emitter.getBlockPos());
    int[] packed = tag.getIntArray("ImpactWaves");
    byte[] energy = tag.getByteArray("ImpactEnergy");
    for (int i = 0; i + 3 < packed.length && i < MAX_ACTIVE * 4; i += 4) {
      var position = origin.add(packed[i] / (double) POSITION_SCALE,
          packed[i + 1] / (double) POSITION_SCALE, packed[i + 2] / (double) POSITION_SCALE);
      emitter.impactWaves.add(new Wave(position, emitter.impactTime + packed[i + 3],
          i/4 < energy.length ? (energy[i/4] & 255)/128f : 1));
    }
  }
}

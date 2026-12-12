package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.EmitterEntity;
import com.zerotheabsolute.fieldemitters.MechanicalSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** A bank of nearby motors sounds like a single drive at the nearest moving carriage. */
final class RailMotor extends AbstractTickableSoundInstance {
  private static final List<RailMotor> ACTIVE = new ArrayList<>();
  private final double started;
  private final Vec3 origin;
  private boolean fading;
  private int age;

  private RailMotor(Vec3 location, double started) {
    super(MechanicalSounds.RAIL_MOVE.get(), SoundSource.BLOCKS, RandomSource.create());
    this.started = started;
    origin = location;
    volume = .44f;
    position(location);
  }

  private void position(Vec3 location) {
    x = location.x;
    y = location.y;
    z = location.z;
  }

  static void clear() {
    ACTIVE.forEach(RailMotor::stop);
    ACTIVE.clear();
  }

  static void move(EmitterEntity emitter, double started) {
    var mc = Minecraft.getInstance();
    var listener = mc.gameRenderer.getMainCamera().getPosition();
    var location = MechanicalSounds.location(emitter);
    double distance = location.distanceToSqr(listener);
    if (distance >= 16 * 16) return;
    ACTIVE.removeIf(sound -> sound.isStopped() || Math.abs(started - sound.started) >= RailMotion.DURATION);
    for (var sound : ACTIVE) {
      if (sound.fading || location.distanceToSqr(sound.origin) > 12 * 12) continue;
      if (sound.started == started) {
        if (distance < listener.distanceToSqr(sound.x, sound.y, sound.z)) sound.position(location);
        return;
      }
      sound.fading = true;
    }
    var motor = new RailMotor(location, started);
    ACTIVE.add(motor);
    mc.getSoundManager().play(motor);
  }

  @Override public void tick() {
    if (fading) volume *= .25f;
    if (++age > RailMotion.DURATION || volume < .01f) stop();
  }
}

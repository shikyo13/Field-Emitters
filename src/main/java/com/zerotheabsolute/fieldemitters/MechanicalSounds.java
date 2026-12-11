package com.zerotheabsolute.fieldemitters;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import java.util.function.Supplier;

public final class MechanicalSounds {
  private static final java.util.List<SoundEvent> SOUNDS = new java.util.ArrayList<>();
  public static final Supplier<SoundEvent> RAIL = register("rail_assembly");
  public static final Supplier<SoundEvent> RAIL_MOVE = register("rail_adjust");
  public static final Supplier<SoundEvent> POST = register("post_assembly");
  public static final Supplier<SoundEvent> TOWER = register("tower_assembly");
  private MechanicalSounds() {}
  private static Supplier<SoundEvent> register(String name) {
    var sound = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(FieldEmitters.ID, name));
    SOUNDS.add(sound);
    return () -> sound;
  }
  public static void register() {
    for (var sound : SOUNDS)
      net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT, sound.getLocation(), sound);
  }
  public static void moved(EmitterEntity emitter) {
    var location = FieldSpace.at(emitter).world(net.minecraft.world.phys.Vec3.atCenterOf(emitter.getBlockPos()));
    emitter.getLevel().playLocalSound(location.x, location.y, location.z, RAIL_MOVE.get(), SoundSource.BLOCKS, .35f, 1f, false);
  }
  public static void placed(EmitterEntity emitter) {
    if (!(emitter.getLevel() instanceof ServerLevel level) || !emitter.controls.sounds) return;
    var sound = emitter.isRail() ? RAIL.get() : emitter.isTower() ? TOWER.get() : POST.get();
    level.playSound(null, emitter.getBlockPos(), sound, SoundSource.BLOCKS, .45f, 1f);
  }
}

package com.zerotheabsolute.fieldemitters;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

public final class MechanicalSounds {
  public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, FieldEmitters.ID);
  public static final Supplier<SoundEvent> RAIL = register("rail_assembly");
  public static final Supplier<SoundEvent> RAIL_MOVE = register("rail_adjust");
  public static final Supplier<SoundEvent> POST = register("post_assembly");
  public static final Supplier<SoundEvent> TOWER = register("tower_assembly");
  private MechanicalSounds() {}
  private static Supplier<SoundEvent> register(String name) {
    return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(FieldEmitters.ID, name)));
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

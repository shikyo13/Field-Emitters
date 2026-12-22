package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.EmitterEntity;
import com.zerotheabsolute.fieldemitters.FieldSpace;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.chunk.LevelChunk;
import java.util.List;

/** Registers long fields before their owning chunk section enters the camera view. */
@net.neoforged.fml.common.EventBusSubscriber(modid = com.zerotheabsolute.fieldemitters.FieldEmitters.ID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class FieldRenderTracking {
  private static final java.util.Set<EmitterEntity> TRACKED =
      java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
  private static final java.util.Set<EmitterEntity> DRAWN = new java.util.HashSet<>();
  private record Registration(LevelChunk chunk, List<net.minecraft.world.level.block.entity.BlockEntity> entities) {}
  private static final java.util.Map<Long, Registration> REGISTERED = new java.util.HashMap<>();
  private static net.minecraft.world.level.Level trackedLevel;

  // Deferred surfaces, effects and distance checks must all see the same camera.
  private static final java.util.IdentityHashMap<EmitterEntity, Vec3> CAMERAS =
      new java.util.IdentityHashMap<>();

  static Vec3 camera(EmitterEntity emitter) {
    if (!FieldSpace.supportsSubLevels()) return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    return CAMERAS.computeIfAbsent(emitter, e ->
        FieldSpace.renderLocal(e, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()));
  }

  private FieldRenderTracking() {}

  static void beginFrame(float partial) {
    DRAWN.clear();
    CAMERAS.clear();
    HardwareChunks.beginFrame();
    FieldWeather.begin();
    for (var emitter : TRACKED)
      if (current(emitter)) HardwareChunks.sync(emitter, FieldRenderClock.time(emitter, partial), true);
  }

  static void rendered(EmitterEntity emitter) {
    TRACKED.add(emitter);
    DRAWN.add(emitter);
  }

  /** Loaded emitters in this level, in a stable order. */
  static List<EmitterEntity> nearby(net.minecraft.world.level.Level level) {
    return TRACKED.stream().filter(e -> level != null && e.getLevel() == level && current(e))
        .sorted(java.util.Comparator.comparing(EmitterEntity::getBlockPos)).toList();
  }

  static boolean current(EmitterEntity emitter) {
    var level = Minecraft.getInstance().level;
    return level != null && !emitter.isRemoved() && emitter.getLevel() == level
        && level.getBlockEntity(emitter.getBlockPos()) == emitter;
  }

  /** Some chunk renderers discover off-screen entities only after meshing their section. */
  static void renderMissing(com.mojang.blaze3d.vertex.PoseStack pose, float partial,
      net.minecraft.world.phys.Vec3 camera, net.minecraft.client.renderer.culling.Frustum frustum) {
    var mc = Minecraft.getInstance();
    if (mc.level == null || com.zeromods.core.client.ShaderPackCompat.shadowPass()) return;
    var stale = TRACKED.stream().filter(e -> !current(e))
        .<net.minecraft.world.level.block.entity.BlockEntity>map(e -> e).toList();
    mc.levelRenderer.updateGlobalBlockEntities(stale, List.of());
    TRACKED.removeAll(stale);
    var dispatcher = mc.getBlockEntityRenderDispatcher();
    var buffers = mc.renderBuffers().bufferSource();
    for (var emitter : TRACKED) {
      if (DRAWN.contains(emitter) || !frustum.isVisible(emitter.renderBounds())) continue;
      var renderer = dispatcher.getRenderer(emitter);
      if (renderer == null || !renderer.shouldRender(emitter, camera)) continue;
      var pos = emitter.getBlockPos();
      pose.pushPose();
      pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
      dispatcher.render(emitter, partial, pose, buffers);
      pose.popPose();
    }
    buffers.endBatch();
  }

  @net.neoforged.bus.api.SubscribeEvent
  public static void load(net.neoforged.neoforge.event.level.ChunkEvent.Load event) {
    if (event.getLevel().isClientSide() && event.getChunk() instanceof LevelChunk chunk) loaded(chunk);
  }

  @net.neoforged.bus.api.SubscribeEvent
  public static void unload(net.neoforged.neoforge.event.level.ChunkEvent.Unload event) {
    if (event.getLevel().isClientSide() && event.getChunk() instanceof LevelChunk chunk) unloaded(chunk);
  }

  public static void loaded(LevelChunk chunk) {
    var mc = Minecraft.getInstance();
    if (trackedLevel != chunk.getLevel()) {
      TRACKED.clear(); DRAWN.clear(); REGISTERED.clear();
      RailHardwareRenderer.clear();
      trackedLevel = chunk.getLevel();
    }
    var entities = emitters(chunk);
    var previous = REGISTERED.put(chunk.getPos().toLong(), new Registration(chunk, entities));
    if (previous != null) {
      TRACKED.removeAll(previous.entities());
      DRAWN.removeAll(previous.entities());
    }
    for (var entity : entities) {
      var emitter = (EmitterEntity) entity;
      TRACKED.add(emitter);
      RailHardwareRenderer.updated(emitter);
      HardwareChunks.sync(emitter, FieldRenderClock.time(emitter, 0), false);
    }
    mc.levelRenderer.updateGlobalBlockEntities(previous == null ? List.of() : previous.entities(), entities);
  }

  public static void unloaded(LevelChunk chunk) {
    // The chunk's block-entity map may already be empty when the unload event arrives.
    var entities = new java.util.HashSet<net.minecraft.world.level.block.entity.BlockEntity>(emitters(chunk));
    var registration = REGISTERED.get(chunk.getPos().toLong());
    if (registration != null && registration.chunk() == chunk) {
      REGISTERED.remove(chunk.getPos().toLong());
      entities.addAll(registration.entities());
    }
    TRACKED.stream().filter(e -> e.getLevel() == chunk.getLevel()
        && net.minecraft.world.level.ChunkPos.asLong(e.getBlockPos()) == chunk.getPos().toLong())
        .forEach(entities::add);
    TRACKED.removeAll(entities); DRAWN.removeAll(entities);
    Minecraft.getInstance().levelRenderer.updateGlobalBlockEntities(entities, List.of());
  }

  private static List<net.minecraft.world.level.block.entity.BlockEntity> emitters(LevelChunk chunk) {
    return chunk.getBlockEntities().values().stream().filter(e -> e instanceof EmitterEntity).toList();
  }
}

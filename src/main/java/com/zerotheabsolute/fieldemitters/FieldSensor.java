package com.zerotheabsolute.fieldemitters;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;

/** A passage completes only after the entire entity clears the far side of the plane. */
public final class FieldSensor {
  /** Posts tick in no fixed order, so contact reported by the owning post stays valid this long. */
  private static final int RECEIVED_CONTACT_TICKS = 1;

  /** New detections refresh the active pulse without scheduling later output. */
  public static void pulse(EmitterEntity emitter, long now) {
    emitter.pulseUntil = now + emitter.controls.pulseTicks;
  }

  /**
   * The far post of a field when it owns no field of its own. One end owns each field, so without
   * this the other end would never count, light its lamp or show what crossed.
   */
  static EmitterEntity receiver(ServerLevel level, EmitterEntity owner, EmitterEntity.Link link) {
    return !link.rail()
            && level.hasChunkAt(link.target())
            && level.getBlockEntity(link.target()) instanceof EmitterEntity far
            && far.links.isEmpty()
        ? far
        : null;
  }

  static int count(EmitterEntity emitter, net.minecraft.world.entity.Entity entity) {
    return emitter.controls.countItems && entity instanceof ItemEntity item
        ? item.getItem().getCount()
        : 1;
  }

  static void record(
      EmitterEntity emitter,
      int count,
      net.minecraft.network.chat.Component detection,
      boolean pulse,
      long now) {
    emitter.crossings += count;
    emitter.lastDetection = detection;
    if (pulse) pulse(emitter, now);
    emitter.sync();
  }

  public static void tick(ServerLevel level, EmitterEntity e, long now) {
    int mode = e.controls.sensorMode;
    boolean present =
        e.isTower() && e.spherePresent
            || e.links.isEmpty() && now - e.receivedContact <= RECEIVED_CONTACT_TICKS;
    boolean monitoring = !e.isRail() || e.root.equals(e.getBlockPos());
    var detected = new java.util.HashSet<String>();
    if (e.powered && monitoring && mode != 0) {
      for (var origin : e.isRail() ? FieldNetwork.members(e) : java.util.List.of(e)) {
        if (origin.isRemoved() || !origin.powered) continue;
        var p = origin.getBlockPos();
        var space = FieldSpace.at(origin);
        for (var link : origin.links) {
          var settings = origin.settings(link);
          var receiver = receiver(level, origin, link);
          boolean contact = false;
          var area = link.box(p).inflate(3);
          for (var entity :
              level.getEntities(
                  (net.minecraft.world.entity.Entity) null,
                  area,
                  a ->
                      settings.detects(a, e.owner, link.movement(true), link.inward())
                          || settings.detects(a, e.owner, link.movement(false), link.inward()))) {
            var feet = space.local(entity.position());
            var localBox = space.local(entity.getBoundingBox());
            var position = link.normal() == Direction.Axis.Y ? localBox.getCenter() : feet;
            double u =
                (feet.x - p.getX() - .5) * link.dx()
                    + (feet.z - p.getZ() - .5) * link.dz()
                    + (feet.y - p.getY() - .5) * link.dy();
            int i = (int) Math.floor(u + .5);
            if (i < (link.rail() ? 0 : 1)
                || i > (link.rail() ? link.length() : link.length() - 1)
                || now - origin.transition < origin.formationTicks(link, i, position)) continue;
            if (!localBox.intersects(link.box(p))) {
              // Keep observations on both sides, but only within the projected tile's other axes.
              var box = localBox;
              var tile = link.box(p);
              if (link.normal() != Direction.Axis.X
                      && (box.maxX <= tile.minX || box.minX >= tile.maxX)
                  || link.normal() != Direction.Axis.Y
                      && (box.maxY <= tile.minY || box.minY >= tile.maxY)
                  || link.normal() != Direction.Axis.Z
                      && (box.maxZ <= tile.minZ || box.minZ >= tile.maxZ)) continue;
            }
            if (!link.rail()
                && (feet.y >= link.ground()[i] + 5
                    || feet.y + entity.getBbHeight() <= link.ground()[i])) continue;
            double normal = link.normalCoordinate(position) - link.normalCoordinate(link.origin(p));
            double margin =
                (link.normal() == Direction.Axis.Y ? entity.getBbHeight() : entity.getBbWidth()) / 2
                    + .1;
            int side = normal < -margin ? -1 : normal > margin ? 1 : 0;

            String key = link.target().asLong() + ":" + entity.getUUID();
            var old = e.passages.get(key);
            contact |=
                side == 0
                    && (old != null
                        ? settings.detects(entity, e.owner, link.movement(old.side() < 0), link.inward())
                        : settings.detects(entity, e.owner, link.movement(true), link.inward())
                            && settings.detects(entity, e.owner, link.movement(false), link.inward()));
            if (side == 0) {
              if (old != null)
                e.passages.put(key, new EmitterEntity.Passage(old.side(), old.position(), now));
              continue;
            }
            if (old != null && old.side() != side && now - old.time() <= 2) {
              var direction = link.movement(side > 0);
              // Reject shortcuts around an end or across a terrain discontinuity.
              double previousNormal =
                  link.normalCoordinate(old.position()) - link.normalCoordinate(link.origin(p));
              double fraction = -previousNormal / (normal - previousNormal);
              var intersection = old.position().lerp(position, fraction);
              double crossingU =
                  (intersection.x - p.getX() - .5) * link.dx()
                      + (intersection.z - p.getZ() - .5) * link.dz()
                      + (intersection.y - p.getY() - .5) * link.dy();
              int ci = (int) Math.floor(crossingU + .5);
              if (ci >= (link.rail() ? 0 : 1)
                  && ci <= (link.rail() ? link.length() : link.length() - 1)
                  && (link.rail()
                      ? link.crossIndex(p, intersection) >= 0 && link.crossIndex(p, intersection) < link.width()
                      : intersection.y < link.ground()[ci] + 5
                          && intersection.y + entity.getBbHeight() > link.ground()[ci])
                  && settings.detects(entity, e.owner, direction, link.inward())
                  && detected.add(
                      entity.getUUID()
                          + ":"
                          + link.normal()
                          + ":"
                          + link.normalCoordinate(link.origin(p))
                          + ":"
                          + direction)) {
                int count = count(e, entity);
                FieldAutomation.emit("crossing", e, entity, direction, count);
                var detection =
                    net.minecraft.network.chat.Component.translatable(
                        "message.fieldemitters.detection.crossing",
                        entity.getName(),
                        net.minecraft.network.chat.Component.translatable(
                            "direction.fieldemitters." + direction.getName()));
                record(e, count, detection, mode == 1, now);
                if (receiver != null) record(receiver, count, detection, mode == 1, now);
              }
            }
            e.passages.put(key, new EmitterEntity.Passage(side, position, now));
          }
          present |= contact;
          if (contact && receiver != null) receiver.receivedContact = now;
        }
      }
      e.passages
          .entrySet()
          .removeIf(a -> !a.getKey().startsWith("checkpoint:") && now - a.getValue().time() > 2);
    } else {
      e.passages.entrySet().removeIf(a -> !a.getKey().startsWith("checkpoint:"));
    }
    if (!e.powered || !monitoring || mode != 1) {
      e.pulseUntil = 0;
    }
    int signal = 0;
    if (e.powered && monitoring && mode == 2) signal = present ? 15 : 0;
    if (e.powered && monitoring && mode == 1 && now < e.pulseUntil) signal = 15;
    if (signal != e.outputSignal) {
      e.outputSignal = signal;
      level.updateNeighborsAt(e.getBlockPos(), e.getBlockState().getBlock());
      e.sync();
    }
  }
}

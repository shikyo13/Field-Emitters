package com.zerotheabsolute.fieldemitters;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;


/**
 * Server-side inventory transfers preserve components and remove only successfully transferred
 * items.
 */
public final class FieldCheckpoint {
  private static final int CONTACT_GAP_TICKS = 4;
  private static final int PICKUP_DELAY_TICKS = 40;

  public static boolean hasContraband(Player p, CheckpointSettings s) {
    for (int i = 0; i < p.getInventory().getContainerSize(); i++)
      if (s.matches(p.getInventory().getItem(i))) return true;
    return false;
  }

  public static boolean blocks(
      EmitterEntity e,
      ControlSettings settings,
      net.minecraft.world.entity.Entity entity,
      Direction movement) {
    return blocks(e, settings, entity, movement, null);
  }

  public static boolean blocks(
      EmitterEntity e,
      ControlSettings settings,
      net.minecraft.world.entity.Entity entity,
      Direction movement,
      Direction inward) {
    if (!(entity instanceof Player p)) return false;
    var s = settings.checkpoint;
    if (!s.applies(p, e.owner, movement, inward) || !hasContraband(p, s)) return false;
    // Storage checkpoints hold the player until every selected item has been transferred.
    return s.deny || s.confiscate == 2 && !s.dropOverflow;
  }

  public static void process(
      ServerLevel level,
      EmitterEntity e,
      ControlSettings settings,
      EmitterEntity.Link link,
      Player player,
      Direction movement,
      Vec3 entry,
      long now) {
    var s = settings.checkpoint;
    if (!s.applies(player, e.owner, movement) || !hasContraband(player, s)) return;
    // Stacked rails share one output and one contact record at their root.
    var output =
        e.isRail() && level.getBlockEntity(e.root) instanceof EmitterEntity root ? root : e;
    String key = "checkpoint:" + player.getUUID();
    var old = output.passages.get(key);
    boolean fresh = old == null || now - old.time() > CONTACT_GAP_TICKS;
    output.passages.put(key, new EmitterEntity.Passage(0, entry, now));
    if (fresh && s.detect) {
      FieldAutomation.emit("contraband", output, player, movement, 1);
      var detection =
          net.minecraft.network.chat.Component.translatable(
              "message.fieldemitters.detection.contraband", player.getName());
      FieldSensor.record(output, 1, detection, true, now);
      var receiver = link == null ? null : FieldSensor.receiver(level, e, link);
      if (receiver != null) FieldSensor.record(receiver, 1, detection, true, now);
    }
    if (s.confiscate == 0) return;
    Storage<ItemVariant> storage = null;
    if (s.confiscate == 2) {
      storage = storage(level, e.getBlockPos(), s.storageFace);
      // Players see one gate with two posts, so storage beside either post works.
      if (storage == null && link != null && !link.rail())
        storage = storage(level, link.target(), s.storageFace);
    }
    boolean changed = false;
    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
      var stack = player.getInventory().getItem(i);
      if (!s.matches(stack)) continue;
      if (storage != null) {
        int moved;
        try (var transaction = Transaction.openOuter()) {
          moved = (int) storage.insert(ItemVariant.of(stack), stack.getCount(), transaction);
          transaction.commit();
        }
        if (moved > 0) {
          stack.shrink(moved);
          changed = true;
        }
      }
      if (!stack.isEmpty() && (s.confiscate == 1 || s.dropOverflow)) {
        var drop = new ItemEntity(level, entry.x, entry.y, entry.z, stack.copy());
        drop.setPickUpDelay(PICKUP_DELAY_TICKS);
        drop.setDeltaMovement(Vec3.ZERO);
        if (level.addFreshEntity(drop)) {
          stack.setCount(0);
          changed = true;
        }
      }
    }
    if (changed) {
      player.getInventory().setChanged();
      player.containerMenu.broadcastChanges();
    }
  }

  private static Storage<ItemVariant> storage(ServerLevel level, BlockPos post, Direction face) {
    var at = post.relative(face);
    return level.hasChunkAt(at) ? ItemStorage.SIDED.find(level, at, face.getOpposite()) : null;
  }

  public static void tick(ServerLevel level, EmitterEntity e, long now) {
    if (!e.powered) return;
    var space = FieldSpace.at(e);
    for (var link : e.links) {
      var settings = e.settings(link);
      if (!settings.checkpoint.enabled) continue;
      var p = e.getBlockPos();
      for (var player :
          level.getEntitiesOfClass(Player.class, link.box(p).inflate(.8), a -> !a.isSpectator())) {
        var box = space.local(player.getBoundingBox());
        var center = box.getCenter();
        double u =
            (center.x - p.getX() - .5) * link.dx()
                + (center.z - p.getZ() - .5) * link.dz()
                + (center.y - p.getY() - .5) * link.dy();
        int i = (int) Math.floor(u + .5);
        if (i < (link.rail() ? 0 : 1)
            || i > (link.rail() ? link.length() : link.length() - 1)
            || now - e.transition < e.formationTicks(link, i, center)) continue;
        int cross = link.rail() ? link.crossIndex(p, center) : 0;
        if (cross < 0 || cross >= link.width()) continue;
        var cell = link.cell(p, i, cross);
        if (!link.rail() && (box.minY >= cell.getY() + 5 || box.maxY <= cell.getY())) continue;
        double side = link.normalCoordinate(center) - link.normalCoordinate(link.origin(p));
        double reach =
            (link.normal() == Direction.Axis.Y ? player.getBbHeight() : player.getBbWidth()) * .5
                + .3;
        if (Math.abs(side) > reach) continue;
        var previous =
            space.local(
                player
                    .getBoundingBox()
                    .getCenter()
                    .add(
                        player.xo - player.getX(),
                        player.yo - player.getY(),
                        player.zo - player.getZ()));
        double previousSide =
            link.normalCoordinate(previous) - link.normalCoordinate(link.origin(p));
        Direction movement =
            link.movement((Math.abs(previousSide) > .001 ? previousSide : side) < 0);
        var away = Vec3.atLowerCornerOf(movement.getOpposite().getNormal());
        var entry = space.world(space.local(player.position()).add(away.scale(reach + .5)));
        process(level, e, settings, link, player, movement, entry, now);
      }
    }
    e.passages
        .entrySet()
        .removeIf(a -> a.getKey().startsWith("checkpoint:") && now - a.getValue().time() > 20);
  }
}

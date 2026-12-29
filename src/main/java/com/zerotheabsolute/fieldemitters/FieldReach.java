package com.zerotheabsolute.fieldemitters;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

/** Server-side reach checks use the same formed shapes and passage rules as walking. */
public final class FieldReach {
  private FieldReach() {}

  public static boolean blocked(ServerPlayer player, Vec3 target) {
    if (player.isSpectator() || !FieldConfig.PROTECT_REACH.get()) return false;
    var level = player.level();
    var eye = player.getEyePosition();
    // A client packet can contain an arbitrary position before vanilla validates reach.
    // Never load chunks or walk an unbounded segment on its behalf.
    double distance = eye.distanceToSqr(target);
    if (!Double.isFinite(distance)) return true;
    if (distance > 256 * 256) return false;
    boolean hit = BlockGetter.traverseBlocks(eye, target, player, (p, pos) -> {
      if (!level.hasChunkAt(pos)) return null;
      var block = level.getBlockEntity(pos);
      if (block instanceof FieldCell cell && level.hasChunkAt(cell.source)
          && level.getBlockEntity(cell.source) instanceof EmitterEntity source
          && crosses(source, p, pos, eye, target)) return Boolean.TRUE;
      if (block instanceof EmitterEntity rail && rail.isRail()) {
        if (crosses(rail, p, pos, eye, target)) return Boolean.TRUE;
        for (var other : FieldNetwork.members(rail))
          if (other != rail && crosses(other, p, pos, eye, target)) return Boolean.TRUE;
      }
      return null;
    }, ignored -> Boolean.FALSE);
    return hit || FieldGaps.blocksReach(player, eye, target);
  }

  static boolean crosses(EmitterEntity emitter, ServerPlayer player, BlockPos pos, Vec3 from, Vec3 to) {
    if (!emitter.powered || emitter.isRemoved()) return false;
    var shape = FieldBlock.collision(emitter, player, pos, player.getBoundingBox().getCenter());
    return !shape.isEmpty() && shape.clip(from, to, pos) != null;
  }
}

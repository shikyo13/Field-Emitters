package com.zerotheabsolute.fieldemitters;

import java.util.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

/** A bundle is applied in one client task, so a render frame cannot split a group edit. */
final class FieldGroupUpdates {
  private static final int MAX_BUNDLE_PACKETS = 4096;

  private FieldGroupUpdates() {}

  static void send(List<EmitterEntity> members) {
    if (members.isEmpty() || !(members.getFirst().getLevel() instanceof ServerLevel level)) return;
    Map<ServerPlayer, List<Packet<? super ClientGamePacketListener>>> packets = new HashMap<>();
    for (var e : members) {
      var update = e.getUpdatePacket();
      for (var player : level.getChunkSource().chunkMap.getPlayers(new ChunkPos(e.getBlockPos()), false))
        packets.computeIfAbsent(player, p -> new ArrayList<>()).add(update);
    }
    packets.forEach((player, updates) -> {
      for (int start = 0; start < updates.size(); start += MAX_BUNDLE_PACKETS)
        player.connection.send(new ClientboundBundlePacket(
            updates.subList(start, Math.min(updates.size(), start + MAX_BUNDLE_PACKETS))));
    });
  }
}

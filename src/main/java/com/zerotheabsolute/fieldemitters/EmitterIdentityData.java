package com.zerotheabsolute.fieldemitters;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Last known emitter identity at each position of one dimension. A network property is capped at
 * 4096 characters, so the list cannot live there. A position belongs to one network at a time, so
 * the map needs no network key and splits or merges have nothing to copy.
 */
final class EmitterIdentityData extends SavedData {
  private final Map<BlockPos, UUID> identities = new HashMap<>();

  static EmitterIdentityData get(ServerLevel level) {
    return level.getDataStorage().computeIfAbsent(
        new SavedData.Factory<>(EmitterIdentityData::new, EmitterIdentityData::load, null),
        "fieldemitters_emitter_ids");
  }

  UUID get(BlockPos position) {
    return identities.get(position);
  }

  void put(BlockPos position, UUID identity) {
    if (!identity.equals(identities.put(position.immutable(), identity))) setDirty();
  }

  /** Only safe once every network has been written. */
  void retain(Set<BlockPos> positions) {
    if (identities.keySet().retainAll(positions)) setDirty();
  }

  private static EmitterIdentityData load(CompoundTag tag, HolderLookup.Provider registries) {
    var data = new EmitterIdentityData();
    var positions = tag.getLongArray("Positions");
    var ids = tag.getLongArray("Ids");
    for (int i = 0; i < positions.length && 2 * i + 1 < ids.length; i++)
      data.identities.put(BlockPos.of(positions[i]), new UUID(ids[2 * i], ids[2 * i + 1]));
    return data;
  }

  @Override
  public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
    var positions = new long[identities.size()];
    var ids = new long[identities.size() * 2];
    int i = 0;
    for (var entry : identities.entrySet()) {
      positions[i] = entry.getKey().asLong();
      ids[2 * i] = entry.getValue().getMostSignificantBits();
      ids[2 * i + 1] = entry.getValue().getLeastSignificantBits();
      i++;
    }
    tag.putLongArray("Positions", positions);
    tag.putLongArray("Ids", ids);
    return tag;
  }
}

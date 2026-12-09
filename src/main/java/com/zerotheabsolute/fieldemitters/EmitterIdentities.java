package com.zerotheabsolute.fieldemitters;

import com.zeromods.core.network.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;

/** Positions can be reused or moved by assembly mods; an emitter's identity cannot. */
final class EmitterIdentities {
  private static final String KEY = "fieldemitters:emitter_ids";
  private static final String EMPTY = "{Members:[]}";
  private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

  private EmitterIdentities() {}

  private record Node(EmitterEntity emitter) implements NodeIdentities.Node<BlockPos> {
    public BlockPos position() { return emitter.getBlockPos(); }
    public UUID identity() { return emitter.emitterId; }
    public void identity(UUID replacement) { emitter.emitterId = replacement; emitter.setChanged(); }
    public UUID owner() { return emitter.owner; }
    public boolean replacement() { return emitter.adoptPending; }
  }

  private static NodeIdentities.Store<BlockPos> store(EmitterIdentityData data) {
    return new NodeIdentities.Store<>() {
      public Map<BlockPos, UUID> read(ManagedNetwork<BlockPos> network) {
        return EmitterIdentities.read(data, network);
      }
      public void write(ManagedNetwork<BlockPos> network, Map<BlockPos, UUID> ids) {
        ids.forEach(data::put);
      }
    };
  }

  static void reconcile(ServerLevel level, NetworkDirectory<BlockPos> directory, List<EmitterEntity> loaded) {
    var data = EmitterIdentityData.get(level);
    NodeIdentities.reconcile(directory, loaded.stream().map(Node::new).toList(), store(data));
  }

  static void remember(ServerLevel level, NetworkDirectory<BlockPos> directory, List<EmitterEntity> loaded) {
    var data = EmitterIdentityData.get(level);
    for (var emitter : loaded) {
      if (emitter.managedNetwork == null) continue;
      var position = emitter.getBlockPos();
      if (!emitter.emitterId.equals(data.get(position))) emitter.setChanged();
      data.put(position, emitter.emitterId);
    }
    var members = new HashSet<BlockPos>();
    directory.snapshot().forEach(network -> members.addAll(network.nodes()));
    data.retain(members);
  }

  private static Map<BlockPos, UUID> read(EmitterIdentityData data, ManagedNetwork<BlockPos> network) {
    migrate(data, network);
    var ids = new HashMap<BlockPos, UUID>();
    for (var position : network.nodes()) {
      var id = data.get(position);
      if (id != null) ids.put(position, id);
    }
    return ids;
  }

  /**
   * Moves the text list of 1.4.0 and earlier into the saved data. The text is emptied afterwards,
   * so one with members was written by an older version since and is newer than the saved data.
   */
  private static void migrate(EmitterIdentityData data, ManagedNetwork<BlockPos> network) {
    network.property(KEY).filter(value -> !value.equals(EMPTY)).ifPresent(value -> {
      try {
        var entries = TagParser.parseTag(value).getList("Members", Tag.TAG_COMPOUND);
        var nodes = network.nodes();
        for (var tag : entries) {
          var entry = (CompoundTag) tag;
          var position = BlockPos.of(entry.getLong("Position"));
          if (entry.hasUUID("Id") && nodes.contains(position)) data.put(position, entry.getUUID("Id"));
        }
        network.property(KEY, EMPTY);
      } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
        LOGGER.warn("Cannot read emitter identities for field network {}", network.id(), ex);
      }
    });
  }
}

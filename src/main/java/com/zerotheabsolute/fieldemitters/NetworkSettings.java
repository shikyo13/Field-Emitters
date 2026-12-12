package com.zerotheabsolute.fieldemitters;

import com.zeromods.core.network.ManagedNetwork;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;

/** Saved group settings survive unloaded members; block copies are used by rendering and collision. */
final class NetworkSettings {
  /** 1.4.0 and earlier kept the settings here as text; now emptied to RETIRED once moved. */
  private static final String KEY = "fieldemitters:settings";
  /** The key of the settings in {@link NetworkSettingsData}. */
  private static final String REF = "fieldemitters:settings_ref";
  private static final String RETIRED = "{}";
  private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

  private NetworkSettings() {}

  static CompoundTag snapshot(EmitterEntity e) {
    var tag = new CompoundTag();
    tag.put("Controls", e.controls.save());
    tag.putInt("Color", e.color);
    tag.putString("Preset", e.presetId);
    tag.putBoolean("PresetLocked", e.presetLocked);
    tag.putBoolean("Enabled", e.enabled);
    tag.putLong("Revision", e.settingsRevision);
    tag.putLong("Origin", e.getBlockPos().asLong());
    return tag;
  }

  static Map<BlockPos, CompoundTag> saved(ServerLevel level, List<ManagedNetwork.Snapshot<BlockPos>> networks) {
    var store = NetworkSettingsData.get(level);
    var result = new HashMap<BlockPos, CompoundTag>();
    for (var network : networks) {
      var ref = network.properties().get(REF);
      var tag = ref == null ? null : store.get(ref);
      // Text left by an older version is newer than the stored copy if its revision is higher.
      var legacy = legacy(network);
      if (legacy != null) tag = tag == null ? legacy : newer(tag, legacy);
      if (tag == null || !tag.contains("Controls", Tag.TAG_COMPOUND)) continue;
      // Copies saved by earlier versions lack newer settings. Normalise them, or they never
      // equal a member's settings and are re-applied on every rebuild.
      tag.put("Controls", ControlSettings.load(tag.getCompound("Controls")).save());
      for (var pos : network.nodes()) result.put(pos, tag);
    }
    return result;
  }

  private static CompoundTag legacy(ManagedNetwork.Snapshot<BlockPos> network) {
    var value = network.properties().get(KEY);
    if (value == null || value.equals(RETIRED)) return null;
    try {
      var tag = TagParser.parseTag(value);
      return tag.contains("Controls", Tag.TAG_COMPOUND) ? tag : null;
    } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
      LOGGER.warn("Cannot read settings for field network {}", network.id(), ex);
      return null;
    }
  }

  static void reconcile(ServerLevel level, List<EmitterEntity> loaded, Map<BlockPos, CompoundTag> saved) {
    var groups = new HashMap<ManagedNetwork<BlockPos>, List<EmitterEntity>>();
    for (var e : loaded)
      if (e.managedNetwork != null)
        groups.computeIfAbsent(e.managedNetwork, key -> new ArrayList<>()).add(e);
    for (var entry : groups.entrySet()) {
      var members = entry.getValue();
      int planes = RailGeometry.planeMask(members);
      for (var member : members) member.railPlanes = planes;
      if (members.size() == 1 && members.get(0).adoptPending
          && !saved.containsKey(members.get(0).getBlockPos())) continue;
      // Legacy saves have no revision. Prefer an established member, then placement order.
      var template = members.stream().min(Comparator
          .comparing((EmitterEntity e) -> e.adoptPending)
          .thenComparingLong(e -> e.placedAt)
          .thenComparingLong(e -> e.getBlockPos().asLong())).orElseThrow();
      var chosen = snapshot(template);
      for (var e : members) {
        var prior = saved.get(e.getBlockPos());
        if (prior != null && (prior.getLong("Revision") >= chosen.getLong("Revision")))
          chosen = newer(chosen, prior);
        if (!e.adoptPending && e.settingsRevision > chosen.getLong("Revision"))
          chosen = snapshot(e);
      }
      chosen = chosen.copy();
      if (chosen.getLong("Revision") == 0) chosen.putLong("Revision", 1);
      if (constrain(chosen, planes)) chosen.putLong("Revision", chosen.getLong("Revision") + 1);
      store(level, entry.getKey(), chosen);
      boolean changed = false;
      for (var e : members) changed |= apply(e, chosen);
      if (changed) FieldGroupUpdates.send(members);
    }
  }

  private static void store(ServerLevel level, ManagedNetwork<BlockPos> network, CompoundTag tag) {
    network.property(REF, NetworkSettingsData.get(level).put(tag));
    if (network.property(KEY).filter(value -> !value.equals(RETIRED)).isPresent())
      network.property(KEY, RETIRED);
  }

  /** Drops stored settings that no network refers to any more. */
  static void collect(ServerLevel level, List<ManagedNetwork.Snapshot<BlockPos>> networks) {
    var used = new HashSet<String>();
    for (var network : networks) {
      var ref = network.properties().get(REF);
      if (ref != null) used.add(ref);
    }
    NetworkSettingsData.get(level).retain(used);
  }

  private static CompoundTag newer(CompoundTag a, CompoundTag b) {
    int revision = Long.compare(a.getLong("Revision"), b.getLong("Revision"));
    if (revision != 0) return revision > 0 ? a : b;
    return a.getLong("Origin") <= b.getLong("Origin") ? a : b;
  }

  private static boolean constrain(CompoundTag tag, int planes) {
    var settings = ControlSettings.load(tag.getCompound("Controls"));
    if (!RailGeometry.constrain(settings, planes)) return false;
    tag.put("Controls", settings.save());
    return true;
  }

  private static boolean apply(EmitterEntity e, CompoundTag tag) {
    boolean changed = !e.presetId.equals(tag.getString("Preset")) || e.presetLocked != tag.getBoolean("PresetLocked") || e.adoptPending || e.settingsRevision != tag.getLong("Revision")
        || e.color != tag.getInt("Color") || e.enabled != tag.getBoolean("Enabled")
        || !e.controls.save().equals(tag.getCompound("Controls"));
    if (!changed) return false;
    e.presetId = tag.getString("Preset");
    e.presetLocked = tag.getBoolean("PresetLocked");
    if (e.presetLocked) e.overrides.clear();
    e.adoptPending = false;
    e.settingsRevision = tag.getLong("Revision");
    e.controls = ControlSettings.load(tag.getCompound("Controls")).foldLegacyWrites();
    e.color = tag.getInt("Color");
    FieldNetwork.setEnabled(e, tag.getBoolean("Enabled"));
    e.mask = e.controls.barrier.groups;
    e.passages.clear();
    e.getLevel().updateNeighborsAt(e.getBlockPos(), e.getBlockState().getBlock());
    e.sync();
    return true;
  }

  /** Called after an authorized edit; update the durable copy before another chunk can load. */
  static void edited(ServerLevel level, EmitterEntity seed) {
    var parts = FieldNetwork.configurable(seed);
    long revision = Math.max(level.getGameTime(),
        parts.stream().mapToLong(e -> e.settingsRevision).max().orElse(0) + 1);
    seed.settingsRevision = revision;
    var tag = snapshot(seed);
    int planes = RailGeometry.planeMask(parts);
    constrain(tag, planes);
    for (var e : parts) e.railPlanes = planes;
    if (seed.managedNetwork != null) store(level, seed.managedNetwork, tag);
    for (var e : parts) apply(e, tag);
    seed.sync();
    FieldGroupUpdates.send(parts);
    ManagedFields.dirty(level);
  }
}

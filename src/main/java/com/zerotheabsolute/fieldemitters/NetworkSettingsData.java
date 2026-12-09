package com.zerotheabsolute.fieldemitters;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Shared network settings of one dimension, keyed by a hash of their content. A network property
 * is capped at 4096 characters, so the network keeps only the key. Core copies properties when a
 * network splits, so both halves keep the same settings, as they did when the text was copied.
 */
final class NetworkSettingsData extends SavedData {
  private final Map<String, CompoundTag> settings = new HashMap<>();

  static NetworkSettingsData get(ServerLevel level) {
    return level.getDataStorage().computeIfAbsent(
        new SavedData.Factory<>(NetworkSettingsData::new, NetworkSettingsData::load, null),
        "fieldemitters_network_settings");
  }

  CompoundTag get(String key) {
    var tag = settings.get(key);
    return tag == null ? null : tag.copy();
  }

  /** Stores a copy and returns its key. Equal settings share one entry and one key. */
  String put(CompoundTag tag) {
    var key = key(tag);
    if (!settings.containsKey(key)) { settings.put(key, tag.copy()); setDirty(); }
    return key;
  }

  void retain(Set<String> keys) {
    if (settings.keySet().retainAll(keys)) setDirty();
  }

  private static String key(CompoundTag tag) {
    try {
      var digest = MessageDigest.getInstance("SHA-256").digest(tag.toString().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static NetworkSettingsData load(CompoundTag tag, HolderLookup.Provider registries) {
    var data = new NetworkSettingsData();
    for (var entry : tag.getList("Settings", Tag.TAG_COMPOUND)) {
      var compound = (CompoundTag) entry;
      data.settings.put(compound.getString("Key"), compound.getCompound("Value"));
    }
    return data;
  }

  @Override
  public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
    var list = new ListTag();
    settings.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
      var compound = new CompoundTag();
      compound.putString("Key", entry.getKey());
      compound.put("Value", entry.getValue());
      list.add(compound);
    });
    tag.put("Settings", list);
    return tag;
  }
}

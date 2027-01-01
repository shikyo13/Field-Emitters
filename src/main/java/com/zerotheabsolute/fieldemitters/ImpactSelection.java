package com.zerotheabsolute.fieldemitters;

import java.util.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;

/** Batches contacts in age order so overload cannot starve later entities. */
final class ImpactSelection<T> {
  static final int EFFECT_INTERVAL = 8;
  private static final int CONTACT_INTERVAL = 25;
  private static final int MAX_BATCH = 128;
  record Choice<T>(UUID id, T value, boolean sustained) {}
  private final Map<UUID, Long> history;
  private final Map<UUID, T> present = new LinkedHashMap<>();
  private final long now;

  ImpactSelection(Map<UUID, Long> history, long now) {
    this.history = history;
    this.now = now;
  }

  void consider(Entity entity, T candidate) {
    var id = entity.getUUID();
    // Retain an embedded arrow until it leaves, without treating it as sustained pressure.
    present.putIfAbsent(id, entity instanceof AbstractArrow && history.containsKey(id) ? null : candidate);
  }

  List<Choice<T>> finish() {
    history.keySet().retainAll(present.keySet());
    var eligible = new ArrayList<UUID>();
    for (var id : present.keySet())
      if (present.get(id) != null && (!history.containsKey(id) || now - history.get(id) >= CONTACT_INTERVAL))
        eligible.add(id);
    eligible.sort(Comparator.comparingLong(id -> history.getOrDefault(id, Long.MIN_VALUE)));
    var result = new ArrayList<Choice<T>>();
    for (var id : eligible) {
      if (result.size() == MAX_BATCH) break;
      result.add(new Choice<>(id, present.get(id), history.containsKey(id)));
      history.put(id, now);
    }
    return result;
  }
}

package com.zerotheabsolute.fieldemitters;

import com.zeromods.core.animation.PlanarProjection;
import java.util.*;

/** One formation clock for a connected set of rails, including interrupted transitions. */
public final class RailActivation {
  private static final float FADE_TICKS = 40;

  private RailActivation() {}

  public static float progress(EmitterEntity e, double now) {
    float duration = e.railFormationTicks > 0 ? e.railFormationTicks : duration(e);
    float from = e.railFormationTicks > 0 ? e.railTransitionFrom : e.powered ? 0 : 1;
    return progress(from, e.powered, Math.max(0, now - e.transition), duration);
  }

  public static float progress(float from, boolean on, double age, float duration) {
    from = net.minecraft.util.Mth.clamp(from, 0, 1);
    if (on) return (float)net.minecraft.util.Mth.clamp(from + Math.max(0, age) / Math.max(1, duration), 0, 1);
    return from == 0 ? 0 : from * FieldShutdown.remaining((float)(Math.max(0, age) / from));
  }

  private static float duration(EmitterEntity e) {
    if (PlanarProjection.selected(e.controls.formation)) return PlanarProjection.DURATION_TICKS;
    if (e.controls.formation != 0) return FADE_TICKS;
    return e.links.stream().filter(EmitterEntity.Link::rail)
        .map(link -> RailFormation.duration(link.length(), link.width()))
        .max(Float::compare).orElse(1f);
  }

  /** Joining an active group inherits its progress instead of starting a late strip. */
  static Set<EmitterEntity> update(List<EmitterEntity> network, boolean on, long now) {
    var rails = network.stream().filter(e -> e.isRail() && (!on || e.enabled) && HardwareAssembly.ready(e)).toList();
    if (rails.isEmpty()) return Set.of();
    var order = Comparator.comparingLong((EmitterEntity e) -> e.transition)
        .thenComparingLong(e -> e.getBlockPos().asLong());
    var source = rails.stream().filter(e -> e.powered).min(order)
        .orElseGet(() -> rails.stream().min(order).orElseThrow());
    float duration = rails.stream().map(RailActivation::duration).max(Float::compare).orElse(1f);
    long transition = source.transition;
    float from = source.railTransitionFrom;
    if (source.powered != on || source.railFormationTicks != duration) {
      from = progress(source, now);
      transition = now;
    }
    var changed = new HashSet<EmitterEntity>();
    for (var e : network) {
      if (!e.isRail()) continue;
      if (e.transition != transition || e.railTransitionFrom != from || e.railFormationTicks != duration) {
        e.transition = transition;
        e.railTransitionFrom = from;
        e.railFormationTicks = duration;
        changed.add(e);
      }
    }
    return changed;
  }

  public static int arrivalTicks(EmitterEntity e, EmitterEntity.Link link, int along, int across) {
    float arrival = e.controls.formation != 0 ? ProjectionArrival.at(e.controls.formation, link, along, across)
        : RailFormation.symmetric(e, link) ? RailFormation.arrival(link.length(), link.width(), along, across)
        : net.minecraft.util.Mth.clamp((along - RailFormation.START) / (RailFormation.end(link.length()) - RailFormation.START), 0, 1);
    float duration = e.railFormationTicks > 0 ? e.railFormationTicks : duration(e);
    float from = e.railFormationTicks > 0 ? e.railTransitionFrom : 0;
    return (int)Math.ceil(Math.max(0, arrival - from) * duration);
  }
}

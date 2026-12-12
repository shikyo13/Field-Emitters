package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.EmitterEntity;
import java.util.IdentityHashMap;
import java.util.Map;

/** Detached previews use their lesson clock without changing the world's clock. */
final class FieldRenderClock {
  private static final Map<EmitterEntity, Float> PREVIEWS = new IdentityHashMap<>();
  static int previewDetail = 3, previewWeather = 372;
  private FieldRenderClock() {}

  static double time(EmitterEntity emitter, float partial) {
    Float preview = PREVIEWS.get(emitter);
    return preview != null ? preview : (double) emitter.getLevel().getGameTime() + partial;
  }

  /** Limit the phase of repeating patterns passed to float-based drawing routines. */
  static float phase(EmitterEntity emitter, float partial) {
    return (float) (time(emitter, partial) % 360000);
  }

  static boolean preview(EmitterEntity emitter) { return PREVIEWS.containsKey(emitter); }

  static void preview(EmitterEntity emitter, float ticks, Runnable draw) {
    var previous = new IdentityHashMap<EmitterEntity, Float>();
    previous.put(emitter, PREVIEWS.get(emitter));
    if (emitter.network != null)
      for (var member : emitter.network) previous.putIfAbsent(member, PREVIEWS.get(member));
    for (var member : previous.keySet()) PREVIEWS.put(member, ticks);
    try { draw.run(); }
    finally {
      for (var entry : previous.entrySet()) {
        if (entry.getValue() == null) PREVIEWS.remove(entry.getKey());
        else PREVIEWS.put(entry.getKey(), entry.getValue());
      }
    }
  }
}

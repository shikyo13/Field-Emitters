package com.zerotheabsolute.fieldemitters;

import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Placement and formation use the duration exported with each hardware mechanism. */
public final class HardwareAssembly {
  public record Clip(int fps, int lastFrame, int placementTicks) {}
  private static final Map<String, Clip> CLIPS = load();
  private HardwareAssembly() {}

  private static Map<String, Clip> load() {
    try (var stream = HardwareAssembly.class.getResourceAsStream("/assets/fieldemitters/mechanisms/timing.json")) {
      if (stream == null) throw new IOException("Missing mechanism timings");
      var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
      var result = new HashMap<String, Clip>();
      for (var entry : json.entrySet()) {
        var value = entry.getValue().getAsJsonObject();
        result.put(entry.getKey(), new Clip(value.get("fps").getAsInt(), value.get("lastFrame").getAsInt(), value.get("placementTicks").getAsInt()));
      }
      return Map.copyOf(result);
    } catch (IOException ex) { throw new UncheckedIOException(ex); }
  }

  public static String model(EmitterEntity emitter) { return model(emitter.getBlockState().getBlock()); }
  public static String model(net.minecraft.world.level.block.Block block) {
    return block instanceof CornerRailBlock ? "corner-field-rail" : block instanceof RailBlock ? "field-rail"
        : block instanceof TowerBlock ? "dome-emitter" : "field-emitter";
  }
  public static int duration(String model) { return CLIPS.get(model).placementTicks(); }
  public static int duration(EmitterEntity emitter) { return duration(model(emitter)); }
  public static double age(EmitterEntity emitter, double now) {
    if (emitter.preassembled || emitter.placedAt == Long.MAX_VALUE || emitter.placedAt > now)
      return duration(emitter);
    return Math.max(0, now - emitter.placedAt);
  }
  /** A new client block can precede its first data packet or be a tick behind the server. */
  public static double visibleAge(EmitterEntity emitter, double now) {
    if (emitter.preassembled || emitter.placementReceived && emitter.placedAt == Long.MAX_VALUE)
      return duration(emitter);
    return Math.max(0, now - emitter.placedAt);
  }

  public static boolean ready(EmitterEntity emitter) {
    return age(emitter, emitter.getLevel().getGameTime()) >= duration(emitter);
  }
}

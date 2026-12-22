package com.zerotheabsolute.fieldemitters;

import com.zeromods.core.animation.PlanarProjection;
import com.zeromods.core.animation.SphereFormation;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Finds when a projected field turns solid: each block does so as the picture reaches it. */
final class ProjectionArrival {
  /** Share of a block that the picture covers when the block starts to act on the world. */
  private static final float SOLID_COVERAGE = .5f;
  /** Progress used by formations that appear everywhere at once instead of travelling. */
  private static final float EVEN_ARRIVAL = .5f;
  /** Offsets from the middle of a block where its coverage is sampled. */
  private static final float[] SAMPLES = {-.25f, .25f};
  /** Halvings of the full duration, fine enough to land on a single tick. */
  private static final int SEARCH_STEPS = 8;
  /** Height of the projection source above the foot of a post, matching the drawn field. */
  private static final float POST_TOP = 4.93f, POST_SOURCE = POST_TOP - .25f;

  private record Panel(int formation, int length, int width, boolean rail, boolean horizontal) {}

  private static final Map<Panel, float[]> ARRIVALS = new ConcurrentHashMap<>();

  private ProjectionArrival() {}

  /** Progress from 0 to 1 at which the block at this place along and across the link turns solid. */
  static float at(int formation, EmitterEntity.Link link, int along, int across) {
    if (!travels(formation)) return EVEN_ARRIVAL;
    int width = link.rail() ? link.width() : link.height();
    var panel = new Panel(formation, link.length(), width, link.rail(),
        link.normal() == net.minecraft.core.Direction.Axis.Y);
    int column = net.minecraft.util.Mth.clamp(along, 0, link.length()), row = net.minecraft.util.Mth.clamp(across, 0, width - 1);
    return ARRIVALS.computeIfAbsent(panel, ProjectionArrival::measure)[column * width + row];
  }

  private static boolean travels(int formation) {
    return PlanarProjection.selected(formation)
        && PlanarProjection.style(formation) != SphereFormation.PLASMA_DISSOLVE;
  }

  private static float[] measure(Panel panel) {
    var style = PlanarProjection.style(panel.formation);
    var frame = frame(panel);
    var arrivals = new float[(panel.length + 1) * panel.width];
    for (int along = 0; along <= panel.length; along++)
      for (int across = 0; across < panel.width; across++) {
        float low = 0, high = 1, y = panel.rail ? across : across + .5f;
        for (int step = 0; step < SEARCH_STEPS; step++) {
          float middle = (low + high) / 2;
          if (coverage(style, frame, along, y, middle) < SOLID_COVERAGE) low = middle;
          else high = middle;
        }
        arrivals[along * panel.width + across] = high;
      }
    return arrivals;
  }

  private static PlanarProjection.Frame frame(Panel panel) {
    if (!panel.rail) return new PlanarProjection.Frame(0, panel.length, 0, POST_TOP, 0, POST_SOURCE, false);
    float start = RailFormation.START, middle = (panel.width - 1) / 2f;
    return new PlanarProjection.Frame(start, RailFormation.end(panel.length), -.5f, panel.width - .5f,
        start, middle, panel.horizontal);
  }

  private static float coverage(SphereFormation style, PlanarProjection.Frame frame, float along, float across, float progress) {
    float sum = 0;
    for (float x : SAMPLES) for (float y : SAMPLES)
      sum += PlanarProjection.coverage(style, frame, along + x, across + y, progress);
    return sum / (SAMPLES.length * SAMPLES.length);
  }
}

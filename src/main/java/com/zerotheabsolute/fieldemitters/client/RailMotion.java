package com.zerotheabsolute.fieldemitters.client;

/** The carriage lowers before turning, then rises into the new operating position. */
final class RailMotion {
  static final int DURATION = 24;
  record Pose(float angle, float height, float aperture) {}
  static final Pose HOME = new Pose(0, 0, 0);
  private Pose from, target;
  private double changed;

  RailMotion(Pose pose, double now) {
    from = target = pose;
    changed = now - DURATION;
  }

  Pose sample(double now) {
    return settled(now) ? target : interpolate(from, target, now - changed);
  }

  static Pose deploy(Pose target, double elapsed) {
    if (elapsed <= 0) return HOME;
    if (elapsed >= DURATION) return target;
    if (!target.equals(HOME)) return interpolate(HOME, target, elapsed);
    // A centered cassette seats the lens in its slide before the field can turn on.
    float t = (float) (elapsed / DURATION);
    return new Pose(0, 0, .022f * (ease(t, .03f, .52f) - ease(t, .52f, .95f)));
  }

  private static Pose interpolate(Pose from, Pose to, double elapsed) {
    float t = (float) (elapsed / DURATION);
    if (Math.abs(to.angle - from.angle) < .0001f) {
      float progress = ease(t, 0, 1);
      return new Pose(to.angle, mix(from.height, to.height, progress), mix(from.aperture, to.aperture, progress));
    }
    float turn = ease(t, .25f, .70f);
    float lower = 1 - ease(t, 0, .25f), rise = ease(t, .70f, 1);
    return new Pose(mix(from.angle, to.angle, turn), from.height * lower + to.height * rise,
        from.aperture * lower + to.aperture * rise);
  }

  boolean settled(double now) { return now - changed >= DURATION; }
  Pose target() { return target; }

  void target(Pose pose, double now) {
    from = sample(now);
    target = pose;
    changed = now;
  }

  private static float mix(float a, float b, float t) { return a + (b - a) * t; }
  private static float ease(float t, float a, float b) {
    float v = net.minecraft.util.Mth.clamp((t - a) / (b - a), 0, 1);
    return v * v * v * (v * (6 * v - 15) + 10);
  }
}

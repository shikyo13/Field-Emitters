package com.zerotheabsolute.fieldemitters.client;

/** The carriage lowers before turning, then rises into the new operating position. */
final class RailMotion {
  static final float DURATION = 24;
  record Pose(float angle, float height, float aperture) {}
  private Pose from;
  private float angle, height, aperture, changed;

  RailMotion(float angle, float height, float aperture, float now) {
    this.angle = angle; this.height = height; this.aperture = aperture;
    from = new Pose(angle, height, aperture);
    changed = now - DURATION;
  }

  Pose sample(float now) {
    float t = net.minecraft.util.Mth.clamp((now - changed) / DURATION, 0, 1);
    if (Math.abs(angle - from.angle) < .0001f) {
      float progress = ease(t, 0, 1);
      return new Pose(angle, mix(from.height, height, progress), mix(from.aperture, aperture, progress));
    }
    float turn = ease(t, .25f, .70f);
    float lower = 1 - ease(t, 0, .25f), rise = ease(t, .70f, 1);
    return new Pose(mix(from.angle, angle, turn), from.height * lower + height * rise,
        from.aperture * lower + aperture * rise);
  }

  /** The motion has reached its target; {@link #target()} is then the exact pose. */
  boolean settled(float now) { return now - changed >= DURATION; }
  Pose target() { return new Pose(angle, height, aperture); }

  boolean changes(float angle, float height, float aperture) {
    return angle != this.angle || height != this.height || aperture != this.aperture;
  }

  Pose target(float angle, float height, float aperture, float now) {
    if (changes(angle, height, aperture)) {
      from = sample(now); this.angle = angle; this.height = height; this.aperture = aperture; changed = now;
    }
    return sample(now);
  }

  private static float mix(float a, float b, float t) { return a + (b - a) * t; }
  private static float ease(float t, float a, float b) {
    float v = net.minecraft.util.Mth.clamp((t - a) / (b - a), 0, 1);
    return v * v * v * (v * (6 * v - 15) + 10);
  }
}

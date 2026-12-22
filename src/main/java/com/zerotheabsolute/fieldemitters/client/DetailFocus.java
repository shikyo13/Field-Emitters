package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.EmitterEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Where the camera is relative to a flat field, in the field's pattern coordinates. Fine detail is
 * only drawn around the camera, so a base full of fields costs little more than the nearest one.
 */
record DetailFocus(int level, float u, float v, float off) {
  static DetailFocus of(EmitterEntity e, EmitterEntity.Link link, Vec3 uAxis, Vec3 vAxis) {
    int level = FieldVisuals.detail(e);
    if (FieldRenderClock.preview(e)) return new DetailFocus(level, Float.NaN, 0, 0);
    var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    var local = camera.subtract(Vec3.atLowerCornerOf(e.root));
    double plane = link.normalCoordinate(link.origin(e.getBlockPos()));
    return new DetailFocus(level, (float) local.dot(uAxis), (float) local.dot(vAxis),
        (float) (link.normalCoordinate(camera) - plane));
  }

  /** 1 up to the first distance from the camera, falling to 0 at the second. */
  float at(float x, float y, float full, float none) {
    if (Float.isNaN(u)) return 1;
    float dx = x - u, dy = y - v, squared = dx*dx + dy*dy + off*off;
    if (squared >= none * none) return 0;
    return squared <= full * full ? 1 : (none - (float) Math.sqrt(squared)) / (none - full);
  }
}

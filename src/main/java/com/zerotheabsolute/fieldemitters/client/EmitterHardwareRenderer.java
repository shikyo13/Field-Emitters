package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.renderer.MultiBufferSource;

final class EmitterHardwareRenderer {
  static void render(EmitterEntity emitter, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
    double time = FieldRenderClock.time(emitter, partial);
    boolean all = HardwareChunks.drawAll(emitter, time);
    pose.pushPose(); pose.translate(.5, 0, .5); pose.mulPose(Axis.XP.rotationDegrees(-90));
    MechanicalModel.get(HardwareAssembly.model(emitter)).render((float)HardwareAssembly.age(emitter, time), time,
        emitter.powered && HardwareAssembly.age(emitter, time) >= HardwareAssembly.duration(emitter), emitter.color,
        pose, buffers, light, overlay, null, !all, FieldVisuals.finish(emitter));
    pose.popPose();
  }
}

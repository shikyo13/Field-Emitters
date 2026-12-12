package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.zeromods.core.client.ShaderPackCompat;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;

final class EmitterHardwareRenderer {
  static void render(EmitterEntity emitter, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
    double time = FieldRenderClock.time(emitter, partial);
    boolean all = HardwareChunks.drawAll(emitter, time);
    double age = HardwareAssembly.age(emitter, time);
    boolean ready = age >= HardwareAssembly.duration(emitter);
    boolean powered = emitter.powered && ready;
    boolean live = all && ready && HardwareChunks.livePost(emitter) && !FieldRenderClock.preview(emitter);
    if (live && powered && emitter.controls.light && LightTexture.block(light) < 12)
      light = LightTexture.pack(12, LightTexture.sky(light));
    pose.pushPose();
    pose.translate(.5, 0, .5);
    pose.mulPose(Axis.XP.rotationDegrees(-90));
    var model = MechanicalModel.get(HardwareAssembly.model(emitter));
    int finish = FieldVisuals.finish(emitter);
    if (live && !ShaderPackCompat.shadowPass())
      model.renderPost(time, powered, emitter.color, pose, buffers, light, overlay, finish);
    else
      model.render((float) age, time, powered, emitter.color, pose, buffers, light, overlay, null, !all, finish);
    pose.popPose();
  }
}

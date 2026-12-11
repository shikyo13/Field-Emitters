package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.zerotheabsolute.fieldemitters.FieldEmitters;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.item.*;

public final class MechanicalItemRenderer extends BlockEntityWithoutLevelRenderer {
  public MechanicalItemRenderer() { super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()); }
  @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
    String model = stack.is(FieldEmitters.RAIL_ITEM.get()) ? "field-rail"
        : stack.is(FieldEmitters.CORNER_RAIL_ITEM.get()) ? "corner-field-rail"
        : stack.is(FieldEmitters.TOWER_ITEM.get()) ? "dome-emitter" : "field-emitter";
    pose.pushPose(); pose.translate(.5,.5,.5); pose.mulPose(Axis.XP.rotationDegrees(-90));
    var mechanism = MechanicalModel.get(model);
    // A rail item shows its projector bars: one straight, or two folded into an L for a corner.
    java.util.function.Predicate<String> bars = joint -> joint.startsWith("rotor") || joint.startsWith("aperture");
    if (model.endsWith("rail")) mechanism.fitCompact(pose, bars);
    else { pose.scale(.72f,.72f,.72f); mechanism.centerCompact(pose); }
    mechanism.render(0,0,false,0x52E5FF,pose,buffers,light,overlay,
        model.endsWith("rail") ? (joint, p) -> bars.test(joint) : null);
    pose.popPose();
  }
}

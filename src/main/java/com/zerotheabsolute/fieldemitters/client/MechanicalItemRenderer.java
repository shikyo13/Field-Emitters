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
    mechanism.centerCompact(pose);
    mechanism.render(0, 0, false, 0, pose, buffers, light, overlay, null, false, FieldVisuals.finish());
    pose.popPose();
  }
}

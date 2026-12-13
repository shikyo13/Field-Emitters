package com.zerotheabsolute.fieldemitters.client;
import com.zeromods.core.client.EnergyRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
final class FieldRenderType {
  static final RenderType ENERGY = EnergyRenderTypes.translucent("field_energy",
      new ResourceLocation("fieldemitters", "textures/misc/white.png"));
  static final RenderType HORIZON = EnergyRenderTypes.translucent("field_horizon",
      new ResourceLocation("fieldemitters", "textures/misc/horizon.png"));
}

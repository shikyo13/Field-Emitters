package com.zerotheabsolute.fieldemitters.mixin;

import com.zerotheabsolute.fieldemitters.FieldShelter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class FieldRainMixin {
  @Inject(method="isRainingAt",at=@At("RETURN"),cancellable=true)
  private void fieldemitters$shelter(BlockPos pos, CallbackInfoReturnable<Boolean> rain) {
    if (rain.getReturnValueZ() && FieldShelter.surface((Level)(Object)this,pos.getX(),pos.getZ(),pos.getY())>pos.getY())
      rain.setReturnValue(false);
  }
}

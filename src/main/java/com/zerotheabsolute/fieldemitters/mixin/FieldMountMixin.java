package com.zerotheabsolute.fieldemitters.mixin;

import com.zerotheabsolute.fieldemitters.FieldReach;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class FieldMountMixin {
  @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("HEAD"), cancellable = true)
  private void fieldemitters$mount(Entity vehicle, boolean force, CallbackInfoReturnable<Boolean> ci) {
    if (!force && (Object) this instanceof ServerPlayer actor
        && FieldReach.blocked(actor, vehicle.getBoundingBox().getCenter())) ci.setReturnValue(false);
  }
}

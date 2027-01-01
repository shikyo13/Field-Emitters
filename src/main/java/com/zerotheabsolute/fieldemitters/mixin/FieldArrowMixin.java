package com.zerotheabsolute.fieldemitters.mixin;

import com.zerotheabsolute.fieldemitters.FieldBlock;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractArrow.class)
public abstract class FieldArrowMixin {
  @Shadow private BlockState lastState;

  // Vanilla probes without an entity, so a selective field looks like air. Recheck
  // the same tip-sized region with this arrow, never its full bounding box.
  @Inject(method = "shouldFall", at = @At("RETURN"), cancellable = true)
  private void fieldemitters$checkSupport(CallbackInfoReturnable<Boolean> result) {
    if (!result.getReturnValueZ() || lastState == null || !(lastState.getBlock() instanceof FieldBlock)) return;
    var arrow = (AbstractArrow) (Object) this;
    var tip = new AABB(arrow.position(), arrow.position()).inflate(.06);
    if (arrow.level().getBlockCollisions(arrow, tip).iterator().hasNext())
      result.setReturnValue(false);
  }
}

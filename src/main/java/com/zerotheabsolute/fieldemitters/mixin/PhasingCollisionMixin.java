package com.zerotheabsolute.fieldemitters.mixin;

import com.zerotheabsolute.fieldemitters.PhasingCollision;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
public abstract class PhasingCollisionMixin {
  @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
  private Vec3 fieldemitters$limitPhasing(Vec3 movement) {
    Entity entity = (Entity) (Object) this;
    return entity.noPhysics ? PhasingCollision.limit(entity, movement) : movement;
  }

  // Keep the requested movement intact so vanilla sees the landing, resets fall
  // distance and permits jumping even when a gate occupies the supporting cell.
  @ModifyVariable(method = "move", ordinal = 1, at = @At(value = "INVOKE_ASSIGN",
      target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 fieldemitters$limitGaps(Vec3 resolved) {
    return PhasingCollision.limit((Entity) (Object) this, resolved);
  }
}

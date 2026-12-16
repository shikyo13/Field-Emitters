package com.zerotheabsolute.fieldemitters.mixin;

import com.zerotheabsolute.fieldemitters.FieldShelter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biome.class)
public abstract class FieldSnowMixin {
  // Snow placement uses the biome check directly, bypassing Level.isRainingAt.
  @Inject(method = "shouldSnow", at = @At("RETURN"), cancellable = true)
  private void fieldemitters$shelterSnow(
      LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> snow) {
    if (snow.getReturnValueZ() && level instanceof ServerLevel server && FieldShelter.covers(server, pos)) {
      snow.setReturnValue(false);
    }
  }
}

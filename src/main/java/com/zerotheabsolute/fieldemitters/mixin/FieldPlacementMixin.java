package com.zerotheabsolute.fieldemitters.mixin;

import com.zerotheabsolute.fieldemitters.FieldReach;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class FieldPlacementMixin {
  @Inject(method = "placeBlock", at = @At("HEAD"), cancellable = true)
  private void fieldemitters$place(BlockPlaceContext context, BlockState state,
      CallbackInfoReturnable<Boolean> ci) {
    if (context.getPlayer() instanceof ServerPlayer player
        && FieldReach.blocked(player, Vec3.atCenterOf(context.getClickedPos()))) {
      player.containerMenu.sendAllDataToRemote();
      ci.setReturnValue(false);
    }
  }
}

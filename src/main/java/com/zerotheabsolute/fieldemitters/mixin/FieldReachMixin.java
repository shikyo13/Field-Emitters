package com.zerotheabsolute.fieldemitters.mixin;

import com.zerotheabsolute.fieldemitters.FieldReach;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
public abstract class FieldReachMixin {
  @Shadow @Final protected ServerPlayer player;

  @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true)
  private void fieldemitters$begin(BlockPos pos, ServerboundPlayerActionPacket.Action action,
      Direction side, int height, int sequence, CallbackInfo ci) {
    if (action != ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
        || !player.level().hasChunkAt(pos)
        || !FieldReach.blocked(player, Vec3.atCenterOf(pos))) return;
    player.connection.send(new ClientboundBlockUpdatePacket(player.level(), pos));
    ci.cancel();
  }

  // The barrier can switch on or the player can lose access while mining.
  @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
  private void fieldemitters$finish(BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
    if (FieldReach.blocked(player, Vec3.atCenterOf(pos))) ci.setReturnValue(false);
  }

  @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
  private void fieldemitters$use(ServerPlayer actor, Level level, ItemStack stack, InteractionHand hand,
      BlockHitResult hit, CallbackInfoReturnable<InteractionResult> ci) {
    if (FieldReach.blocked(actor, hit.getLocation())) {
      actor.containerMenu.sendAllDataToRemote();
      ci.setReturnValue(InteractionResult.FAIL);
    }
  }
}

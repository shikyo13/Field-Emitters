package com.zerotheabsolute.fieldemitters.mixin;

import com.zerotheabsolute.fieldemitters.FieldReach;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BoatItem.class)
public abstract class FieldBoatMixin extends Item {
  protected FieldBoatMixin(Properties properties) { super(properties); }

  @Inject(method = "use", at = @At("HEAD"), cancellable = true)
  private void fieldemitters$placeBoat(Level level, Player player, InteractionHand hand,
      CallbackInfoReturnable<InteractionResultHolder<ItemStack>> ci) {
    if (!(player instanceof ServerPlayer actor)) return;
    var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
    if (hit.getType() == HitResult.Type.BLOCK && FieldReach.blocked(actor, hit.getLocation())) {
      actor.containerMenu.sendAllDataToRemote();
      ci.setReturnValue(InteractionResultHolder.fail(player.getItemInHand(hand)));
    }
  }
}

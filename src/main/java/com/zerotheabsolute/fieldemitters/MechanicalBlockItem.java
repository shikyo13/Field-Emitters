package com.zerotheabsolute.fieldemitters;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

public final class MechanicalBlockItem extends BlockItem {
  public MechanicalBlockItem(Block block, Properties properties) { super(block, properties); }

  @Override
  public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
    consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
      private com.zerotheabsolute.fieldemitters.client.MechanicalItemRenderer renderer;
      @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
        if (renderer == null) renderer = new com.zerotheabsolute.fieldemitters.client.MechanicalItemRenderer();
        return renderer;
      }
    });
  }
}

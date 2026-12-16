package com.zerotheabsolute.fieldemitters;

import com.lightning.northstar.world.sealer.SealableBlock;
import com.lightning.northstar.world.sealer.SealingMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

final class NorthstarFields {
  private NorthstarFields() {}

  static FieldBlock create(BlockBehaviour.Properties properties) {
    // Earlier Northstar builds share the mod ID but lack the Redux sealing API.
    try {
      var method = SealableBlock.class.getMethod("northstar$isFaceSealed", BlockGetter.class,
          BlockPos.class, BlockState.class, Direction.class, boolean.class, SealingMode.class);
      if (method.getReturnType() == boolean.class) return OxygenBarrier.build(properties);
    } catch (NoClassDefFoundError | NoSuchMethodException unavailable) {
      // Keep normal field behavior without a compatible sealer.
    }
    return new FieldBlock(properties);
  }

  private static final class OxygenBarrier extends FieldBlock implements SealableBlock {
    // Keep the subclass out of the verifier's type hierarchy until the API check passes.
    static FieldBlock build(Properties properties) {
      return new OxygenBarrier(properties);
    }

    private OxygenBarrier(Properties properties) {
      super(properties);
    }

    @Override
    public boolean northstar$isFaceSealed(BlockGetter level, BlockPos pos, BlockState state,
        Direction direction, boolean source, SealingMode mode) {
      // As with Northstar's air barriers, oxygen reaches the doorway but cannot leave it.
      if (!source || mode != SealingMode.OXYGEN
          || !(level.getBlockEntity(pos) instanceof FieldCell cell)
          || (level instanceof Level world && !world.hasChunkAt(cell.source))
          || !(level.getBlockEntity(cell.source) instanceof EmitterEntity emitter)
          || !emitter.powered || emitter.getLevel() == null
          || (!emitter.getLevel().isClientSide && !emitter.cells.contains(pos))) return false;
      if (emitter.isTower()) return SphereField.formed(emitter);
      for (var link : emitter.links) {
        if (formedAt(emitter, link, pos)) return true;
      }
      return false;
    }
  }
}

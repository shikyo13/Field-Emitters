package com.zerotheabsolute.fieldemitters;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.*;

public final class CornerRailBlock extends RailBlock {
  public static final DirectionProperty SECOND = DirectionProperty.create("second");

  public CornerRailBlock(Properties properties) {
    super(properties);
    registerDefaultState(defaultBlockState().setValue(SECOND, Direction.EAST));
  }

  @Override protected MapCodec<? extends RailBlock> codec() { return simpleCodec(CornerRailBlock::new); }

  @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    super.createBlockStateDefinition(builder);
    builder.add(SECOND);
  }

  @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
    var first = context.getClickedFace();
    for (var look : context.getNearestLookingDirections()) {
      if (look.getAxis() == first.getAxis()) continue;
      var state = defaultBlockState().setValue(FACING, first).setValue(SECOND, look.getOpposite());
      if (state.canSurvive(context.getLevel(), context.getClickedPos())) return state;
    }
    return null;
  }

  @Override public void setPlacedBy(net.minecraft.world.level.Level level, BlockPos pos, BlockState state,
      net.minecraft.world.entity.LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
    super.setPlacedBy(level, pos, state, placer, stack);
    if (level.getBlockEntity(pos) instanceof EmitterEntity emitter) {
      for (var axis : Direction.Axis.values())
        if (axis != state.getValue(FACING).getAxis() && axis != state.getValue(SECOND).getAxis())
          emitter.controls.railNormal = axis.ordinal();
      emitter.sync();
    }
  }

  @Override public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
    var first = state.getValue(FACING);
    var second = state.getValue(SECOND);
    if (first.getAxis() == second.getAxis()) return false;
    for (var face : new Direction[] {first, second}) {
      var support = pos.relative(face.getOpposite());
      if (level.hasChunkAt(support)
          && !level.getBlockState(support).isFaceSturdy(level, support, face)) return false;
    }
    return true;
  }

  @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
      LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
    if (!state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
    return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
  }

  @Override public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
    return super.rotate(state, rotation).setValue(SECOND, rotation.rotate(state.getValue(SECOND)));
  }

  @Override public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
    return super.mirror(state, mirror).setValue(SECOND, mirror.mirror(state.getValue(SECOND)));
  }

  @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    var shape = super.getShape(state, level, pos, context);
    var second = state.getValue(SECOND);
    if (second.getAxis() == state.getValue(FACING).getAxis()) return shape;
    return Shapes.or(shape, super.getShape(state.setValue(FACING, second), level, pos, context));
  }
}

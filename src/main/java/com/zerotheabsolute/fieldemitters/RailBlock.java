package com.zerotheabsolute.fieldemitters;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

public class RailBlock extends BaseEntityBlock {
  public static final DirectionProperty FACING = BlockStateProperties.FACING;
  public static final BooleanProperty ACTIVE = EmitterBlock.ACTIVE, LIGHT = EmitterBlock.LIGHT;

  public RailBlock(Properties p) {
    super(p);
    registerDefaultState(
        stateDefinition
            .any()
            .setValue(FACING, Direction.NORTH)
            .setValue(ACTIVE, false)
            .setValue(LIGHT, false));
  }

  @Override public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.entity.Entity entity) { return entity instanceof Player; }

  protected MapCodec<? extends RailBlock> codec() {
    return simpleCodec(RailBlock::new);
  }

  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
    b.add(FACING, ACTIVE, LIGHT);
  }

  public BlockState getStateForPlacement(BlockPlaceContext c) {
    return defaultBlockState().setValue(FACING, c.getClickedFace());
  }

  @Override public BlockState rotate(BlockState state, Rotation rotation) {
    return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
  }

  @Override public BlockState mirror(BlockState state, Mirror mirror) {
    return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
  }

  public RenderShape getRenderShape(BlockState s) {
    return RenderShape.MODEL;
  }

  public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
    return switch (s.getValue(FACING)) {
      case NORTH -> Block.box(0, 0, 13, 16, 16, 16);
      case SOUTH -> Block.box(0, 0, 0, 16, 16, 3);
      case EAST -> Block.box(0, 0, 0, 3, 16, 16);
      case WEST -> Block.box(13, 0, 0, 16, 16, 16);
      case UP -> Block.box(0, 0, 0, 16, 3, 16);
      case DOWN -> Block.box(0, 13, 0, 16, 16, 16);
    };
  }

  public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
    var hardware = getShape(s, l, p, c);
    if (c instanceof EntityCollisionContext ec
        && ec.getEntity() != null
        && l.getBlockEntity(p) instanceof EmitterEntity e) {
      var center = c instanceof FieldCollisionContext local ? local.center : ec.getEntity().getBoundingBox().getCenter();
      var field = FieldBlock.collision(e, ec.getEntity(), p, center);
      var level = e.getLevel();
      if (level != null && level.isClientSide) {
        for (var source : RailGeometry.clientSources(level, p))
          if (level.hasChunkAt(source) && level.getBlockEntity(source) instanceof EmitterEntity part
              && !part.isRemoved())
            field = Shapes.or(field, FieldBlock.collision(part, ec.getEntity(), p, center));
      } else {
        for (var part : FieldNetwork.members(e))
          if (part != e && !part.isRemoved())
            field = Shapes.or(field, FieldBlock.collision(part, ec.getEntity(), p, center));
      }
      return Shapes.or(hardware, field);
    }
    return hardware;
  }

  public BlockEntity newBlockEntity(BlockPos p, BlockState s) {
    return new EmitterEntity(p, s);
  }

  public void setPlacedBy(Level l, BlockPos p, BlockState s, LivingEntity entity, ItemStack stack) {
    if (l.getBlockEntity(p) instanceof EmitterEntity e && entity != null) {
      e.owner = entity.getUUID();
      e.controls.railCentered = true;
      e.placedAt = l.getGameTime();
      e.adoptPending = true;
      e.setChanged();
      e.sync();
      MechanicalSounds.placed(e);
    }
  }

  public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
      Level l, BlockState s, BlockEntityType<T> t) {
    return !l.isClientSide
        ? createTickerHelper(
            t, FieldEmitters.EMITTER_BE.get(), (world, pos, state, e) -> FieldNetwork.add(e))
        : null;
  }

  protected ItemInteractionResult useItemOn(
      ItemStack stack,
      BlockState s,
      Level l,
      BlockPos p,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    return stack.isEmpty()
        ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
        : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
  }

  protected InteractionResult useWithoutItem(
      BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
    if (l.isClientSide && l.getBlockEntity(p) instanceof EmitterEntity e)
      FieldControls.open.accept(e);
    return InteractionResult.SUCCESS;
  }

  public boolean isSignalSource(BlockState s) {
    return true;
  }

  public int getSignal(BlockState s, BlockGetter l, BlockPos p, Direction side) {
    return l.getBlockEntity(p) instanceof EmitterEntity e
            && side == e.controls.outputFace.getOpposite()
        ? e.outputSignal
        : 0;
  }
}

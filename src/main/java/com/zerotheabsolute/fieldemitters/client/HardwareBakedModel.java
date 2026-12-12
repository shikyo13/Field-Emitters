package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.common.util.TriState;
import java.util.List;

/** Block model of mechanical hardware: the settled pose its block entity hands to the chunk mesh. */
final class HardwareBakedModel extends BakedModelWrapper<BakedModel> {
  private static final ModelProperty<Object> SETTLED = new ModelProperty<>();
  private static final ChunkRenderTypeSet SOLID = ChunkRenderTypeSet.of(RenderType.solid());

  HardwareBakedModel(BakedModel original) { super(original); }

  @Override
  public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
    var settled = level.getBlockEntity(EmitterBlock.base(pos, state)) instanceof EmitterEntity emitter
        ? emitter.bakedHardware : null;
    return settled == null ? ModelData.EMPTY : ModelData.of(SETTLED, settled);
  }

  @Override
  public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
    var settled = data.get(SETTLED);
    if (side != null || state == null || !(settled instanceof HardwareChunks.Mesh mesh)) return List.of();
    var quads = HardwareQuads.quads(state, mesh.pose, mesh.finish);
    mesh.meshed(HardwareQuads.section(state));
    return quads;
  }

  @Override
  public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) { return List.of(); }

  @Override public boolean useAmbientOcclusion() { return false; }

  @Override
  public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType type) { return TriState.FALSE; }

  @Override
  public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) { return SOLID; }
}

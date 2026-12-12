package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.function.Supplier;

/** Block model of mechanical hardware: the settled pose its block entity hands to the chunk mesh. */
final class HardwareBakedModel extends ForwardingBakedModel {
  HardwareBakedModel(BakedModel original) { wrapped = original; }

  @Override public boolean isVanillaAdapter() { return false; }

  @Override
  public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos,
      Supplier<RandomSource> random, RenderContext context) {
    var settled = level.getBlockEntity(EmitterBlock.base(pos, state)) instanceof EmitterEntity emitter
        ? emitter.bakedHardware : null;
    if (settled instanceof HardwareChunks.Mesh mesh) {
      context.bakedModelConsumer().accept(new Quads(HardwareQuads.quads(state, mesh.pose, mesh.finish), wrapped), state);
      mesh.meshed(HardwareQuads.section(state));
    }
  }

  /** Without a Fabric renderer there is no block position; the block entity then draws everything. */
  @Override
  public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) { return List.of(); }

  @Override public boolean useAmbientOcclusion() { return false; }

  private record Quads(List<BakedQuad> quads, BakedModel original) implements BakedModel {
    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
      return side == null ? quads : List.of();
    }
    @Override public boolean useAmbientOcclusion() { return false; }
    @Override public boolean isGui3d() { return false; }
    @Override public boolean usesBlockLight() { return false; }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return original.getParticleIcon(); }
    @Override public ItemTransforms getTransforms() { return ItemTransforms.NO_TRANSFORMS; }
    @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
  }
}

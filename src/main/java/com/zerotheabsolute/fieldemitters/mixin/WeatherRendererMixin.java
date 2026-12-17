package com.zerotheabsolute.fieldemitters.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.zerotheabsolute.fieldemitters.FieldShelter;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LevelRenderer.class)
public abstract class WeatherRendererMixin {
  @Shadow private ClientLevel level;
  @Unique private boolean fieldemitters$onField;
  @Unique private BlockPos.MutableBlockPos fieldemitters$column;

  // Vanilla reuses one cursor for the biome and height samples of each precipitation column.
  @ModifyVariable(method = "renderSnowAndRain", at = @At("STORE"), ordinal = 0, require = 0)
  private BlockPos.MutableBlockPos fieldemitters$trackColumn(BlockPos.MutableBlockPos column) {
    fieldemitters$column = column;
    return column;
  }

  // Adjust the stored surface after other renderers (including vehicle roofs) have supplied it.
  // The eight earlier ints are camera XYZ, range, precipitation type, loop ZX and the wind index.
  @ModifyVariable(method = "renderSnowAndRain", ordinal = 8, require = 0,
      at = @At(value = "INVOKE_ASSIGN",
          target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
  private int fieldemitters$surface(int height) {
    var column = fieldemitters$column;
    return column == null ? height : FieldShelter.surface(level, column.getX(), column.getZ(), height);
  }

  // Use the existing weather surface for both the splash sample and the rain sound.
  @ModifyExpressionValue(method = "tickRain", require = 0, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/level/LevelReader;getHeightmapPos(Lnet/minecraft/world/level/levelgen/Heightmap$Types;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;"))
  private BlockPos fieldemitters$splashes(BlockPos base) {
    int roof = FieldShelter.surface(level, base.getX(), base.getZ(), base.getY());
    fieldemitters$onField = roof > base.getY();
    return fieldemitters$onField ? new BlockPos(base.getX(), roof, base.getZ()) : base;
  }

  // Only veto splashes on the field. Other surfaces still pass through the active particle filters.
  @WrapWithCondition(method = "tickRain", require = 0, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
  private boolean fieldemitters$rainParticle(ClientLevel world, ParticleOptions particle,
      double x, double y, double z, double vx, double vy, double vz) {
    return !fieldemitters$onField;
  }
}

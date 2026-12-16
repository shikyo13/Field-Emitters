package com.zerotheabsolute.fieldemitters.mixin;

import com.zerotheabsolute.fieldemitters.FieldShelter;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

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

  @Redirect(method="tickRain",require=0,at=@At(value="INVOKE",
      target="Lnet/minecraft/world/level/LevelReader;getHeightmapPos(Lnet/minecraft/world/level/levelgen/Heightmap$Types;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;"))
  private BlockPos fieldemitters$splashes(LevelReader world, Heightmap.Types type, BlockPos pos) {
    var base=world.getHeightmapPos(type,pos);
    fieldemitters$onField=false;
    if (!(world instanceof Level level)) return base;
    int roof=FieldShelter.surface(level,base.getX(),base.getZ(),base.getY());
    fieldemitters$onField=roof>base.getY();
    return fieldemitters$onField?new BlockPos(base.getX(),roof,base.getZ()):base;
  }

  // Keep the elevated sample for rain sounds. A splash needs a solid surface to land on.
  @Redirect(method="tickRain",require=0,at=@At(value="INVOKE",
      target="Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
  private void fieldemitters$rainParticle(ClientLevel level, ParticleOptions particle,
      double x, double y, double z, double vx, double vy, double vz) {
    if (!fieldemitters$onField) level.addParticle(particle,x,y,z,vx,vy,vz);
  }
}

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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LevelRenderer.class)
public abstract class WeatherRendererMixin {
  @Unique private boolean fieldemitters$onField;

  @Redirect(method="renderSnowAndRain",require=0,at=@At(value="INVOKE",
      target="Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
  private int fieldemitters$surface(Level level, Heightmap.Types type, int x, int z) {
    return FieldShelter.surface(level,x,z,level.getHeight(type,x,z));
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

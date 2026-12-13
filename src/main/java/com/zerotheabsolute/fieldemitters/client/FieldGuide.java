package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.*;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Tuner overlay: arrows point in world movement directions, amber means that direction is enabled.
 */
public final class FieldGuide {
  public static BlockPos source = BlockPos.ZERO, target = BlockPos.ZERO;
  public static long until = 0;

  public static void render(EmitterEntity e, PoseStack pose, MultiBufferSource buffers) {
    var mc = Minecraft.getInstance();
    if (mc.player == null || !FieldConfig.SHOW_GUIDES.get()) return;
    boolean selected = e.getBlockPos().equals(source) && e.getLevel().getGameTime() < until;
    if (!selected && !mc.player.getMainHandItem().is(FieldEmitters.TUNER.get())) return;
    if (FieldSpace.renderLocal(e, mc.player.position()).distanceToSqr(Vec3.atCenterOf(e.getBlockPos())) > 1024) return;
    var v = buffers.getBuffer(FieldRenderType.ENERGY);
    var m = pose.last().pose();
    if(e.isTower()) {
      extent(e,v,m);
      return;
    }
    occupied(e, v, m, FieldSpace.renderLocal(e, mc.player.getEyePosition()));
    for (var link : e.links) {
      int i = link.length() / 2;
      var center =
          Vec3.atCenterOf(link.cell(e.getBlockPos(), i, 0))
              .subtract(Vec3.atLowerCornerOf(e.getBlockPos()));
      if (!link.rail()) center = center.add(0, 1, 0);
      var along = new Vec3(link.dx(), link.dy(), link.dz());
      var normal = Vec3.atLowerCornerOf(link.movement(true).getNormal());
      for (int sign : new int[] {-1, 1}) {
        var c = center.add(along.scale(sign * .25));
        var forward = normal.scale(sign);
        int color =
            e.settings(link).barrierCovers(link.movement(sign > 0), link.inward())
                ? 0xFFB750
                : 0x77FFBD;
        var a = c.subtract(forward.scale(.65));
        var b = c.add(forward.scale(.35));
        quad(
            v,
            m,
            a.add(along.scale(.025)),
            b.add(along.scale(.025)),
            b.subtract(along.scale(.025)),
            a.subtract(along.scale(.025)),
            color);
        quad(
            v,
            m,
            b.add(along.scale(.13)),
            c.add(forward.scale(.65)),
            c.add(forward.scale(.65)),
            b.subtract(along.scale(.13)),
            color);
      }
      if (selected && link.target().equals(target)) {
        var a = center.subtract(along.scale(.48));
        var b = center.add(along.scale(.48));
        quad(
            v,
            m,
            a.add(0, .05, 0),
            b.add(0, .05, 0),
            b.add(0, -.05, 0),
            a.add(0, -.05, 0),
            0xFFFFFF);
      }
    }
  }

  private static final int RING_STEPS = 96;
  private static final double[] COS = new double[RING_STEPS], SIN = new double[RING_STEPS];
  static {
    for (int i=0;i<RING_STEPS;i++) {
      double angle = 2 * Math.PI * i / RING_STEPS;
      COS[i] = Math.cos(angle);
      SIN[i] = Math.sin(angle);
    }
  }

  private static void extent(EmitterEntity e, VertexConsumer v, Matrix4f m) {
    int r=e.controls.sphereRadius;
    int tint=SphereField.fitsHeight(e)?0x59E7FC:0xFF795C;
    Vec3 center=new Vec3(.5,.09,.5);
    for(int i=0;i<RING_STEPS;i++) {
      int next=(i+1)%RING_STEPS;
      Vec3 a=center.add(r*COS[i],0,r*SIN[i]);
      Vec3 b=center.add(r*COS[next],0,r*SIN[next]);
      if(i%3!=2) SphereRenderer.ray(v,m,a,b,tint,.024f,.73f);
      if(i%6==0) SphereRenderer.ray(v,m,a,a.add(0,i%24==0?.95:.38,0),tint,.036f,.91f);
      if(i%24==0) {
        Vec3 side=new Vec3(-SIN[i],0,COS[i]);
        Vec3 axis=new Vec3(COS[i],0,SIN[i]);
        for(int k=1;k<=r;k++) {
          Vec3 tick=center.add(axis.scale(k));
          Vec3 span=side.scale(k%4==0?.22:.09);
          SphereRenderer.ray(v,m,tick.subtract(span),tick.add(span),tint,.016f,.77f);
        }
      }
    }
  }

  private static void occupied(EmitterEntity e, VertexConsumer v, Matrix4f m, Vec3 eye) {
    if(e.gaps.isEmpty())return;
    int drawn=0, visited=0;
    for(BlockPos cell:e.gaps) {
      if(++visited>256 || drawn>=32)break;
      if(!cell.closerToCenterThan(eye,18))continue;
      drawn++;
      Vec3 center=Vec3.atCenterOf(cell.subtract(e.getBlockPos()));
      for (Direction dir:Direction.values()) {
        Vec3 point=Vec3.atLowerCornerOf(dir.getNormal());
        SphereRenderer.ray(v,m,center.add(point.scale(.31)),center.add(point.scale(.52)),0xFFD56C,.041f,.9f);
      }
    }
  }

  private static void quad(
      VertexConsumer v, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
    for (var p : new Vec3[] {a, b, c, d})
      v.addVertex(m, (float) p.x, (float) p.y, (float) p.z)
          .setColor(
              (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, .85f)
          .setUv(.5f, .5f)
          .setOverlay(OverlayTexture.NO_OVERLAY)
          .setLight(LightTexture.FULL_BRIGHT)
          .setNormal(0, 1, 0);
  }
}

package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import com.zerotheabsolute.fieldemitters.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A detached field with the same models, projection and motion clocks as the placed blocks. */
public final class AppearancePreview {
  private static final FieldRenderer RENDERER=new FieldRenderer(null);
  private static final int SPAN=8;
  private final List<EmitterEntity> parts=new ArrayList<>();
  private final ControlSettings settings;
  private final boolean tower,rail,flat;
  private final long epoch=System.nanoTime();
  private double start=-200, hit=-200;
  private Vec3 point;
  float yaw=-24;
  boolean night=true, hardware, compact;

  public AppearancePreview(EmitterEntity source, ControlSettings draft) {
    this(source,draft,horizontal(source,draft));
  }

  private static boolean horizontal(EmitterEntity source, ControlSettings draft) {
    var connections=FieldConnection.of(source);
    return connections.isEmpty()?draft.railNormal==1:connections.get(0).link().normal()==Direction.Axis.Y;
  }

  AppearancePreview(EmitterEntity source, ControlSettings draft, boolean horizontal) {
    settings=draft;
    tower=source.isTower();
    rail=source.isRail();
    flat=rail && horizontal;
    if(tower) {
      part(BlockPos.ZERO,FieldEmitters.TOWER.get().defaultBlockState());
    } else if(source.getBlockState().getBlock() instanceof CornerRailBlock) {
      for(int x:new int[]{0,SPAN}) for(int k:new int[]{0,3}) {
        var face=flat?Direction.SOUTH:Direction.UP;
        part(new BlockPos(x,flat?0:k,flat?k:0),FieldEmitters.CORNER_RAIL.get().defaultBlockState()
            .setValue(RailBlock.FACING,x==0?Direction.EAST:Direction.WEST)
            .setValue(CornerRailBlock.SECOND,k==0?face:face.getOpposite()).setValue(RailBlock.ACTIVE,true));
      }
      parts.get(0).links=List.of(new EmitterEntity.Link(parts.get(2).getBlockPos(),1,0,new int[SPAN+1],0,
          flat?Direction.Axis.Y:Direction.Axis.Z,true,null,draft.railCentered,4,1));
    } else if(rail) {
      for(int i=0;i<3;i++) {
        int h=flat?0:i, z=flat?i:0;
        var a=part(new BlockPos(0,h,z),FieldEmitters.RAIL.get().defaultBlockState()
            .setValue(RailBlock.FACING,Direction.EAST).setValue(RailBlock.ACTIVE,true));
        var b=part(new BlockPos(SPAN,h,z),FieldEmitters.RAIL.get().defaultBlockState()
            .setValue(RailBlock.FACING,Direction.WEST).setValue(RailBlock.ACTIVE,true));
        int[] ground=new int[SPAN+1];
        Arrays.fill(ground,h);
        a.links=List.of(new EmitterEntity.Link(b.getBlockPos(),1,0,ground,0,
            flat?Direction.Axis.Y:Direction.Axis.Z,true,null,draft.railCentered));
      }
    } else {
      var a=part(BlockPos.ZERO,FieldEmitters.EMITTER.get().defaultBlockState());
      var b=part(new BlockPos(SPAN,0,0),FieldEmitters.EMITTER.get().defaultBlockState());
      a.links=List.of(new EmitterEntity.Link(b.getBlockPos(),1,0,new int[SPAN+1]));
    }
    for (var e:parts) e.network=parts;
  }

  private EmitterEntity part(BlockPos pos,BlockState state) {
    var e=new EmitterEntity(pos,state);
    e.setLevel(Minecraft.getInstance().level);
    e.controls=settings;
    e.powered=true;
    e.root=BlockPos.ZERO;
    e.railFormationTicks=48;
    parts.add(e);
    return e;
  }

  private double ticks() { return (System.nanoTime()-epoch)/50_000_000.; }

  void replay() {
    compact=false;
    start=ticks();
    hit=-200;
  }

  void strike(double u,double v) {
    strike(u,v,ticks());
  }

  private void strike(double u,double v,double at) {
    hardware=false;
    start=-200;
    hit=at;
    if(tower) {
      int r=settings.sphereRadius;
      double pitch=Math.toRadians(settings.dome?19:13);
      double angle=Math.toRadians(yaw);
      double size=settings.dome?.65:.43;
      double x=(u-.5)*266/(181*size), y=((settings.dome?.725:.5)-v)/size;
      double z=Math.sqrt(Math.max(0,1-x*x-y*y));
      double depth=z*Math.cos(pitch)-y*Math.sin(pitch);
      var normal=new Vec3(x*Math.cos(angle)-depth*Math.sin(angle),
          Math.max(settings.dome?.018:-1,y*Math.cos(pitch)+z*Math.sin(pitch)),
          x*Math.sin(angle)+depth*Math.cos(angle)).normalize();
      point=normal.scale(r).add(.5,0,.5);
    } else {
      point=new Vec3(.5+u*SPAN,flat?(settings.railCentered?.5:1):(1-v)*(rail?3:5),
          flat?v*3:.5);
    }
    for(var e:parts) {
      e.impactWaves.clear();
      e.impactWaves.add(new FieldImpacts.Wave(point,(long)(hit+200)));
      e.impact=point;
      e.impactTime=(long)hit+200;
    }
  }

  void draw(GuiGraphics g,int x,int y,int width,int height,int color) {
    draw(g,x,y,width,height,color,(float)ticks());
  }

  void lesson(GuiGraphics g,float seconds,int scene,int color) {
    float time=seconds*20;
    if (scene==1) {
      compact=seconds<1.1;
      start=22;
    } else if(scene==0 || scene==2 || scene==3 || scene==7) {
      strike(.66,.45,time<72?30:72);
    }
    if(scene==5 || scene==6) for(var e:parts) {
      var marks=e.activity.marks();
      marks.clear();
      if(scene==5) {
        for(int k=0;k<3;k++) marks.add(new FieldActivity.Mark(4.5,1.05,.5,FieldActivity.OPEN,224+36*k));
      } else {
        for(int i=0;i<7;i++) marks.add(new FieldActivity.Mark(1.25+i,1,1.5-e.getBlockPos().getZ(),
            i==0?FieldActivity.LAND:FieldActivity.STEP,212+i*12));
      }
    }
    draw(g,1,1,266,178,color,time);
  }

  boolean horizontal() { return flat; }

  void crossing(GuiGraphics g,int x,int y,int width,int height,int color,CrossingScene example,
      double seconds,boolean contact) {
    if(contact&&hit<0) {
      if(tower)point=new Vec3(.5,1,settings.sphereRadius+.5);
      else point=new Vec3(4.5,flat?(settings.railCentered?.5:1):1,flat?1.5:.5);
      hit=CrossingScene.CONTACT*20;
      for(var e:parts) {
        e.impactWaves.clear();
        e.impactWaves.add(new FieldImpacts.Wave(point,(long)hit+200));
        e.impact=point;
        e.impactTime=(long)hit+200;
      }
    }
    draw(g,x,y,width,height,color,(float)(seconds*20),example);
  }

  void formExample() { start=0; }
  void hitExample() { strike(.5,.5,CrossingScene.CONTACT*20); }

  void clearImpact() {
    start=-200;
    hit=-200;
    for(var e:parts) {
      e.impactWaves.clear();
      e.impactTime=-200;
    }
  }

  private void draw(GuiGraphics g,int x,int y,int width,int height,int color,float time) {
    draw(g,x,y,width,height,color,time,null);
  }

  private void draw(GuiGraphics g,int x,int y,int width,int height,int color,float time,CrossingScene example) {
    float now=time+200;
    boolean dome=tower && settings.dome;
    g.fillGradient(x,y,x+width,y+height,night?0xFF071426:0xFF4789B3,night?0xFF214963:0xFFC9E5E6);
    if(night) for(int i=0;i<38;i++) {
      int a=x+(i*113+9)%width,b=y+(i*i*17+3)%Math.max(1,height*2/3);
      g.fill(a,b,a+1,b+1,0x7899C7EB);
    }
    g.flush();
    var pose=g.pose();
    pose.pushPose();
    try {
      float scale=hardware?(compact?height*(rail?.56f:tower?.40f:.54f):rail?height*.6f:height/(tower?8.8f:6.1f))
          :tower?Math.min(width*.445f,height*(dome?.65f:.43f))/settings.sphereRadius
          :Math.min(width/11.2f,height/7.4f);
      if(example!=null)scale=Math.min(width/10.0f,height/(flat?7.6f:rail?6.25f:7.5f));
      double origin=example!=null?(flat?.59:rail?.69:.77):hardware?.51:dome?.725:tower?.5:flat?.59:rail?.68:.76;
      pose.translate(x+width*.5,y+height*origin,280);
      pose.scale(scale,-scale,scale);
      pose.mulPose(Axis.XP.rotationDegrees(hardware?14:flat?24:example!=null?12:dome?19:13));
      pose.mulPose(Axis.YP.rotationDegrees(yaw));
      if(hardware) {
        if(!compact)pose.translate(-.5,rail?-.5:tower?-3.8:-2.54,-.5);
      }
      else pose.translate(tower?-.5:-(SPAN+1)*.5,0,flat?-1.5:-.5);
      Lighting.setupFor3DItems();
      if(example!=null) {
        if(tower)pose.translate(0,0,-settings.sphereRadius);
        example.draw(g,tower?0:SPAN/2,tower?settings.sphereRadius:flat?1:0,settings.railCentered?.5:1,time/20.);
      }
      if(!hardware && example==null && (dome||!tower)) {
        int steps=tower?3:rail?1:2;
        for(int i=-steps;i<=steps;i++) for(int k=-steps;k<=steps;k++) {
          if(i*i+k*k>steps*steps+1)continue;
          if (!tower && !rail && i!=0)continue;
          for(int n=0;n<(tower?1:2);n++) {
            pose.pushPose();
            pose.translate(i+n*SPAN,-1,k+(flat?1:0));
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                ((i+k&1)==0?Blocks.POLISHED_ANDESITE:Blocks.SMOOTH_STONE).defaultBlockState(),
                pose,g.bufferSource(),0xF000F0,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            pose.popPose();
          }
        }
      }
      for(var e:parts) {
        e.color=color;
        e.transition=(long)(start+200);
        e.placedAt=hardware?(compact?(long)now:(long)(start+200)):Long.MAX_VALUE;
        if(time-hit>=40 || hit<0 || !settings.impactEffects)e.impactWaves.clear();
        var pos=e.getBlockPos();
        pose.pushPose();
        pose.translate(pos.getX(),pos.getY(),pos.getZ());
        if(hardware && compact) {
          pose.mulPose(Axis.XP.rotationDegrees(-90));
          var model=MechanicalModel.get(HardwareAssembly.model(e));
          model.centerCompact(pose);
          model.render(0,0,false,0,pose,g.bufferSource(),0xF000F0,
              net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,null,false,FieldVisuals.finish(e));
        } else RENDERER.renderPreviewHardware(e,now,pose,g.bufferSource());
        pose.popPose();
        if(hardware)break;
      }
      g.flush();
      if(!hardware || !compact) for(var e:parts) {
        var pos=e.getBlockPos();
        pose.pushPose();
        pose.translate(pos.getX(),pos.getY(),pos.getZ());
        if(hardware) {
          if(time-start>=HardwareAssembly.duration(e))
            FieldRenderClock.preview(e,now,()->FieldPower.render(e,0,pose,g.bufferSource()));
        } else RENDERER.renderPreview(e,now,pose,g.bufferSource());
        pose.popPose();
        if(hardware)break;
      }
    } finally {
      g.flush();
      pose.popPose();
      Lighting.setupFor3DItems();
    }
  }
}

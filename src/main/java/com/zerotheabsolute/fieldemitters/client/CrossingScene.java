package com.zerotheabsolute.fieldemitters.client;

import com.mojang.authlib.GameProfile;
import com.mojang.math.Axis;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** A detached, render-only example. The figure, floor and field share the same world transform. */
final class CrossingScene {
  static final double CONTACT=1.38;
  private static final BlockState LAMP=Blocks.REDSTONE_LAMP.defaultBlockState();
  private static final BlockState LIT=LAMP.setValue(RedstoneLampBlock.LIT,true);
  private final Entity entity;
  private final boolean positive,flat;
  private final RuleProbe.Result result;
  private final int pulseTicks;
  private final double radius;
  private final double speed;

  CrossingScene(RuleProbe.Actor actor,RuleProbe.Result outcome,Direction move,boolean horizontal,int ticks) {
    positive=move.getAxisDirection()==Direction.AxisDirection.POSITIVE;
    flat=horizontal;
    result=outcome;
    pulseTicks=ticks;
    var level=Minecraft.getInstance().level;
    if(actor.category()==4) {
      var profile=actor.self()?Minecraft.getInstance().player.getGameProfile():
          new GameProfile(actor.identity(),"Visitor");
      var player=new RemotePlayer(level,profile);
      if(!actor.group().isEmpty())player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(FieldEmitters.BADGE.get()));
      else if(actor.self())player.setItemSlot(EquipmentSlot.OFFHAND,Minecraft.getInstance().player.getOffhandItem().copy());
      entity=player;
    } else if(actor.category()==8) {
      entity=new ItemEntity(level,0,0,0,actor.icon().copy());
    } else {
      var type=actor.type();
      // A saved sample may refer to a type with server-only construction or rendering requirements.
      if(actor.icon().is(FieldEmitters.TUNER.get())) {
        type=switch(actor.category()) {
          case 1 -> EntityType.ZOMBIE;case 2 -> EntityType.COW;case 32 -> EntityType.ARROW;
          default -> EntityType.MINECART;
        };
      }
      entity=type.create(level);
      if(entity instanceof Mob mob)mob.setBaby(actor.baby());
    }
    radius=entity==null?.48:Math.min(1,entity.getBbWidth()*.5+.17);
    speed=(3.32-radius)/(CONTACT-.16);
  }

  private double clearance() {return flat?.48:2*radius/speed;}

  private boolean signal(double t) {
    double complete=CONTACT+clearance();
    return result.contact()&&t>=CONTACT&&t<(result.blocked()?CONTACT+.29:complete)
        ||result.pulse()&&t>=complete&&t<complete+pulseTicks/20.;
  }

  private static void block(GuiGraphics g,BlockState state,int x,int y,int z) {
    var pose=g.pose();
    pose.pushPose();
    pose.translate(x,y,z);
    Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state,pose,g.bufferSource(),
        LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
    pose.popPose();
  }

  void draw(GuiGraphics g,int centerX,int centerZ,double plane,double t) {
    double dt=t-CONTACT;
    if(!flat) {
      for(int k=-4;k<=4;k++) {
        for(int i=-1;i<=1;i++) {
          var tile=i==0?Blocks.SMOOTH_STONE:Math.abs(k)==4?Blocks.POLISHED_DEEPSLATE:Blocks.STONE_BRICKS;
          block(g,tile.defaultBlockState(),centerX+i,-1,centerZ+k);
        }
      }
      for(int i=-2;i<=2;i+=4) {
        block(g,Blocks.POLISHED_DEEPSLATE.defaultBlockState(),centerX+i,-1,centerZ);
        block(g,signal(t)?LIT:LAMP,centerX+i,-1,centerZ-1);
        block(g,Blocks.MOSS_BLOCK.defaultBlockState(),centerX+i,-1,centerZ+1);
        if(centerX!=0) {
          block(g,Blocks.POLISHED_DEEPSLATE.defaultBlockState(),centerX+i/2*3,-1,centerZ);
          block(g,Blocks.POLISHED_DEEPSLATE.defaultBlockState(),centerX+i*2,-1,centerZ);
        }
      }
    } else {
      block(g,signal(t)?LIT:LAMP,centerX+3,0,centerZ+1);
    }
    if(entity==null)return;
    int sign=positive?1:-1;
    double elapsed=Math.max(0,t-.05);
    double run=elapsed<.22?elapsed*elapsed/.44:elapsed-.11;
    double remaining=6.60/speed-run;
    double distance=remaining<.11?3.28-speed*Math.pow(Math.max(0,remaining+.11),2)/.44:
        -3.32+speed*run;
    double impact=Math.max(0,dt);
    if(result.blocked()&&dt>=0)distance=-radius-.34*(1-Math.exp(-impact*9));
    double x=centerX+.5, y=0, z=centerZ+.5+sign*distance;
    if(flat) {
      z=centerZ+.5;
      double offset=result.blocked()?0:-Math.min(3,Math.max(0,dt)*5.);
      double travel=dt<0?Math.min(2.45,Math.max(0,-dt*3)):offset;
      if(result.blocked()&&dt>=0)travel=.1*Math.max(0,1-impact*4)*Math.sin(impact*12);
      y=positive?plane-entity.getBbHeight()-travel:plane+travel;
    }
    float partial=(float)(t*20%1);
    double stopping=result.blocked()?Math.max(0,Math.min(1,1-impact/.15)):
        Math.max(0,Math.min(1,(remaining+.11)/.22));
    double pace=flat?0:Math.min(1,elapsed/.22)*stopping;
    if(entity instanceof LivingEntity body) {
      float yaw=positive?0:180;
      body.yBodyRot=body.yBodyRotO=yaw;
      body.yHeadRot=body.yHeadRotO=yaw+(float)(Math.sin(t*2.4)*3);
      body.setYRot(yaw);body.yRotO=yaw;
      body.hurtTime=result.hit()&&dt>=0&&dt<.31?Math.max(1,(int)(8-dt*20)):0;
      float stride=(float)((3.32+(result.blocked()&&dt>=0?-radius:distance))*4);
      float swing=(float)(pace*speed*.2);
      // The renderer interpolates both speed and phase. Sample one continuous pose at this sub-tick.
      var walk=body.walkAnimation;
      walk.update(stride-partial*swing-walk.position(),1);
      walk.setSpeed(swing);
      walk.update(swing,1);
      if(body.hurtTime>0)y+=Math.sin(dt*10)*.13;
    } else if(entity.getType()==EntityType.ARROW) {
      entity.setYRot(positive?0:180);entity.yRotO=entity.getYRot();y+=1.1;
    }
    entity.tickCount=(int)(t*20);
    if(!flat) {
      var pose=g.pose();
      pose.pushPose();
      pose.translate(x,.018,z);
      pose.mulPose(Axis.XP.rotationDegrees(90));
      pose.scale(.01f,.01f,.01f);
      int half=(int)(radius*84);
      g.fill(-half,-half/2,half,half/2,0x4306111A);
      g.fill(-half*3/4,-half*3/4,half*3/4,half*3/4,0x3906111A);
      pose.popPose();
    }
    var dispatcher=Minecraft.getInstance().getEntityRenderDispatcher();
    dispatcher.setRenderShadow(false);
    try {
      dispatcher.render(entity,x,y,z,entity.getYRot(),partial,g.pose(),g.bufferSource(),LightTexture.FULL_BRIGHT);
    } finally {dispatcher.setRenderShadow(true);}
  }
}

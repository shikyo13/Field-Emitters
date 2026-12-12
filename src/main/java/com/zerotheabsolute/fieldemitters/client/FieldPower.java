package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zeromods.core.animation.EnergyColors;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.WeakHashMap;
import static com.zerotheabsolute.fieldemitters.client.SphereRenderer.*;

/** Visual fronts share a network origin. Gameplay continues to use the server's formation clock. */
final class FieldPower {
  private static final WeakHashMap<EmitterEntity,State> STATES=new WeakHashMap<>();
  private static final class State {
    int previous, color, pattern;
    double changed=-1000;
    State(int color,int pattern) { this.color=this.previous=color; this.pattern=pattern; }
  }

  record Sweep(int from, double dx, double dy, double dz, float distance, boolean dome) {
    float arrival(float x,float y,float z) {
      double r=dome ? Math.abs(y) : Math.sqrt((x+dx)*(x+dx)+(y+dy)*(y+dy)+(z+dz)*(z+dz));
      return Mth.clamp((float)((distance-r)*.54),0,1);
    }
  }

  static Sweep recolor(EmitterEntity e,float partial) {
    if (!e.controls.animation || FieldRenderClock.preview(e)) return null;
    var s=STATES.get(e);
    if (s==null) return null;
    double age=FieldRenderClock.time(e,partial)-s.changed;
    if (age<0 || age>42) return null;
    var delta=e.getBlockPos().subtract(e.root);
    return new Sweep(s.previous,delta.getX()-.5,delta.getY(),delta.getZ()-.5,
        (float)age*(e.isTower()?1.53f:3.75f),e.isTower());
  }

  static boolean motion() {
    int q=FieldVisuals.quality();
    return q==4?FieldConfig.MOVING_PARTS.get():q>=1;
  }

  static boolean nearby(EmitterEntity e,int distance) {
    return FieldRenderClock.preview(e) || e.getBlockPos().closerToCenterThan(
        Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(),distance);
  }

  static void render(EmitterEntity e,float partial,PoseStack pose,MultiBufferSource buffers) {
    if(!e.controls.animation) return;
    boolean preview=FieldRenderClock.preview(e);
    double now=FieldRenderClock.time(e,partial);
    int color=FieldVisuals.tint(e.controls,e.color);
    State state=STATES.get(e);
    if (state==null) {
      state=new State(color,e.controls.pattern);
      STATES.put(e,state);
    }
    if (state.color!=color || state.pattern!=e.controls.pattern) {
      state.previous=state.color;
      state.color=color;
      state.pattern=e.controls.pattern;
      state.changed=now;
    }
    float age=(float)(now-e.transition);
    boolean shortage="not_enough_energy_needs_fe_t".equals(e.operationStatus);
    boolean starving=e.networkDemand>0 && e.networkEnergy<e.networkDemand*60;
    boolean recharge=e.powered && now-state.changed<38;
    if (!motion() || (!e.isTower() && !recharge && !starving && age>38) || !nearby(e,48)) return;
    if (!e.powered && age>=38 && !shortage) return;
    int quality=preview?3:FieldVisuals.detail(e);
    if(quality==0) return;
    var m=pose.last().pose();
    float time=FieldRenderClock.phase(e,partial);
    float charge=e.powered ? Mth.clamp(age/14,0,1) : FieldShutdown.remaining(age);
    var v=FieldMaterial.edges(buffers);
    if (e.isTower() && charge>0 && nearby(e,36)) {
      boolean clearance=preview || e.getLevel().getBlockState(e.getBlockPos().above(TowerBlock.HEIGHT)).canBeReplaced();
      lens(v,m,color,time,charge,quality,starving,clearance);
    }
    Vec3 center=new Vec3(.5,e.isTower()?6.64:e.isRail()?.5:4.76,.5);
    if (shortage || starving && e.powered) {
      float p=Mth.frac(time/54);
      float flash=Mth.clamp(1-Math.abs(p-.16f)*7,0,1)+Mth.clamp(1-Math.abs(p-.47f)*9,0,1);
      if(flash>0 && nearby(e,22))
        orbit(v,m,center,.39f,0,0,0xFFA24B,.66f*flash,12);
    }
    if(!e.controls.visible) return;
    float delay=Math.min(14,(float)Math.sqrt(e.getBlockPos().distSqr(e.root))*.21f);
    float start=(float)(recharge?now-state.changed:age)-delay;
    if(start<0 || start>=23) return;
    float u=Mth.clamp(start/23,0,1);
    int highlight=EnergyColors.mix(color,0xFFFFFF,.74f);
    if(e.isTower()) {
      orbit(v,m,center,.35f+1.32f*u,(float)(u*Math.PI),0,highlight,.67f*(1-u),28);
      if(shortage && !e.powered) {
        for(int i=0;i<5;i++){
          double a=i*2.4;
          Vec3 pos=center.add(Math.cos(a)*u*.92,-u*u*(2.6+i*.54),Math.sin(a)*u*.92);
          ray(v,m,pos,pos.add(0,.26,0),0xFFAE56,.024f,(1-u)*.88f);
        }
      }
      return;
    }
    for(var link:e.links) {
      Vec3 end=Vec3.atLowerCornerOf(link.target().subtract(e.getBlockPos())).add(center);
      boolean forward=e.root.distSqr(link.target())>e.root.distSqr(e.getBlockPos());
      if(!e.powered) forward=!forward;
      Vec3 a=forward?center:end,b=forward?end:center;
      Vec3 p=a.lerp(b,u),trail=a.lerp(b,Math.max(0,u-.21));
      float light=Mth.sin(u*Mth.PI);
      ray(v,m,trail,p,color,.066f,.36f*light);
      ray(v,m,trail.lerp(p,.34),p,highlight,.023f,.97f*light);
      ray(v,m,p.add(0,-.086,0),p.add(0,.086,0),highlight,.039f,light);
    }
  }

  private static void lens(VertexConsumer v,Matrix4f m,int color,float t,float charge,int quality,boolean low,boolean clearance) {
    float turn=t*.041f*(low?.58f:1);
    int core=EnergyColors.mix(color,0xFFFFFF,.68f);
    double height=clearance ? 6.88+.50*charge : 6.62;
    Vec3 hub=new Vec3(.5,height+.061*Mth.sin(t*.057f),.5);
    if(clearance) {
      Vec3 mount=new Vec3(.5,6.98,.5);
      ray(v,m,mount,hub,core,.022f,charge*.91f);
      ray(v,m,mount,hub,color,.069f,charge*.25f);
      for(int j=0;j<4;j++) {
        double a=j*Math.PI*.5+turn;
        Vec3 tip=hub.add(.37*Math.cos(a),0,.37*Math.sin(a));
        ray(v,m,mount.add(.16*Math.cos(a),0,.16*Math.sin(a)),tip,color,.009f,charge*.39f);
      }
    }
    float r=.24f*charge;
    Vec3 top=hub.add(0,r*1.22,0),bottom=hub.add(0,-r*1.22,0);
    for(int i=0;i<6;i++) {
      double a=turn+i*Math.PI/3, b=a+Math.PI/3;
      Vec3 p=hub.add(r*Math.cos(a),0,r*Math.sin(a));
      Vec3 q=hub.add(r*Math.cos(b),0,r*Math.sin(b));
      float light=(.37f+.18f*Mth.cos(turn*2+i))*charge;
      quad(v,m,top,p,q,top,core,light);
      quad(v,m,bottom,q,p,bottom,color,light);
      ray(v,m,top,p,core,.009f,light);
    }
    int segments=quality>=2?28:16;
    orbit(v,m,hub,.37f,.56f,turn,color,charge*.79f,segments);
    if(quality>=2) orbit(v,m,hub,.43f,-.39f,-turn*.77f,core,charge*.67f,segments);
    for(int side=0;side<4;side++) {
      float a=side*Mth.HALF_PI;
      for(int j=0;j<2;j++) {
        float pct=Mth.frac(t*.016f+.5f*j+.08f*side);
        double radius=.32-.109*pct;
        var point=new Vec3(.5+Mth.sin(a)*radius,.65+5.54*pct,.5+Mth.cos(a)*radius);
        ray(v,m,point,point.add(0,.18,0),core,.024f,charge*Mth.sin(Mth.PI*pct)*.82f);
      }
    }
  }

  private static void orbit(VertexConsumer v,Matrix4f m,Vec3 center,float r,float tilt,float turn,
      int color,float light,int n) {
    float cos=Mth.cos(turn),sin=Mth.sin(turn),c=Mth.cos(tilt),s=Mth.sin(tilt);
    Vec3 last=center.add(cos*r,0,sin*r);
    for(int i=1;i<=n;i++){
      float a=i*Mth.TWO_PI/n,x=r*Mth.cos(a),y=r*Mth.sin(a);
      Vec3 p=center.add(cos*x-sin*y*c,y*s,sin*x+cos*y*c);
      if(i%(n/4)!=0) ray(v,m,last,p,color,.014f,light);
      last=p;
    }
  }
  private FieldPower() {}
}

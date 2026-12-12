package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zeromods.core.animation.EnergyColors;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.zerotheabsolute.fieldemitters.client.SphereRenderer.*;
import static com.zerotheabsolute.fieldemitters.client.SurfaceDetails.square;

/** A bounded set of deterministic trajectories. No particles, block changes or weather packets. */
final class FieldWeather {
  private static int remaining;
  private static final Vec3 CENTER=new Vec3(.5,0,.5), X=new Vec3(1,0,0), Y=new Vec3(0,1,0), Z=new Vec3(0,0,1);
  private static final int ICE=0xBDF5FF;
  private static final float[] COS=new float[13], SIN=new float[13];
  static {
    for(int i=0;i<=12;i++) {
      COS[i]=Mth.cos(Mth.TWO_PI*i/12);
      SIN[i]=Mth.sin(Mth.TWO_PI*i/12);
    }
  }

  static void begin() {
    remaining=budget(FieldVisuals.quality());
  }

  static int budget(int quality) {
    return switch(quality) {
      case 0 -> 0;
      case 1 -> 54;
      case 2 -> 164;
      case 3 -> 372;
      default -> FieldConfig.WEATHER_BUDGET.get();
    };
  }

  private static int take(int size) {
    int n=Math.min(size,remaining);
    remaining-=n;
    return n;
  }

  private static float hash(int i) {
    i ^= i>>>16;
    i *= 0x7feb352d;
    i ^= i>>>15;
    i *= 0x846ca68b;
    return ((i^(i>>>16)) & 0x00ffffff) / 16777216f;
  }

  private static void ring(VertexConsumer v,Matrix4f m,Vec3 p,Vec3 x,Vec3 y,
      double r,int color,float a,boolean fine) {
    Vec3 outer=p.add(x.scale(r+.013)),inner=p.add(x.scale(Math.max(0,r-.013)));
    for(int k=fine?1:2;k<=12;k+=fine?1:2) {
      Vec3 axis=x.scale(COS[k]).add(y.scale(SIN[k]));
      Vec3 q=p.add(axis.scale(r+.013)), b=p.add(axis.scale(Math.max(0,r-.013)));
      quad(v,m,outer,q,b,inner,color,a);
      outer=q; inner=b;
    }
  }

  static void shell(EmitterEntity e,VertexConsumer v,Matrix4f m,float partial,float alpha,
      DomeTerrain.Profile terrain) {
    if ((!e.controls.weather && !e.controls.environment) || !e.controls.animation) return;
    boolean preview=FieldRenderClock.preview(e);
    if(!preview && remaining==0) return;
    var level=Minecraft.getInstance().level;
    if(level==null) return;
    var eye=preview ? new Vec3(8,10,28) : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(SphereField.center(e));
    int r=e.controls.sphereRadius;
    if (eye.lengthSqr()>(r+52)*(r+52)) return;
    int q=FieldVisuals.detail(e);
    if(q==0) return;
    var top=e.getBlockPos().above(r);
    float rain=e.controls.weather?(preview?1:level.getRainLevel(partial)):0;
    int hue=FieldVisuals.tint(e.controls,e.color);
    boolean ambient=e.controls.environment;
    boolean wet=!preview && level.getFluidState(top).isSource();
    boolean exposed=preview || level.dimensionType().hasSkyLight() && level.canSeeSky(top);
    if (!preview && (wet || !level.dimensionType().hasSkyLight())) rain=0;
    if (!ambient && rain<=.02f) return;
    boolean storm=rain>.02f;
    if (!storm && ambient) {
      hue=preview?0x89F8DE:level.dimension()==Level.NETHER?0xFF793F:level.dimension()==Level.END?0xD993FF:
          wet?0x4DEFE8:!exposed?0x74EAFF:level.getBiome(top).value().getBaseTemperature()>1?0xFFD384:
          level.getBiome(top).value().coldEnoughToSnow(top)?0xC9E4FF:
          EnergyColors.mix(hue,level.getBiome(top).value().getGrassColor(top.getX(),top.getZ()),.47f);
    }
    float flash=!preview && level.getSkyFlashTime()>0 && storm?.37f:0;
    int count=preview?Math.min(FieldRenderClock.previewWeather,storm?164:32):take(storm?Math.min(q==3?278:q==2?118:44,2*r*r):q*13);
    double clock=FieldRenderClock.time(e,partial)/20;
    int seed=(int)e.getBlockPos().asLong()^e.getBlockPos().getX()*3329;
    boolean inside=eye.lengthSqr()<r*r;
    var column=new BlockPos.MutableBlockPos();
    for(int i=0;i<count;i++) {
      int id=seed+i*9949;
      float bias=hash(id),f=hash(id+41);
      double cycle=storm?2.21+.81*f:4+3*f;
      double tick=clock/cycle+hash(id+81);
      float t=(float)(Mth.frac(tick)*cycle);
      int key=id+((int)tick)*7321;
      float az=hash(key+11)*Mth.TWO_PI;
      float alt=(float)Math.asin(Math.sqrt(.028+.97*hash(key+67)));
      if(!storm) alt+=.09f*t-.34f;
      float sin=Mth.sin(az), cos=Mth.cos(az), h=Mth.cos(alt);
      Vec3 n=new Vec3(sin*h,Mth.sin(alt),cos*h);
      Vec3 p=CENTER.add(n.scale(r+.022));
      if(terrain!=null && p.y<terrain.height(p.x,p.z)+.1) continue;
      boolean front=eye.dot(n)>r;
      if (!inside && !front && (q<3 || bias<.65f)) continue;
      float power=alpha*(.43f+.56f*bias)*(front||inside?1:.29f);
      Vec3 a=new Vec3(cos,0,-sin), b=n.cross(a);
      if(!storm) {
        float light=power*Mth.sin(Mth.PI*(float)Mth.frac(tick));
        Vec3 tail=p.subtract(b.scale(.19+.54*f));
        ray(v,m,tail,p,hue,.014f,light*.52f);
        square(v,m,p,a,b,.034+.044*bias,hue,light);
        square(v,m,p,a,b,.18,hue,light*.14f);
        continue;
      }
      column.set(e.getBlockPos().getX()+p.x,e.getBlockPos().getY()+p.y+.21,e.getBlockPos().getZ()+p.z);
      if(!preview && (!level.hasChunkAt(column) || !level.canSeeSky(column))) continue;
      var kind=preview?Biome.Precipitation.RAIN:level.getBiome(column).value().getPrecipitationAt(column);
      if(kind==Biome.Precipitation.NONE) continue;
      power*=rain;
      if(kind==Biome.Precipitation.SNOW) {
        double size=(.035f+.081f*bias)*(.51f+n.y);
        float fade=power*Math.min(1,(float)(cycle-t)*1.72f);
        Vec3 spot=t<.67?p.add(.12*Math.cos(7*t),(.67-t)*1.7,0):p;
        square(v,m,spot,a,b,size,0xF6FDFF,fade);
        if(q>1)square(v,m,spot,a,b,size*2.5,ICE,fade*.21f);
        continue;
      }
      t-=.48f;
      if(t<0) {
        Vec3 start=p.add(-1.53*t,-21*t,.4*t);
        ray(v,m,start,start.add(.045,.64,-.012),ICE,.011f,power*.61f);
        continue;
      }
      if(t<.49) {
        float fade=power*(1-t*2.03f);
        double radius=(.28+.49*bias)*(1-Math.exp(-5*t));
        ring(v,m,p,a,b,radius,ICE,fade,q>=2);
        square(v,m,p,a,b,.045+.043*f,0xFFFFFF,fade);
        if(q>1) square(v,m,p,a,b,.14,ICE,fade*.27f);
        if(q>1 && t<.25 && f>.52) {
          for(int k=0;k<12;k+=4) {
            Vec3 bead=p.add(a.scale(COS[k]*t*2.2)).add(b.scale(SIN[k]*t*2.2))
                .add(n.scale(t*(3.6-t*14)));
            square(v,m,bead,a,b,.027,ICE,fade);
          }
        }
      }
      if(f<.38 || t<.10 || t>1.77) continue;
      float slide=(2.91f+4*bias)*(t-.1f)*(t-.1f);
      float fade=power*Math.min(1,Math.min(5*t,1.77f-t));
      float angle=alt-slide/r;
      if(angle<0) continue;
      int segments=q==3?5:3;
      Vec3 last=null;
      for(int k=0;k<=segments;k++) {
        float pct=(float)k/segments;
        float d=Math.max(0,slide-(1.61f+bias)*(1-pct));
        float lat=alt-d/r, turn=az+.009f*Mth.sin(1.6f*d+31*bias);
        double span=Mth.cos(lat)*(r+.026);
        Vec3 next=new Vec3(.5+Mth.sin(turn)*span,Mth.sin(lat)*(r+.026),.5+Mth.cos(turn)*span);
        if (terrain!=null && next.y<terrain.height(next.x,next.z)+.04) break;
        if(last!=null && next.distanceToSqr(last)>.0001)
          ray(v,m,last,next,ICE,.012f,pct*fade*.86f);
        if(k==segments) {
          square(v,m,next,a,b,.041+.024*f,0xE0FDFF,fade);
          if(q>1)square(v,m,next,a,b,.116,ICE,.2f*fade);
        }
        last=next;
      }
    }
    if(flash>0) {
      var crown=CENTER.add(0,r+.04,0);
      for(int i=0;i<8;i++) {
        Vec3 prev=crown;
        for (int k=1;k<10;k++) {
          float u=Mth.TWO_PI*i/8+hash(i*31+k)*.35f;
          Vec3 next=CENTER.add(new Vec3(Mth.sin(u)*Mth.sin(.14f*k),Mth.cos(.14f*k),Mth.cos(u)*Mth.sin(.14f*k)).scale(r+.06));
          ray(v,m,prev,next,ICE,.037f,flash*alpha);
          prev=next;
        }
      }
    }
  }

  static void plane(EmitterEntity e,EmitterEntity.Link l,VertexConsumer v,Matrix4f m,
      float partial,float alpha) {
    if (!e.controls.weather || !e.controls.animation) return;
    boolean preview=FieldRenderClock.preview(e);
    if(!preview && remaining<=0) return;
    Level level=e.getLevel();
    float rain=preview?1:level.getRainLevel(partial);
    if (rain<=.02 || !preview && e.renderBounds().distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())>1600) return;
    boolean flat=l.normal()==Direction.Axis.Y;
    Vec3 axis=new Vec3(l.dx(),l.dy(),l.dz());
    Vec3 across=Vec3.atLowerCornerOf(l.across().getNormal());
    int amount=preview?Math.min(8,FieldRenderClock.previewWeather):take(Math.min(36,1+l.length()*l.width()/4));
    Vec3 origin=l.origin(e.getBlockPos()).subtract(Vec3.atLowerCornerOf(e.getBlockPos()));
    double seconds=FieldRenderClock.time(e,partial)/20;
    for (int i=0;i<amount;i++) {
      int key=e.getBlockPos().hashCode()+157*i;
      double x=.15+hash(key+31)*(l.length()-.3);
      float t=(float)Mth.frac(seconds*.68+hash(key+2));
      Vec3 p=origin.add(axis.scale(x));
      if (l.rail()) p=p.add(across.scale((flat?hash(key+9):across.y>0?1:0)*l.width()-.5));
      else p=new Vec3(p.x,l.ground()[(int)Math.round(x)]-e.getBlockPos().getY()+4.94,p.z);
      BlockPos cell=BlockPos.containing(p.add(Vec3.atLowerCornerOf(e.getBlockPos())).add(0,.26,0));
      if (!preview && !level.canSeeSky(cell)) continue;
      var kind=preview?Biome.Precipitation.RAIN:level.getBiome(cell).value().getPrecipitationAt(cell);
      if(kind==Biome.Precipitation.NONE) continue;
      float light=alpha*rain*(1-t)*.83f;
      if (kind==Biome.Precipitation.SNOW) {
        square(v,m,p,X,flat?Z:Y,.055,0xFFFFFF,light);
      } else if (flat) {
        if(t<.52) ring(v,m,p,X,Z,Math.min(.32,.78*t),ICE,light,true);
      } else {
        Vec3 tip=p.subtract(0,Math.min(l.rail()?l.width():5,5*t*t),0);
        ray(v,m,tip.add(0,Math.min(5*t*t,.46),0),tip,ICE,.012f,light);
        square(v,m,tip,axis,Y,.037,ICE,light);
      }
    }
  }

  private FieldWeather() {}
}

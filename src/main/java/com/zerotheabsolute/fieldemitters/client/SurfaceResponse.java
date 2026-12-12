package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.WeakHashMap;

/** Sampled in projector coordinates. Resolves directly from the clock, including after a pause. */
final class SurfaceResponse {
  private static final Map<EmitterEntity, Long> HEARD = new WeakHashMap<>();
  private final EmitterEntity e;
  private final double now;
  private final boolean planar;
  private final Vec3 feet;

  static boolean active(EmitterEntity e, double time) {
    var marks = e.activity.marks();
    return !marks.isEmpty() && time - marks.get(marks.size()-1).time() < 19;
  }

  static SurfaceResponse of(EmitterEntity e, float partial) {
    double now = FieldRenderClock.time(e,partial);
    if (!active(e,now) && !e.controls.approach && (e.isTower() || e.impactWaves.isEmpty())) return null;
    return new SurfaceResponse(e,now);
  }

  private SurfaceResponse(EmitterEntity e, double now) {
    this.e=e;
    this.now=now;
    planar=!e.isTower();
    var player=Minecraft.getInstance().player;
    feet=player==null || FieldRenderClock.preview(e) || !e.controls.approach ? null :
        player.position().subtract(Vec3.atLowerCornerOf(e.getBlockPos()));
    if (e.controls.sounds && e.controls.passageSound && !FieldRenderClock.preview(e)
        && (!FieldConfig.CLIENT_SPEC.isLoaded() || !FieldConfig.QUIET_CROSSINGS.get())) {
      var last=HEARD.getOrDefault(e,-1000L);
      for (var mark:e.activity.marks()) {
        if (mark.type()!=FieldActivity.OPEN || now-mark.time()>5 || mark.time()<=last) continue;
        HEARD.put(e,mark.time());
        if (mark.time()-last>13) {
          var p=e.getBlockPos();
          e.getLevel().playLocalSound(p.getX()+mark.x(),p.getY()+mark.y(),p.getZ()+mark.z(),
              MechanicalSounds.PASSAGE.get(),SoundSource.BLOCKS,.32f,1.03f,false);
        }
        break;
      }
    }
  }

  // Bits 0..7 are the passage mask, bits 8..15 are local surface energy.
  int sample(double x,double y,double z) {
    float open=0, power=0;
    if (feet!=null) {
      double dx=x-feet.x, dy=y-feet.y, dz=z-feet.z;
      float proximity=(float)Math.max(0,1-(dx*dx+dy*dy+dz*dz)/18.);
      power=.43f*proximity*proximity;
    }
    var marks=e.activity.marks();
    for(int i=0;i<marks.size();i++) {
      var m=marks.get(i);
      float age=(float)(now-m.time());
      if (age<0 || age>=19) continue;
      double dx=m.x()-x, dy=m.y()-y, dz=m.z()-z;
      double r2=dx*dx+dz*dz;
      if(m.type()==FieldActivity.OPEN) {
        double d=r2*.66 + dy*dy*.29;
        if(d>2.1) continue;
        float ease=Mth.clamp((14-age)/8,0,1);
        float radius=Math.min(1,.52f+age*.25f)*ease*ease*(3-2*ease);
        open=Math.max(open,Mth.clamp((float)(radius*1.6-d)*1.23f,0,1));
      } else if(Math.abs(dy)<.27 && r2<10) {
        boolean landing=m.type()==FieldActivity.LAND;
        double delta=(Math.sqrt(r2)-age*(landing?.145:.083))*(landing?3.7:5.7);
        float left=1-age/19;
        power=Math.max(power,(float)((landing?1:.74)*left*left/(1+delta*delta)));
      }
    }
    if (planar) {
      var pos=e.getBlockPos();
      for (int i=0;i<e.impactWaves.size();i++) {
        var wave=e.impactWaves.get(i);
        float age=(float)(now-wave.time());
        if (age<0 || age>=30) continue;
        double d=wave.position().distanceToSqr(x+pos.getX(),y+pos.getY(),z+pos.getZ());
        float strength=wave.strength();
        float envelope=1-age/30;
        if (d<8) power=Math.max(power,(float)(strength*envelope*envelope/(1+d*2.5/strength)));
      }
    }
    return Math.round(open*255) | Math.round(Math.min(1,power)*255)<<8;
  }
}

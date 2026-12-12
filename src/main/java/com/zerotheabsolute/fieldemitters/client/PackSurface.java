package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.animation.EnergyColors;
import com.zerotheabsolute.fieldemitters.EmitterEntity;
import net.minecraft.util.Mth;

/** Vertex-sampled material when a graphics pack owns the fragment program. */
final class PackSurface {
  private final int id, color, accent;
  private final float phase, intensity;
  private final boolean shell, strokes;
  int rgb;

  boolean hasTraces() { return shell && strokes; }

  // A shared corner has the same incidence, response and tint in each adjacent face.
  // Keep full alpha precision and invalidate on every draw, including preview draws.
  static final class Samples {
    final float[] alpha;
    final int[] rgb;

    Samples(int count) {
      alpha = new float[count];
      rgb = new int[count];
    }

    void reset() { java.util.Arrays.fill(alpha, -1); }
  }

  PackSurface(EmitterEntity e, int phase, int color, int accent) {
    id=e.controls.pattern;
    this.phase=phase*(Mth.TWO_PI/32768);
    intensity=FieldVisuals.intensity(e.controls);
    shell=e.isTower();
    strokes = shell ? ShellTraces.supports(id) : PlanarDetails.supports(id, true);
    this.color=color;
    this.accent=accent;
  }

  private static float bell(float x) { return (float)Math.exp(-x*x); }

  float sample(float u,float v,float w,float facing,float hit,float front) {
    float t=phase;
    float rim=1-Math.abs(facing);
    float detail=.0f;
    float base=.06f+rim*rim*.19f;
    rgb=color;
    if (strokes) {
      // Fine shapes are drawn separately. Keep the soft response underneath them.
      if (id == FieldVisuals.STARS) {
        rgb = EnergyColors.mix(0x6861DA, color, .39f);
        detail = .05f;
      }
      if (!shell) hit *= .46f;
    } else {
      float a = shell ? (float)Math.asin(Mth.clamp(v,-1,1)) : v*.34f;
      float x = shell ? (float)Math.atan2(u,w) : u*.41f;
      switch(id) {
        case 4,10 -> {
          detail=.11f*bell((Mth.sin(x*3+a*6-t*7)-1)*7);
          if(id==10)rgb=EnergyColors.mix(color,0xFF84EA,.43f+.35f*Mth.sin(x*7+t*2));
        }
        case 5 -> {
          float f=x+.052f*Mth.cos(5*x+7*t)+.018f*Mth.sin(12*x-t*13);
          float r=a-.82f-.14f*Mth.sin(3*f-t*4)-.09f*Mth.cos(5*f+t*6)+hit*.32f;
          if (!shell) r -= .84f * Mth.floor(r/.84f + .5f);
          detail=(.52f*bell(r*10)+.25f*bell((r-.17f)*7)+.19f*bell((r+.31f)*12))
              *(.84f+.16f*Mth.sin(x*(shell ? 38 : 15)+t*4));
          if (!shell) detail *= Mth.clamp((.42f-Math.abs(r))*10,0,1);
          rgb=EnergyColors.mix(color,accent,Mth.clamp(r*3+.21f,0,1));
        }
        case 6 -> {rgb=0x817CFF;detail=.05f;}
        case 7,15 -> {
          if (shell) {
            float n=Mth.sin(x*7+t*3+Mth.sin(a*11-t*4))+Mth.cos(a*9+t*4+Mth.sin(x*4));
            detail=bell(n*3)*(id==15?.43f:.16f);
          } else {
            // Broader crests survive interpolation on the coarser planar mesh.
            boolean ocean = id == FieldVisuals.OCEAN;
            float d = ocean ? a*5 + .63f*Mth.sin(x*3+t*4) : a*6;
            float n = Mth.sin(x*4+t*3+.54f*Mth.sin(d-t*4)) + Mth.cos(d+t*4+.49f*Mth.sin(x*3));
            detail = bell(n*1.22f)*(ocean ? .32f : .16f);
            if (ocean) rgb = EnergyColors.mix(color, 0xB7F6FF, .36f*bell(n*2));
          }
        }
        case 11 -> {
          base = .51f;
          rgb = EnergyColors.mix(0x07041C,color,rim*rim);
          if (!shell) {
            float arc = .5f + .5f*Mth.sin(24*rim - t*12 + x*3 - a*2);
            rgb = EnergyColors.mix(rgb,accent,rim*arc*arc*.56f);
          }
        }
        case 14 -> base=.012f;
        case 16 -> {rgb=EnergyColors.mix(color,0xFFF27F,.8f);detail=.08f*bell(6*Mth.sin(x*8+t*7))*bell(Mth.sin(a*11)*4);}
        default -> {}
      }
    }
    rgb=EnergyColors.mix(rgb,0xFFFFFF,Math.min(.81f,hit*.47f+front*.52f+detail*.49f));
    return Mth.clamp((base+detail+hit*.63f+front*.54f)*intensity,0,.95f);
  }
}

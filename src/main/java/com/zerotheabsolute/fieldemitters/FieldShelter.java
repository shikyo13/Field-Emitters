package com.zerotheabsolute.fieldemitters;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Only precipitation queries see these roofs. Plants and skylight still see the normal heightmap. */
public final class FieldShelter {
  private static final class Roof extends WeakReference<EmitterEntity> {
    Roof(EmitterEntity e) { super(e); }
  }
  private static volatile Roof[] active = new Roof[0];

  static void update(EmitterEntity e) {
    boolean enabled=e.getLevel()!=null && e.controls.shelter && e.powered && !e.isRemoved()
        && (e.isTower() || e.isRail()) && FieldSpace.at(e).isWorld();
    if (e.registeredShelter == enabled) return;
    synchronized (FieldShelter.class) {
      Roof[] old = active;
      Roof[] next = new Roof[old.length + (enabled ? 1 : 0)];
      int n=0;
      for (var entry:old) {
        var previous=entry.get();
        if (previous!=null && previous!=e) next[n++]=entry;
      }
      if (enabled) next[n++]=new Roof(e);
      e.registeredShelter=enabled;
      active=n==next.length?next:Arrays.copyOf(next,n);
    }
  }

  public static boolean covers(Level level, BlockPos pos) {
    return surface(level, pos.getX(), pos.getZ(), pos.getY()) > pos.getY();
  }

  public static int surface(Level level, int x, int z, int ground) {
    for (var entry:active) {
      var e=entry.get();
      if (e==null || e.getLevel()!=level || e.isRemoved() || !e.powered || !e.controls.shelter) continue;
      BlockPos p=e.getBlockPos();
      int dx=x-p.getX(), dz=z-p.getZ();
      if (e.isTower()) {
        int r=e.controls.sphereRadius;
        if (Math.abs(dx)>r || Math.abs(dz)>r || !SphereField.formed(e)) continue;
        int y2=r*r-dx*dx-dz*dz;
        if (y2>0) ground=Math.max(ground,p.getY()+(int)Math.ceil(Math.sqrt(y2)));
      } else if (e.isRail() && p.getY()+1>ground) {
        for (var l:e.links) {
          if (l.normal()!=Direction.Axis.Y) continue;
          int along=dx*l.dx()+dz*l.dz();
          if (along<0 || along>l.length()) continue;
          Direction axis=l.across();
          int across=dx*axis.getStepX()+dz*axis.getStepZ();
          if (across<0 || across>=l.width()) continue;
          if (level.getGameTime()-e.transition>=e.formationTicks(l,along,across))
            ground=Math.max(ground,p.getY()+1);
        }
      }
    }
    return ground;
  }

  private FieldShelter() {}
}

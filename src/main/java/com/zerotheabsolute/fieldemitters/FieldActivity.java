package com.zerotheabsolute.fieldemitters;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Short-lived, anonymous marks. These are sent only to viewers tracking the projector. */
public final class FieldActivity {
  public static final int OPEN = 0, STEP = 1, LAND = 2;
  private static final int CAP = 12;
  public record Mark(double x, double y, double z, int type, long time) {}
  private final List<Mark> marks = new ArrayList<>();
  private boolean changed;
  private long sent = -1000;
  public final List<Mark> marks() { return marks; }

  // Visual queries must never fire a second passage event or consume a credential.
  static boolean blocked(EmitterEntity e, ControlSettings s, Entity entity, Direction direction, Direction inward) {
    Boolean result = ScriptPassage.cached(e, entity, direction);
    if (result != null) return result;
    return FieldBlock.blockedByRules(e, s, entity, direction, inward);
  }

  // Server only. A mark can expire while a player is still standing in the field.
  private record Contact(UUID player, BlockPos target) {}
  private final Map<Contact, Long> passages = new HashMap<>();

  void passage(EmitterEntity e, Entity player, BlockPos target, Vec3 point, long now) {
    var previous = passages.put(new Contact(player.getUUID(), target), now);
    if (previous == null || previous > now || now - previous > (e.isTower() ? 1 : 2))
      mark(e, point, OPEN, now);
  }

  private void mark(EmitterEntity e, Vec3 point, int type, long now) {
    double x = point.x - e.getBlockPos().getX(), y = point.y - e.getBlockPos().getY();
    double z = point.z - e.getBlockPos().getZ();
    for (int i = marks.size()-1; i >= 0; i--) {
      Mark m = marks.get(i);
      if ((type == OPEN) != (m.type == OPEN)) continue;
      double dx = m.x-x, dy = m.y-y, dz = m.z-z;
      double d = dx*dx + dy*dy + dz*dz;
      if (type == OPEN && d < .7) {
        if (now - m.time < 4) return;
        marks.remove(i);
        break;
      }
      if (type != OPEN && (d < .22 || (now - m.time < 5 && d < 3.24))) return;
    }
    if (marks.size() >= CAP) marks.remove(0);
    marks.add(new Mark(x, y, z, type, now));
    changed = true;
  }

  void tick(ServerLevel level, EmitterEntity e, long now) {
    if (!marks.isEmpty()) marks.removeIf(m -> !e.powered || now < m.time || now - m.time >= 19);
    if (!e.powered) { passages.clear(); changed = false; return; }
    boolean planarScan = !e.isTower() && (now + e.getBlockPos().asLong()) % 2 == 0;
    if (planarScan && (e.controls.passage || e.controls.footsteps) && !e.links.isEmpty()) {
      for (var player : level.players()) {
        if (player.isSpectator() || !player.isAlive()) continue;
        var space=FieldSpace.at(e);
        if (space.isWorld()) {
          double reach=FieldConfig.maxConnectionDistance()+3;
          if (Math.abs(player.getX()-e.getBlockPos().getX())>reach
              || Math.abs(player.getZ()-e.getBlockPos().getZ())>reach) continue;
        }
        Vec3 center = space.local(player.getBoundingBox().getCenter());
        var pos = e.getBlockPos();
        for (var link : e.links) {
          var axis = link.normal();
          boolean floor = axis == Direction.Axis.Y;
          double side = center.get(axis)-axis.choose(pos.getX(),pos.getY(),pos.getZ())
              -(floor && !link.centered()?1:.5);
          double extent = (floor ? player.getBbHeight() : player.getBbWidth())*.5;
          if (Math.abs(side) > extent + .26) continue;
          Vec3 origin = link.origin(pos);
          int i = (int)Math.floor(.5 + (center.x-origin.x)*link.dx() +
              (center.y-origin.y)*link.dy() + (center.z-origin.z)*link.dz());
          int gap = link.rail() ? 0 : 1;
          if (i < gap || i > link.length()-gap) continue;
          int cross = link.rail() ? link.crossIndex(pos, center) : 0;
          if (cross < 0 || cross >= link.width() ||
              !link.rail() && (center.y < link.ground()[i] || center.y > link.ground()[i]+5)) continue;
          if (now - e.transition < e.formationTicks(link, i, center)) continue;
          var movement = FieldContact.movement(e, link, player, center);
          boolean stops = blocked(e, e.settings(link), player, movement, link.inward());
          if (!stops && e.controls.passage) {
            passage(e, player, link.target(), center.with(axis,origin.get(axis)), now);
          } else if (stops && floor && e.controls.footsteps && side > 0 && side-extent < .09) {
            if (player.getDeltaMovement().y < -.23 || player.fallDistance > 1.2)
              mark(e, center.with(axis,origin.y), LAND, now);
            else if (player.onGround() && (Math.abs(player.getX()-player.xo) + Math.abs(player.getZ()-player.zo) > .025
                || player.getDeltaMovement().horizontalDistanceSqr() > .0006))
              mark(e, center.with(axis,origin.y), STEP, now);
          }
        }
      }
    }
    // SphereField has already sampled this tick. Never prune on a skipped wall scan.
    if (!passages.isEmpty() && (e.isTower() || planarScan))
      passages.values().removeIf(last -> last != now);
    if (changed && (now - sent >= 3 || now < sent)) {
      changed = false;
      sent = now;
      e.activityChanged = true;
    }
  }

  void write(CompoundTag t) {
    if (marks.isEmpty()) return;
    int[] data = new int[marks.size()*5];
    int i = 0;
    for (var m : marks) {
      data[i++] = (int)Math.round(m.x*256);
      data[i++] = (int)Math.round(m.y*256);
      data[i++] = (int)Math.round(m.z*256);
      data[i++] = m.type;
      data[i++] = (int)(m.time-sent);
    }
    t.putIntArray("FieldMarks",data);
    t.putLong("FieldMarkClock",sent);
  }

  void read(CompoundTag t) {
    marks.clear();
    if (!t.contains("FieldMarks")) return;
    int[] data = t.getIntArray("FieldMarks");
    long base = t.getLong("FieldMarkClock");
    for (int i=0; i+4<data.length && i<CAP*5; i+=5)
      marks.add(new Mark(data[i]/256.,data[i+1]/256.,data[i+2]/256.,data[i+3],base+data[i+4]));
  }
}

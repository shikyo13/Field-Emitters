package com.zerotheabsolute.fieldemitters;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

public final class FieldNetwork {
  private static final Map<Level, Set<BlockPos>> KNOWN = new WeakHashMap<>();
  private static final Set<Level> TOPOLOGY_DIRTY = Collections.newSetFromMap(new WeakHashMap<>());
  private static final Map<Level, Set<BlockPos>> SIMULATING = new WeakHashMap<>();

  static void setEnabled(EmitterEntity emitter, boolean enabled) {
    // A completed shutdown drops its links. Restore them on the next simulation tick.
    if (enabled && !emitter.enabled && emitter.getLevel() instanceof ServerLevel level)
      TOPOLOGY_DIRTY.add(level);
    emitter.enabled = enabled;
  }

  static void removed(EmitterEntity e) {
    if (e.getLevel() instanceof ServerLevel level) TOPOLOGY_DIRTY.add(level);
  }

  public static void add(EmitterEntity e) {
    if (KNOWN.computeIfAbsent(e.getLevel(), k -> new HashSet<>()).add(e.getBlockPos()))
      TOPOLOGY_DIRTY.add(e.getLevel());
  }

  public static List<EmitterEntity> connected(EmitterEntity seed) {
    return connected(seed, true);
  }

  public static List<EmitterEntity> configurable(EmitterEntity seed) {
    return connected(seed, true);
  }

  /**
   * Connected emitters from the last rebuild, at most half a second old. Collision and sensor
   * queries run many times per tick, so they read this cache instead of searching again.
   */
  public static List<EmitterEntity> members(EmitterEntity seed) {
    var cached = seed.network;
    if (cached != null && cached.contains(seed)) return cached;
    return connected(seed);
  }

  private static List<EmitterEntity> connected(EmitterEntity seed, boolean includeDisabled) {
    if (seed.getLevel() == null) return List.of(seed);
    return connected(seed, loaded(seed.getLevel()), includeDisabled);
  }

  private static List<EmitterEntity> connected(EmitterEntity seed, List<EmitterEntity> all,
      boolean includeDisabled) {
    return com.zeromods.core.network.NetworkTraversal.connected(seed,
        e -> e.getBlockPos(), e -> neighbors(e, all, includeDisabled));
  }

  public static List<EmitterEntity> loaded(Level l) {
    List<EmitterEntity> result = new ArrayList<>();
    var set = KNOWN.get(l);
    if (set == null) return result;
    var active = new HashSet<BlockPos>();
    for (var iterator = set.iterator(); iterator.hasNext();) {
      var p = iterator.next();
      if (!l.hasChunkAt(p)) { iterator.remove(); continue; }
      if (l instanceof ServerLevel server
          && !server.getChunkSource().isPositionTicking(net.minecraft.world.level.ChunkPos.asLong(p))) continue;
      if (l.getBlockEntity(p) instanceof EmitterEntity e) result.add(e);
      else iterator.remove();
    }
    if (l instanceof ServerLevel server) {
      // Chunk loading is incremental. Retain the saved group until its connections can be
      // evaluated together, rather than treating an unloaded partner as a removed block.
      var waiting = new HashSet<BlockPos>();
      var available = new HashSet<BlockPos>();
      result.forEach(e -> available.add(e.getBlockPos()));
      for (var e : result)
        if (waitingForEmitter(server, e.root, available)
            || e.links.stream().anyMatch(link -> waitingForEmitter(server, link.target(), available)))
          waiting.add(e.root);
      result.removeIf(e -> waiting.contains(e.root));
    }
    result.forEach(e -> active.add(e.getBlockPos()));
    if (!active.equals(SIMULATING.put(l, active))) TOPOLOGY_DIRTY.add(l);
    return result;
  }

  private static boolean waitingForEmitter(ServerLevel level, BlockPos pos, Set<BlockPos> available) {
    if (!level.getChunkSource().isPositionTicking(net.minecraft.world.level.ChunkPos.asLong(pos))) return true;
    // A ticking chunk can precede its block entities' onLoad callbacks by one tick.
    return !available.contains(pos) && level.getBlockEntity(pos) instanceof EmitterEntity;
  }

  private static List<EmitterEntity> neighbors(EmitterEntity a, List<EmitterEntity> all) {
    return neighbors(a, all, false);
  }

  private static List<EmitterEntity> neighbors(
      EmitterEntity a, List<EmitterEntity> all, boolean includeDisabled) {
    if (a.isTower()) return java.util.List.of();
    if (a.isRail()) return railNeighbors(a, all, includeDisabled);
    List<EmitterEntity> found = new ArrayList<>();
    for (Direction d : Direction.Plane.HORIZONTAL) {
      var best = nearest(a, all, d);
      // Links are mutual: both posts must choose each other and the ground must trace both ways.
      // Otherwise stacked or offset posts could produce one-directional links, and a group
      // would look different depending on which post it was traversed from.
      if (best != null
          && (includeDisabled || best.enabled && a.enabled)
          && nearest(best, all, d.getOpposite()) == a
          && trace(a, best) != null
          && trace(best, a) != null) found.add(best);
    }
    return found;
  }

  /** The closest post in one direction, preferring the closest height when posts are stacked. */
  private static EmitterEntity nearest(EmitterEntity a, List<EmitterEntity> all, Direction d) {
    EmitterEntity best = null;
    int distance = FieldConfig.maxConnectionDistance() + 1, rise = Integer.MAX_VALUE;
    for (var b : all) {
      if (b == a || b.isTower() || b.isRail() || !Objects.equals(a.owner, b.owner)) continue;
      int x = b.getBlockPos().getX() - a.getBlockPos().getX(),
          z = b.getBlockPos().getZ() - a.getBlockPos().getZ(),
          dy = Math.abs(b.getBlockPos().getY() - a.getBlockPos().getY());
      int n = x * d.getStepX() + z * d.getStepZ();
      if (n <= 0 || n > FieldConfig.maxConnectionDistance() || x != n * d.getStepX() || z != n * d.getStepZ() || dy > 8) continue;
      if (n < distance || (n == distance && dy < rise)) {
        best = b;
        distance = n;
        rise = dy;
      }
    }
    return best;
  }

  /**
   * The facing of this span that points into the enclosed area, found by stepping half a block off
   * the middle of the span and testing that point against the ring. A ray test rather than an
   * averaged centre, so it stays correct where the ring bends back on itself.
   */
  private static Direction inward(EmitterEntity e, EmitterEntity.Link link, GroupGeometry group) {
    double midX = (e.getBlockPos().getX() + link.target().getX()) / 2.0 + .5;
    double midZ = (e.getBlockPos().getZ() + link.target().getZ()) / 2.0 + .5;
    if (link.normal() == Direction.Axis.X)
      return enclosed(group, midX + PROBE_OFFSET, midZ) ? Direction.EAST : Direction.WEST;
    return enclosed(group, midX, midZ + PROBE_OFFSET) ? Direction.SOUTH : Direction.NORTH;
  }

  /** Whether a point lies inside the ring, by counting the spans a ray along positive X crosses. */
  private static boolean enclosed(GroupGeometry group, double x, double z) {
    boolean inside = false;
    for (var span : group.crossings())
      if (span[0] > x && z >= span[1] && z < span[2]) inside = !inside;
    return inside;
  }

  /**
   * Fields stand on floor-like blocks, whose collision covers the whole footprint at the top or
   * bottom: full blocks, slabs, stairs, carpets. Doors, gates, panes, fences and walls sit inside
   * the field instead of lifting it, and their positions are closed by gap collision (see
   * FieldGaps). Where no floor is found, any colliding block is accepted as before.
   */
  private static boolean ground(Level l, BlockPos p, boolean floorOnly) {
    if (!l.hasChunkAt(p)) return false;
    var s = l.getBlockState(p);
    if (s.is(FieldEmitters.EMITTER.get()) || s.is(FieldEmitters.FIELD.get())
        || s.getBlock() instanceof LeavesBlock) return false;
    var shape = s.getCollisionShape(l, p);
    if (shape.isEmpty()) return false;
    return !floorOnly || net.minecraft.world.level.block.Block.isFaceFull(shape, Direction.UP)
        || net.minecraft.world.level.block.Block.isFaceFull(shape, Direction.DOWN);
  }

  private static EmitterEntity.Link trace(EmitterEntity a, EmitterEntity b) {
    if (!HardwareAssembly.ready(a) || !HardwareAssembly.ready(b)) return null;
    var p = a.getBlockPos();
    var t = b.getBlockPos();
    if (a.isRail()) {
      var delta = t.subtract(p);
      var face = Direction.getNearest(delta.getX(), delta.getY(), delta.getZ());
      if (!RailGeometry.ports(a.getBlockState()).contains(face)) return null;
      int n =
          Math.abs(t.getX() - p.getX())
              + Math.abs(t.getY() - p.getY())
              + Math.abs(t.getZ() - p.getZ());
      if (!t.equals(p.relative(face, n))
          || !RailGeometry.ports(b.getBlockState()).contains(face.getOpposite())) return null;
      // A rail must not bridge unloaded chunks and leave an active field with collision holes.
      for (int i = 0; i <= n; i++)
        if (!a.getLevel().hasChunkAt(p.relative(face, i))) return null;
      int[] heights = new int[n + 1];
      for (int i = 0; i <= n; i++) heights[i] = p.getY() + face.getStepY() * i;
      var normal = RailGeometry.normal(a.controls, a.getBlockState(), face);
      return new EmitterEntity.Link(
          t, face.getStepX(), face.getStepZ(), heights, face.getStepY(), normal, true, null, a.controls.railCentered);
    }
    int dx = Integer.signum(t.getX() - p.getX()),
        dz = Integer.signum(t.getZ() - p.getZ()),
        n = Math.abs(t.getX() - p.getX()) + Math.abs(t.getZ() - p.getZ());
    int[] heights = new int[n + 1];
    heights[0] = p.getY();
    heights[n] = t.getY();
    int y = p.getY();
    for (int i = 1; i < n; i++) {
      boolean found = false;
      for (boolean floorOnly : new boolean[] {true, false}) {
        for (int offset = 4; offset >= -4 && !found; offset--) {
          var floor = new BlockPos(p.getX() + dx * i, y + offset - 1, p.getZ() + dz * i);
          if (ground(a.getLevel(), floor, floorOnly) && !ground(a.getLevel(), floor.above(), floorOnly)) {
            y = floor.getY() + 1;
            found = true;
          }
        }
        if (found) break;
      }
      if (!found) return null;
      heights[i] = y;
    }
    if (Math.abs(y - t.getY()) > 4) return null;
    return new EmitterEntity.Link(t, dx, dz, heights);
  }

  public static void tick(LevelTickEvent.Post event) {
    if (!(event.getLevel() instanceof ServerLevel l)) return;
    List<EmitterEntity> all = loaded(l);
    if (all.isEmpty()) {
      if (l.getGameTime() % 10 == 0) ManagedFields.refresh(l, all);
      return;
    }
    long now = l.getGameTime();
    for (var e : all) {
      e.restoreCardCredentials();
      clampFutureTicks(e, now);
      e.impactWaves.removeIf(wave -> now - wave.time() >= FieldImpacts.LIFETIME);
      e.spherePresent=false;
      if (!e.powered && !e.contacts.isEmpty()) e.contacts.clear();
      if(e.isTower())SphereField.tick(l,e,now);
      if (e.powered && !e.isTower()) {
        if (e.isRail()) railImpacts(l, e, now);
        else impacts(l, e, now);
      }
      ScriptPassage.tick(l, e, now);
      e.activity.tick(l, e, now);
      FieldSensor.tick(l, e, now);
      FieldDamage.tick(l, e, now);
      FieldCheckpoint.tick(l,e,now);
      if (now % 20 == 0) e.sync();
      else if (e.activityChanged) e.sendActivity(l);
      if (e.powered && now - e.transition <= com.zeromods.core.animation.PlanarProjection.DURATION_TICKS + 2 && now % 2 == 0) updateLights(l, e, true);
    }
    if (TOPOLOGY_DIRTY.remove(l) || now % 10 == 0)
      rebuild(
          l, all,
          now); // Energy consumption is per tick, topology work is bounded to twice per second.
    Set<BlockPos> seen = new HashSet<>();
    for (var seed : all) {
      if (seed.isRemoved() || seen.contains(seed.getBlockPos())) continue;
      // All groups in this tick can share the same active chunk snapshot. A synchronous
      // placement or removal still forces a fresh lookup for subsequent groups.
      var network = TOPOLOGY_DIRTY.contains(l) ? connected(seed) : connected(seed, all, true);
      network.forEach(e -> seen.add(e.getBlockPos()));
      long demand = network.stream().mapToLong(e -> e.demand).sum();
      long stored =
          network.stream()
              .filter(e -> e.enabled)
              .mapToLong(e -> e.energy.getEnergyStored())
              .sum();
      long capacity = network.stream().mapToLong(e -> e.energy.getMaxEnergyStored()).sum();
      boolean signal = network.stream().anyMatch(e -> input(l, e));
      int mode = seed.controls.inputMode;
      boolean allowed = mode == 0 || signal == (mode == 1);
      // A zero-cost field still needs a span; a lone emitter must stay idle.
      boolean hasField =
          network.stream()
              .anyMatch(
                  e ->
                      e.enabled && HardwareAssembly.ready(e)
                          && (e.isTower() ? SphereField.ready(e, allowed && stored >= demand && now % 10 == 0) : e.links.stream().anyMatch(link -> link.rail() || link.length() > 1)));
      boolean on = hasField && allowed && stored >= demand;
      if (on) {
        long remaining = demand;
        for (var e : network)
          if (e.enabled) {
            remaining -=
                e.energy.consume((int) Math.min(remaining, Integer.MAX_VALUE));
            if (remaining == 0) break;
          }
      }
      var animationChanges = RailActivation.update(network, on, now);
      boolean groupChanged = !animationChanges.isEmpty();
      for (var e : network) {
        boolean active = on && e.enabled && HardwareAssembly.ready(e);
        String status = !e.enabled ? "field_switched_off"
            : !hasField ? "no_connected_field"
            : stored < demand ? "not_enough_energy_needs_fe_t"
            : !allowed ? (mode == 1 ? "waiting_for_signal" : "waiting_for_no_signal")
            : "field_running";
        boolean statusChanged = !status.equals(e.operationStatus);
        e.operationStatus = status;
        e.networkEnergy = stored;
        e.networkDemand = demand;
        e.networkCapacity = capacity;
        if ((statusChanged || animationChanges.contains(e)) && active == e.powered) e.sync();
        if (active != e.powered) {
          e.powered = active;
          FieldAutomation.emit("powerChanged", e, null, null, active ? 1 : 0);
          if (!e.isRail() || e.railFormationTicks <= 0) e.transition = now;
          groupChanged = true;
          e.sync();
          updateLights(l, e, active);
          FieldSounds.play(l, e, net.minecraft.world.phys.Vec3.atCenterOf(e.getBlockPos()), active ? 0 : 1);
        }
      }
      if (groupChanged) FieldGroupUpdates.send(network);
    }
  }

  /**
   * Structures and copied saves carry game times from the world they were saved in. A time ahead of
   * this world's clock would hold the field in formation, and suppress impacts, until the clock
   * caught up, so such a field forms again from now.
   */
  static void clampFutureTicks(EmitterEntity e, long now) {
    boolean changed = false;
    // Keep the placement timestamp for network ordering and open tuner sessions.
    // Imported hardware must stay assembled when this world's clock catches up.
    if (!e.preassembled && e.placedAt != Long.MAX_VALUE && e.placedAt > now) {
      e.preassembled = true;
      changed = true;
    }
    if (e.transition > now) {
      e.transition = now;
      changed = true;
    }
    if (e.impactTime > now) {
      e.impactTime = -1000;
      e.impactWaves.clear();
      changed = true;
    }
    if (changed) e.sync();
  }

  /** Axis-aligned spans need four posts to close a ring, and every post must continue it. */
  private static final int MIN_ENCLOSING_POSTS = 4, MIN_ENCLOSING_NEIGHBOURS = 2;

  /** Half a block to either side of a span, far enough to be clear of it and of any corner. */
  private static final double PROBE_OFFSET = .5;

  /**
   * The group's spans that can cross a ray travelling along positive X, each as {x, zFrom, zTo}.
   * Spans that run along X are parallel to the ray and cannot cross it, so they are not kept.
   */
  private record GroupGeometry(List<double[]> crossings, boolean closed) {}

  private static void rebuild(ServerLevel l, List<EmitterEntity> all, long now) {
    ManagedFields.refresh(l, all);
    // One adjacency pass per rebuild, shared by the enclosure test and the link pass below.
    Map<BlockPos, List<EmitterEntity>> adjacency = new HashMap<>(all.size());
    for (var e : all) adjacency.put(e.getBlockPos(), neighbors(e, all, true));
    var panels = RailPanels.find(all, adjacency);
    Map<BlockPos, GroupGeometry> geometry = new HashMap<>(all.size());
    // The root is the lowest position in the group, never the post that happens to hold energy or
    // a redstone signal. Detection output, checkpoint storage and the formation origin therefore
    // stay where they were put and only move when the player changes or breaks the field.
    Set<BlockPos> grouped = new HashSet<>();
    for (var seed : all) {
      if (grouped.contains(seed.getBlockPos())) continue;
      var network = com.zeromods.core.network.NetworkTraversal.connected(seed,
          e -> e.getBlockPos(), e -> adjacency.getOrDefault(e.getBlockPos(), List.of()));
      for (var member : network) member.network = network;
      var source =
          network.stream()
              .min(java.util.Comparator.comparingLong(e -> e.getBlockPos().asLong()))
              .orElse(seed);
      // Posts that enclose an area give every span an inside, which is what lets one relative
      // rule read correctly on all four sides of a perimeter. A line of posts encloses nothing.
      var posts = network.stream().filter(x -> !x.isRail() && !x.isTower()).toList();
      var crossings = new ArrayList<double[]>();
      for (var post : posts)
        for (var other : adjacency.getOrDefault(post.getBlockPos(), List.of())) {
          var from = post.getBlockPos();
          var to = other.getBlockPos();
          // Each span once, and only those running along Z, which are the ones a ray can cross.
          if (other.isRail() || other.isTower() || from.asLong() >= to.asLong()) continue;
          if (from.getX() != to.getX()) continue;
          crossings.add(
              new double[] {
                from.getX() + .5,
                Math.min(from.getZ(), to.getZ()) + .5,
                Math.max(from.getZ(), to.getZ()) + .5
              });
        }
      var group =
          new GroupGeometry(
              crossings,
              posts.size() >= MIN_ENCLOSING_POSTS
                  && posts.stream()
                      .allMatch(
                          x ->
                              adjacency.getOrDefault(x.getBlockPos(), List.of()).size()
                                  >= MIN_ENCLOSING_NEIGHBOURS));
      for (var e : network) {
        e.root = source.getBlockPos();
        geometry.put(e.getBlockPos(), group);
        if (e.enclosed != group.closed()) {
          e.enclosed = group.closed();
          e.sync();
        }
        grouped.add(e.getBlockPos());
      }
    }
    for (var e : all) {
      if(e.isTower()){SphereField.rebuild(l,e);updateLights(l,e,e.powered);continue;}
      List<EmitterEntity.Link> links = new ArrayList<>();
      if (panels.panels().containsKey(e.getBlockPos())) links.add(panels.panels().get(e.getBlockPos()));
      if (e.enabled)
        for (var other : adjacency.getOrDefault(e.getBlockPos(), List.of())) {
          // The lower position always owns the link, so its detection output and checkpoint
          // storage never migrate to the other end.
          if (other.enabled && e.getBlockPos().asLong() < other.getBlockPos().asLong()
              && !panels.covers(e.getBlockPos(), other.getBlockPos())) {
            var link = trace(e, other);
            if (link != null && link.rail() && !RailGeometry.aligned(e, other,
                Direction.getNearest(link.dx(), link.dy(), link.dz()))) continue;
            if (link != null) links.add(link);
          }
        }
      // Keep the outgoing geometry until its shutdown has reached zero.
      if (!e.enabled && (e.powered || now - e.transition < FieldShutdown.DURATION_TICKS))
        links = new ArrayList<>(e.links);
      // A rule kept for a partner that has been removed would silently return if a post were
      // rebuilt in the same spot. Unloaded partners are left alone.
      e.overrides
          .keySet()
          .removeIf(t -> l.hasChunkAt(t) && !(l.getBlockEntity(t) instanceof EmitterEntity));
      var group = geometry.get(e.getBlockPos());
      if (group != null && group.closed() && !e.isRail())
        links.replaceAll(link -> link.withInward(inward(e, link, group)));
      boolean linksChanged = !sameLinks(e.links, links);
      e.links = links;
      e.demand =
          links.stream()
              .mapToInt(
                  link ->
                      (link.length() + (link.rail() ? 1 : -1))
                          * link.height()
                          * link.width()
                          * FieldConfig.energyPerCell())
              .sum();
      Set<BlockPos> next = new HashSet<>();
      Set<BlockPos> gaps = new HashSet<>();
      int clearedPlants = 0;
      if (e.powered || now - e.transition < FieldShutdown.DURATION_TICKS)
      for (var link : links)
        for (int i = link.rail() ? 0 : 1; i < link.length() + (link.rail() ? 1 : 0); i++) {
          for (int h = 0; h < (link.rail() ? link.width() : link.height()); h++) {
            BlockPos p = link.cell(e.getBlockPos(), i, h);
            if (!l.hasChunkAt(p)) continue;
            var state = l.getBlockState(p);
            // The rail block supplies collision at each mount. Clipping a second
            // time before the ground has stopped gravity catches feet on the rim.
            if (link.rail() && (i == 0 || i == link.length()) && (h == 0 || h == link.width() - 1)
                && state.getBlock() instanceof RailBlock) continue;
            FieldVegetation.Parked parked = null;
            if (e.powered
                && now - e.transition >= e.formationTicks(link, i, h)
                && FieldVegetation.canPark(l, p, state)) {
              parked = FieldVegetation.lift(l, p, state,
                  clearedPlants < FieldVegetation.EFFECTS_PER_REBUILD);
              if (clearedPlants++ == 0)
                FieldSounds.play(l, e, FieldSpace.at(e).world(
                    net.minecraft.world.phys.Vec3.atCenterOf(p)), 3);
              state = l.getBlockState(p);
            }
            if (state.isAir()) {
              l.setBlock(
                  p,
                  FieldEmitters.FIELD
                      .get()
                      .defaultBlockState()
                      .setValue(FieldBlock.X_AXIS, link.dx() != 0)
                      .setValue(FieldBlock.LIT, e.powered && e.controls.light && l.getGameTime()-e.transition >= e.formationTicks(link, i, h)),
                  parked == null ? 3 : FieldVegetation.QUIET);
              if (l.getBlockEntity(p) instanceof FieldCell cell) {
                cell.source = e.getBlockPos();
                cell.parked = parked;
                cell.setChanged();
                l.sendBlockUpdated(p, l.getBlockState(p), l.getBlockState(p), 3);
                l.scheduleTick(p, FieldEmitters.FIELD.get(), 40);
              }
            }
            if (l.getBlockEntity(p) instanceof FieldCell cell
                && cell.source.equals(e.getBlockPos())) next.add(p);
            else if (FieldGaps.open(l, p, l.getBlockState(p), e)) gaps.add(p);
          }
          // A field standing on a carpet or low snow leaves room to crawl underneath.
          var base = link.cell(e.getBlockPos(), i, 0).below();
          if (!link.rail() && l.hasChunkAt(base) && FieldGaps.partial(l, base)) gaps.add(base);
        }
      var released = new ArrayList<BlockPos>();
      for (var old : e.cells)
        if (!next.contains(old)
            && l.hasChunkAt(old)
            && l.getBlockEntity(old) instanceof FieldCell cell
            && cell.source.equals(e.getBlockPos())) released.add(old);
      FieldVegetation.release(l, released);
      e.cells = next;
      FieldGaps.update(e, gaps);
      updateLights(l, e, e.powered);
      if (linksChanged) e.sync();
    }
  }

  private static void updateLights(ServerLevel l, EmitterEntity e, boolean active) {
    if(e.isTower()){for(int i=0;i<TowerBlock.HEIGHT;i++){var p=e.getBlockPos().above(i);var state=l.getBlockState(p);if(state.is(FieldEmitters.TOWER.get()))l.setBlock(p,state.setValue(TowerBlock.ACTIVE,active).setValue(TowerBlock.LIGHT,active&&e.controls.light),3);}}
    if (e.isRail()) {
      var state = e.getBlockState();
      l.setBlock(
          e.getBlockPos(),
          state
              .setValue(RailBlock.ACTIVE, active)
              .setValue(RailBlock.LIGHT, active && e.controls.light),
          3);
    }
    for (int i = 0; i < 5; i++) {
      var p = e.getBlockPos().above(i);
      var state = l.getBlockState(p);
      if (state.is(FieldEmitters.EMITTER.get()))
        l.setBlock(
            p,
            state
                .setValue(EmitterBlock.ACTIVE, active)
                .setValue(EmitterBlock.LIGHT, active && e.controls.light),
            3);
    }
    for (var p : e.cells) {
      var state = l.getBlockState(p);
      if (state.is(FieldEmitters.FIELD.get())) {
        int distance =
            Math.abs(p.getX() - e.getBlockPos().getX())
                + Math.abs(p.getZ() - e.getBlockPos().getZ())
                + (e.isRail() ? Math.abs(p.getY() - e.getBlockPos().getY()) : 0);
        int formation = e.isTower() ? SphereField.FORMATION_TICKS : e.controls.linkFormationTicks(distance);
        if (!e.isTower()) {
          if (e.isRail()) formation = Integer.MAX_VALUE;
          for (var link : e.links) {
            int along = (p.getX()-e.getBlockPos().getX())*link.dx()
                + (p.getY()-e.getBlockPos().getY())*link.dy()
                + (p.getZ()-e.getBlockPos().getZ())*link.dz();
            if (along >= 0 && along <= link.length() && link.containsCell(e.getBlockPos(), p, along))
              formation = Math.min(formation, e.formationTicks(link, along, net.minecraft.world.phys.Vec3.atCenterOf(p)));
          }
        }
        boolean lit = active && e.controls.light && l.getGameTime() - e.transition >= formation;
        l.setBlock(p, state.setValue(FieldBlock.LIT, lit), 3);
      }
    }
  }

  private static void railImpacts(ServerLevel level, EmitterEntity emitter, long now) {
    if (now - emitter.impactTime < ImpactSelection.EFFECT_INTERVAL) return;
    record Hit(net.minecraft.world.phys.Vec3 position, Direction.Axis normal) {}
    var selection = new ImpactSelection<Hit>(emitter.contacts, now);
    var origin = net.minecraft.world.phys.Vec3.atCenterOf(emitter.getBlockPos());
    for (var source : members(emitter)) {
      if (source.isRemoved() || !source.powered || !source.isRail()) continue;
      var space = FieldSpace.at(source);
      var sourceOrigin = net.minecraft.world.phys.Vec3.atCenterOf(source.getBlockPos());
      for (var link : source.links) {
        if (emitter.links.stream().noneMatch(other -> other.normal() == link.normal())
            || Math.abs(sourceOrigin.get(link.normal()) - origin.get(link.normal())) > .01)
          continue;
        var bounds = link.box(source.getBlockPos());
        for (var entity :
            level.getEntities((net.minecraft.world.entity.Entity) null, bounds.inflate(.2))) {
          var box = space.local(entity.getBoundingBox());
          var center = box.getCenter();
          double u =
              center
                  .subtract(sourceOrigin)
                  .dot(new net.minecraft.world.phys.Vec3(link.dx(), link.dy(), link.dz()));
          int index = Math.max(0, Math.min(link.length(), (int) Math.floor(u + .5)));
          int cross = link.crossIndex(source.getBlockPos(), center);
          if (cross < 0 || cross >= link.width()) continue;
          var cell = link.cell(source.getBlockPos(), index, cross);
          var shape = FieldBlock.collision(source, entity, cell, center);
          if (shape.isEmpty()
              || !shape.bounds().move(cell).inflate(.06).intersects(box))
            continue;
          var impact =
              new net.minecraft.world.phys.Vec3(
                  Math.max(bounds.minX, Math.min(bounds.maxX, center.x)),
                  Math.max(bounds.minY, Math.min(bounds.maxY, center.y)),
                  Math.max(bounds.minZ, Math.min(bounds.maxZ, center.z)));
          impact =
              switch (link.normal()) {
                case X -> new net.minecraft.world.phys.Vec3(origin.x, impact.y, impact.z);
                case Y -> new net.minecraft.world.phys.Vec3(impact.x, link.origin(emitter.getBlockPos()).y, impact.z);
                case Z -> new net.minecraft.world.phys.Vec3(impact.x, impact.y, origin.z);
              };
          selection.consider(entity, new Hit(impact, link.normal()));
        }
      }
    }
    var hits = selection.finish();
    if (hits.isEmpty()) return;
    // Publish one batch per connected plane, keeping waves continuous across rail seams.
    for (var part : members(emitter)) {
      if (part.isRemoved() || !part.powered || !part.isRail()) continue;
      var partOrigin = net.minecraft.world.phys.Vec3.atCenterOf(part.getBlockPos());
      var positions = new ArrayList<ImpactSelection.Choice<net.minecraft.world.phys.Vec3>>();
      for (var choice : hits) {
        var hit = choice.value();
        if (Math.abs(partOrigin.get(hit.normal()) - origin.get(hit.normal())) > .01) continue;
        if (!part.links.isEmpty()
            && part.links.stream().noneMatch(other -> other.normal() == hit.normal())) continue;
        positions.add(new ImpactSelection.Choice<>(choice.id(),hit.position(),choice.sustained()));
        part.contacts.put(choice.id(), now);
      }
      if (positions.isEmpty()) continue;
      FieldImpacts.add(level, part, positions, now);
    }
    FieldSounds.contact(level, emitter, hits.get(0).value().position(), hits);
  }

  private static void impacts(ServerLevel l, EmitterEntity e, long now) {
    if (now - e.impactTime < ImpactSelection.EFFECT_INTERVAL) return;
    var selection = new ImpactSelection<net.minecraft.world.phys.Vec3>(e.contacts, now);
    var p = e.getBlockPos();
    var space = FieldSpace.at(e);
    for (var link : e.links) {
      var t = link.target();
      double plane = link.normalCoordinate(link.origin(p));
      var area =
          new net.minecraft.world.phys.AABB(
              Math.min(p.getX(), t.getX()) - .8,
              Math.min(p.getY(), t.getY()),
              Math.min(p.getZ(), t.getZ()) - .8,
              Math.max(p.getX(), t.getX()) + 1.8,
              Math.max(p.getY(), t.getY()) + 5,
              Math.max(p.getZ(), t.getZ()) + 1.8);
      for (var entity :
          l.getEntities(
              (net.minecraft.world.entity.Entity) null,
              area,
              entity -> entity.isAlive() && !entity.isSpectator())) {
        var box = space.local(entity.getBoundingBox());
        var center = box.getCenter();
        double u =
            (center.x - p.getX() - .5) * link.dx()
                + (center.z - p.getZ() - .5) * link.dz();
        int i = (int) Math.floor(u + .5);
        if (i <= 0 || i >= link.length() || now - e.transition < e.formationTicks(link, i, center)) continue;
        // A tilted wall can touch the head while the feet are still clear.
        double normal = Math.abs(link.normalCoordinate(center) - plane);
        if (normal > FieldSpace.halfExtent(box, link.normal()) + .15
            || box.maxY < link.ground()[i]
            || box.minY > link.ground()[i] + 5) continue;
        if (FieldBlock.collision(e, entity, link.cell(p, i, 0), center).isEmpty()) continue;
        var impact =
            new net.minecraft.world.phys.Vec3(
                p.getX() + .5 + u * link.dx(),
                Math.max(
                    link.ground()[i] + .15,
                    Math.min(link.ground()[i] + 4.85, box.minY + box.getYsize() * .55)),
                p.getZ() + .5 + u * link.dz());
        selection.consider(entity, impact);
      }
    }
    var hits = selection.finish();
    if (hits.isEmpty()) return;
    FieldImpacts.add(l, e, hits, now);
    FieldSounds.contact(l, e, e.impact, hits);
  }

  private static List<EmitterEntity> railNeighbors(
      EmitterEntity a, List<EmitterEntity> all, boolean includeDisabled) {
    var found = new ArrayList<EmitterEntity>();
    if (!includeDisabled && !a.enabled) return found;
    for (var face : RailGeometry.ports(a.getBlockState())) {
      for (var b : all) {
        if (!Objects.equals(a.owner, b.owner) || !b.isRail() || !includeDisabled && !b.enabled || a == b)
          continue;
        var from = a.getBlockPos();
        var to = b.getBlockPos();
        if (from.distManhattan(to) == 1 && face.getAxis().choose(from.getX(), from.getY(), from.getZ())
            == face.getAxis().choose(to.getX(), to.getY(), to.getZ())
            && RailGeometry.ports(b.getBlockState()).contains(face) && !found.contains(b)) found.add(b);
      }
      var best = nearestOpposing(a, all, includeDisabled, face);
      if (best != null && nearestOpposing(best, all, includeDisabled, face.getOpposite()) == a
          && trace(a, best) != null && !found.contains(best)) found.add(best);
    }
    return found;
  }

  /** The closest rail facing this one head on, within the configured connection distance. */
  private static EmitterEntity nearestOpposing(
      EmitterEntity a, List<EmitterEntity> all, boolean includeDisabled, Direction face) {
    EmitterEntity best = null;
    int distance = FieldConfig.maxConnectionDistance() + 1;
    for (var b : all) {
      if (!Objects.equals(a.owner, b.owner) || !b.isRail() || !includeDisabled && !b.enabled || a == b)
        continue;
      var from = a.getBlockPos();
      var to = b.getBlockPos();
      int dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
      int n = dx * face.getStepX() + dy * face.getStepY() + dz * face.getStepZ();
      if (n > 0 && n < distance && dx == face.getStepX() * n
          && dy == face.getStepY() * n && dz == face.getStepZ() * n
          && RailGeometry.ports(b.getBlockState()).contains(face.getOpposite())) {
        best = b;
        distance = n;
      }
    }
    return best;
  }

  private static boolean input(ServerLevel l, EmitterEntity e) {
    if (!e.controls.inputAny) {
      var face = e.controls.inputFace;
      return l.getSignal(e.getBlockPos().relative(face), face) > 0;
    }
    for (var face : net.minecraft.core.Direction.values())
      if (face != e.controls.outputFace && l.getSignal(e.getBlockPos().relative(face), face) > 0)
        return true;
    return false;
  }

  private static boolean sameLinks(List<EmitterEntity.Link> before, List<EmitterEntity.Link> after) {
    if (before.size() != after.size()) return false;
    for (int i = 0; i < before.size(); i++) {
      var a = before.get(i);
      var b = after.get(i);
      if (!a.target().equals(b.target()) || a.dx() != b.dx() || a.dy() != b.dy() || a.dz() != b.dz()
          || a.rail() != b.rail() || a.inward() != b.inward() || a.normal() != b.normal()
          || a.centered() != b.centered() || a.width() != b.width() || a.acrossSign() != b.acrossSign()
          || !Arrays.equals(a.ground(), b.ground())) return false;
    }
    return true;
  }
}

package com.zerotheabsolute.fieldemitters;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class EmitterEntity extends BlockEntity {
  public static java.util.function.Consumer<EmitterEntity> clientUpdated = e -> {};
  public final Map<UUID, Passage> spherePassages = new HashMap<>();
  boolean registeredShelter;
  public boolean spherePresent;
  public final FieldActivity activity = new FieldActivity();
  public boolean enclosed;

  public boolean isTower() {
    return getBlockState().is(FieldEmitters.TOWER.get());
  }

  public ControlSettings controls = new ControlSettings();
  public final Map<BlockPos, ControlSettings> overrides = new HashMap<>();

  public ControlSettings settings(Link link) {
    return overrides.getOrDefault(link.target(), controls);
  }

  public int formationTicks(Link link, int along, int across) {
    if (link.rail()) return RailActivation.arrivalTicks(this, link, along, across);
    int full = controls.linkFormationTicks(along);
    return com.zeromods.core.animation.PlanarProjection.selected(controls.formation)
        ? (int) Math.ceil(ProjectionArrival.at(controls.formation, link, along, across) * full) : full;
  }

  public int formationTicks(Link link, int along, net.minecraft.world.phys.Vec3 point) {
    return formationTicks(link, along, link.rail() ? link.crossIndex(worldPosition, point)
        : (int) Math.floor(point.y) - link.ground()[Math.clamp(along, 0, link.length())]);
  }

  /**
   * Pending detection pulses are capped. The output emits one pulse per pulse length plus two
   * ticks, so an uncapped queue could keep pulsing for hours after a flood of crossings. The
   * lifetime crossing counter records every crossing either way.
   */

  public long crossings = 0;
  public int outputSignal = 0;
  /** Last tick a field ending at this post reported contact. */
  long receivedContact = Long.MIN_VALUE / 2;
  public long pulseUntil = 0;
  public String presetId = "";
  public boolean presetLocked;
  CompoundTag scriptPassage = new CompoundTag();
  public net.minecraft.network.chat.Component lastDetection =
      net.minecraft.network.chat.Component.translatable("message.fieldemitters.detection.none");
  final FieldContact.Contacts contactDirections = new FieldContact.Contacts();
  public final Map<String, Passage> passages = new HashMap<>();

  public record Passage(int side, net.minecraft.world.phys.Vec3 position, long time) {}

  public int color = 0x52E5FF, mask = 1;
  public boolean enabled = true, powered = false;
  public UUID owner;
  private CompoundTag pendingCardCredentials = new CompoundTag();
  private boolean writingClientTag;

  void restoreCardCredentials() {
    if (pendingCardCredentials.isEmpty()
        || !(level instanceof net.minecraft.server.level.ServerLevel server)) return;
    BadgeAccess.get(server).importCards(this, pendingCardCredentials);
    pendingCardCredentials = new CompoundTag();
  }

  UUID emitterId = UUID.randomUUID();
  public boolean managementPublic;
  public final Set<UUID> managerIds = new HashSet<>();
  public CompoundTag editScope = new CompoundTag();
  public long placedAt = Long.MAX_VALUE;
  boolean preassembled;
  boolean placementReceived;
  public long settingsRevision;
  public long networkEnergy, networkDemand, networkCapacity;
  public String operationStatus = "starting";
  /** Newly placed and not yet given the settings of the group it joins. */
  public boolean adoptPending = false;
  public String fieldName = "";
  public long transition = 0;
  public float railTransitionFrom = 0, railFormationTicks = 0;
  public long railMotionAt = Long.MIN_VALUE;
  /** Client mesh request for the settled pose. Null while the hardware moves. */
  public volatile Object bakedHardware;
  public int railPlanes = (1 << net.minecraft.core.Direction.Axis.values().length) - 1;
  private int lastRailNormal = -1;
  private boolean lastRailCentered;
  public int demand = 0;
  private int lastSentColor = -1;
  public BlockPos root;
  public net.minecraft.world.phys.Vec3 impact = net.minecraft.world.phys.Vec3.ZERO;
  public long impactTime = -1000;
  public final List<FieldImpacts.Wave> impactWaves = new ArrayList<>();
  public long lastFizzle = -1000;
  public final Map<UUID, Long> contacts = new HashMap<>();
  public List<Link> links = new ArrayList<>();

  /** Connected emitters as of the last topology rebuild; refreshed by FieldNetwork. */
  public List<EmitterEntity> network;

  public com.zeromods.core.network.ManagedNetwork<BlockPos> managedNetwork;
  public Set<BlockPos> cells = new HashSet<>();
  /** Occupied field positions; see {@link FieldGaps}. */
  public Set<BlockPos> gaps = Set.of();
  public final EmitterEnergyStorage energy =
      new EmitterEnergyStorage(FieldConfig.capacity(), FieldConfig.transfer(), this::setChanged);

    private net.minecraftforge.common.util.LazyOptional<net.minecraftforge.energy.IEnergyStorage> energyCapability =
            net.minecraftforge.common.util.LazyOptional.of(() -> energy);

    @Override
    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
            net.minecraftforge.common.capabilities.Capability<T> capability, net.minecraft.core.Direction side) {
        if (capability == net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY) return energyCapability.cast();
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCapability.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCapability = net.minecraftforge.common.util.LazyOptional.of(() -> energy);
    }


  public EmitterEntity(BlockPos p, BlockState s) {
    super(FieldEmitters.EMITTER_BE.get(), p, s);
    root = p.immutable();
  }

  public boolean isRail() {
    return getBlockState().getBlock() instanceof RailBlock;
  }

  @Override
  public net.minecraft.world.phys.AABB getRenderBoundingBox() {
    return renderBounds();
  }

  public net.minecraft.world.phys.AABB renderBounds() {
    if (isTower())
      return new net.minecraft.world.phys.AABB(worldPosition).inflate(controls.sphereRadius + 1);
    var box = new net.minecraft.world.phys.AABB(worldPosition);
    int low = worldPosition.getY(), high = worldPosition.getY() + 5;
    for (var link : links) {
      box = box.minmax(link.box(worldPosition));
      for (int y : link.ground()) {
        low = Math.min(low, y);
        high = Math.max(high, y + link.height());
      }
    }
    return new net.minecraft.world.phys.AABB(box.minX, Math.min(low, box.minY), box.minZ, box.maxX, Math.max(high, box.maxY), box.maxZ)
        .inflate(1);
  }

  public record Link(
      BlockPos target,
      int dx,
      int dz,
      int[] ground,
      int dy,
      net.minecraft.core.Direction.Axis normal,
      boolean rail,
      /** Facing along the normal that points into the enclosure, or null when there is none. */
      Direction inward,
      boolean centered,
      int width,
      int acrossSign) {
    public Link {
      width = rail ? Math.clamp(width, 1, FieldConfig.MAX_CONNECTION_DISTANCE_LIMIT + 1) : 1;
      acrossSign = acrossSign < 0 ? -1 : 1;
    }
    public Link(BlockPos target, int dx, int dz, int[] ground, int dy, Direction.Axis normal,
        boolean rail, Direction inward, boolean centered) {
      this(target, dx, dz, ground, dy, normal, rail, inward, centered, 1, 1);
    }
    public Link(BlockPos target, int dx, int dz, int[] ground, int dy, Direction.Axis normal,
        boolean rail, Direction inward) {
      this(target, dx, dz, ground, dy, normal, rail, inward, false);
    }
    public Link(BlockPos target, int dx, int dz, int[] ground) {
      this(target, dx, dz, ground, 0, dx != 0 ? Direction.Axis.Z : Direction.Axis.X, false, null);
    }

    public Link withInward(Direction facing) {
      return new Link(target, dx, dz, ground, dy, normal, rail, facing, centered, width, acrossSign);
    }

    public BlockPos cell(BlockPos source, int i, int h) {
      var base = new BlockPos(source.getX() + dx * i, ground[i], source.getZ() + dz * i);
      return rail ? base.relative(across(), h) : base.above(h);
    }

    public Direction across() {
      var n = Direction.fromAxisAndDirection(normal, Direction.AxisDirection.POSITIVE).getNormal();
      return Direction.getNearest((n.getY() * dz - n.getZ() * dy) * acrossSign,
          (n.getZ() * dx - n.getX() * dz) * acrossSign,
          (n.getX() * dy - n.getY() * dx) * acrossSign);
    }

    public int crossIndex(BlockPos source, net.minecraft.world.phys.Vec3 point) {
      var d = across();
      return (int)Math.floor(point.subtract(net.minecraft.world.phys.Vec3.atCenterOf(source))
          .dot(net.minecraft.world.phys.Vec3.atLowerCornerOf(d.getNormal())) + .5);
    }

    public boolean containsCell(BlockPos source, BlockPos point, int along) {
      int cross = rail ? crossIndex(source, net.minecraft.world.phys.Vec3.atCenterOf(point)) : point.getY() - ground[along];
      if (rail) return cross >= 0 && cross < width && cell(source, along, cross).equals(point);
      var base = cell(source, along, 0);
      return point.getX() == base.getX() && point.getZ() == base.getZ()
          && cross >= -1 && cross < height();
    }

    public int height() {
      return rail ? 1 : 5;
    }

    public net.minecraft.world.phys.AABB box(BlockPos source) {
      if (rail) return new net.minecraft.world.phys.AABB(cell(source, 0, 0))
          .minmax(new net.minecraft.world.phys.AABB(cell(source, length(), width - 1)));
      var a = net.minecraft.world.phys.Vec3.atLowerCornerOf(source);
      var b = net.minecraft.world.phys.Vec3.atLowerCornerOf(target);
      return new net.minecraft.world.phys.AABB(
          Math.min(a.x, b.x),
          Math.min(a.y, b.y),
          Math.min(a.z, b.z),
          Math.max(a.x, b.x) + 1,
          Math.max(a.y, b.y) + height(),
          Math.max(a.z, b.z) + 1);
    }

    public net.minecraft.world.phys.Vec3 origin(BlockPos source) {
      return net.minecraft.world.phys.Vec3.atCenterOf(source)
          .add(0, rail && !centered && normal == Direction.Axis.Y ? .5 : 0, 0);
    }

    public double normalCoordinate(net.minecraft.world.phys.Vec3 v) {
      return normal.choose(v.x, v.y, v.z);
    }

    public net.minecraft.core.Direction movement(boolean positive) {
      return Direction.fromAxisAndDirection(
          normal, positive ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
    }

    public int length() {
      return ground.length - 1;
    }
  }

  boolean activityChanged;

  void sendActivity(net.minecraft.server.level.ServerLevel server) {
    activityChanged = false;
    var players = server.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(worldPosition), false);
    if (players.isEmpty() || isRemoved()) return;
    var tag = new CompoundTag();
    tag.putUUID("FieldActivityId", emitterId);
    tag.putLong("ImpactTime", impactTime);
    FieldImpacts.save(this, tag);
    activity.write(tag);
    var update = ClientboundBlockEntityDataPacket.create(this, (entity, registry) -> tag);
    for (var player : players) player.connection.send(update);
  }

  public void sync() {
    activityChanged = false;
    FieldShelter.update(this);
    if (level != null && !level.isClientSide && isRail()) {
      if (lastRailNormal >= 0 && (lastRailNormal != controls.railNormal || lastRailCentered != controls.railCentered))
        railMotionAt = level.getGameTime();
      lastRailNormal = controls.railNormal;
      lastRailCentered = controls.railCentered;
    }
    setChanged();
    if (level != null) {
      level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
      if (lastSentColor != color) {
        lastSentColor = color;
        for (int i = 1; i < (isTower() ? TowerBlock.HEIGHT : 5); i++) {
          var part = worldPosition.above(i);
          var state = level.getBlockState(part);
          if (state.is(getBlockState().getBlock())) level.sendBlockUpdated(part, state, state, 3);
        }
      }
    }
  }

  protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
    super.saveAdditional(t, r);
    if (!writingClientTag) {
      restoreCardCredentials();
      var credentials = level instanceof net.minecraft.server.level.ServerLevel server
          ? BadgeAccess.get(server).exportCards(this) : pendingCardCredentials.copy();
      if (!credentials.isEmpty()) t.put(BadgeAccess.PORTABLE_KEY, credentials);
    }
    t.put("Management", ManagementAccess.snapshot(this));
    t.put("EditScope", getLevel() != null && !getLevel().isClientSide ? ControlEdits.describe(this) : editScope.copy());
    t.putLong("PlacedAt", placedAt);
    if (preassembled) t.putBoolean("Preassembled", true);
    t.putUUID("EmitterId", emitterId);
    t.putLong("SettingsRevision", settingsRevision);
    t.putBoolean("Enclosed", enclosed);
    t.putLong("NetworkEnergy", networkEnergy);
    t.putLong("NetworkCapacity", networkCapacity);
    t.putLong("NetworkDemand", networkDemand);
    t.putString("OperationStatus", operationStatus);
    t.putBoolean("AdoptPending", adoptPending);
    t.putString("FieldName", fieldName);
    t.put("Controls", controls.save());
    var overrideTags = new ListTag();
    overrides.forEach(
        (pos, settings) -> {
          var entry = new CompoundTag();
          entry.putLong("Target", pos.asLong());
          var offset = pos.subtract(worldPosition);
          entry.putIntArray(
              "TargetOffset", new int[] {offset.getX(), offset.getY(), offset.getZ()});
          entry.put("Settings", settings.save());
          overrideTags.add(entry);
        });
    t.put("Overrides", overrideTags);
    t.putLong("Crossings", crossings);
    t.putString(
        "LastDetectionText",
        net.minecraft.network.chat.Component.Serializer.toJson(lastDetection, r));
    t.putInt("OutputSignal", outputSignal);
    t.putString("Preset", presetId);
    t.putBoolean("PresetLocked", presetLocked);
    t.put("ScriptPassage", scriptPassage.copy());
    t.putLong("ImpactTime", impactTime);
    FieldImpacts.save(this, t);
    t.putDouble("ImpactX", impact.x);
    t.putDouble("ImpactY", impact.y);
    t.putDouble("ImpactZ", impact.z);
    t.putLong("Root", root.asLong());
    var rootOffset = root.subtract(worldPosition);
    t.putIntArray(
        "RootOffset", new int[] {rootOffset.getX(), rootOffset.getY(), rootOffset.getZ()});
    t.putInt("Color", color);
    t.putInt("Mask", mask);
    t.putBoolean("Enabled", enabled);
    t.putBoolean("Powered", powered);
    t.putLong("Transition", transition);
    t.putFloat("RailTransitionFrom", railTransitionFrom);
    t.putFloat("RailFormationTicks", railFormationTicks);
    t.putLong("RailMotionAt", railMotionAt);
    t.putInt("Demand", demand);
    t.putInt("Energy", energy.getEnergyStored());
    if (owner != null) t.putUUID("Owner", owner);
    ListTag a = new ListTag();
    for (Link link : links) {
      CompoundTag n = new CompoundTag();
      n.putLong("Target", link.target.asLong());
      var targetOffset = link.target.subtract(worldPosition);
      n.putIntArray(
          "TargetOffset",
          new int[] {targetOffset.getX(), targetOffset.getY(), targetOffset.getZ()});
      n.putIntArray(
          "GroundOffset",
          java.util.Arrays.stream(link.ground).map(y -> y - worldPosition.getY()).toArray());
      n.putInt("DX", link.dx);
      n.putInt("DZ", link.dz);
      n.putInt("DY", link.dy);
      n.putBoolean("Rail", link.rail);
      n.putBoolean("Centered", link.centered);
      n.putInt("Width", link.width);
      n.putInt("AcrossSign", link.acrossSign);
      n.putString("Normal", link.normal.getName());
      if (link.inward != null) n.putString("Inward", link.inward.getName());
      n.putIntArray("Ground", link.ground);
      a.add(n);
    }
    t.put("Links", a);
  }

  protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
    // A transient wave batch carries no settings. A replacement at this position has another id.
    if (level != null && level.isClientSide && t.hasUUID("FieldActivityId")) {
      if (emitterId.equals(t.getUUID("FieldActivityId"))) {
        impactTime=t.getLong("ImpactTime");
        FieldImpacts.load(this,t);
        activity.read(t);
        for (var wave : impactWaves)
          if (wave.time()==impactTime) { impact=wave.position(); break; }
      }
      return;
    }
    var management = t.getCompound("Management");
    managementPublic = management.getBoolean("Public");
    managerIds.clear();
    for (var value : management.getList("Managers", 8))
      try {
        managerIds.add(UUID.fromString(value.getAsString()));
      } catch (IllegalArgumentException ignored) {
      }
    int previousColor = color;
    super.loadAdditional(t, r);
    impactTime = t.contains("ImpactTime") ? t.getLong("ImpactTime") : -1000;
    impact =
        new net.minecraft.world.phys.Vec3(
            t.getDouble("ImpactX"), t.getDouble("ImpactY"), t.getDouble("ImpactZ"));
    FieldImpacts.load(this, t);
    activity.read(t);
    int[] rootOffset = t.getIntArray("RootOffset");
    root =
        rootOffset.length == 3
            ? worldPosition.offset(rootOffset[0], rootOffset[1], rootOffset[2])
            : BlockPos.of(t.getLong("Root"));
    color = t.contains("Color") ? t.getInt("Color") : 0x52E5FF;
    mask = t.contains("Mask") ? t.getInt("Mask") : 1;
    if (t.contains("Controls")) {
      controls = ControlSettings.load(t.getCompound("Controls")).foldLegacyWrites();
      mask = controls.barrier.groups;
    } else {
      controls = new ControlSettings();
      controls.barrier.groups = mask;
    }
    overrides.clear();
    for (var tag : t.getList("Overrides", Tag.TAG_COMPOUND)) {
      var entry = (CompoundTag) tag;
      if (overrides.size() < 64)
        overrides.put(
            relativePosition(entry, "TargetOffset", "Target"),
            ControlSettings.load(entry.getCompound("Settings")).foldLegacyWrites());
    }
    crossings = t.getLong("Crossings");
    lastDetection =
        net.minecraft.network.chat.Component.translatable("message.fieldemitters.detection.none");
    if (t.contains("LastDetectionText")) {
      try {
        var restored =
            net.minecraft.network.chat.Component.Serializer.fromJson(
                t.getString("LastDetectionText"), r);
        if (restored != null) lastDetection = restored;
      } catch (com.google.gson.JsonParseException ignored) {
        // An invalid saved message must not prevent the emitter from loading.
      }
    } else if (t.contains("LastDetection") && !t.getString("LastDetection").equals("None")) {
      lastDetection = net.minecraft.network.chat.Component.literal(t.getString("LastDetection"));
    }
    outputSignal = t.getInt("OutputSignal");
    presetId = t.getString("Preset");
    presetLocked = t.getBoolean("PresetLocked");
    if (getLevel() != null && getLevel().isClientSide) scriptPassage = t.getCompound("ScriptPassage").copy();
    enabled = !t.contains("Enabled") || t.getBoolean("Enabled");
    powered = t.getBoolean("Powered");
    transition = t.getLong("Transition");
    railTransitionFrom = Math.clamp(t.getFloat("RailTransitionFrom"), 0, 1);
    railFormationTicks = t.getFloat("RailFormationTicks");
    if (!Float.isFinite(railTransitionFrom)) railTransitionFrom = 0;
    if (!Float.isFinite(railFormationTicks) || railFormationTicks < 0) railFormationTicks = 0;
    railMotionAt = t.contains("RailMotionAt") ? t.getLong("RailMotionAt") : Long.MIN_VALUE;
    if (level == null || !level.isClientSide) {
      lastRailNormal = controls.railNormal;
      lastRailCentered = controls.railCentered;
    }
    demand = t.getInt("Demand");
    energy.deserializeNBT(
        r, IntTag.valueOf(Math.max(0, Math.min(energy.getMaxEnergyStored(), t.getInt("Energy")))));
    editScope = t.getCompound("EditScope").copy();
    if (t.hasUUID("EmitterId")) emitterId = t.getUUID("EmitterId");
    placedAt = t.contains("PlacedAt") ? t.getLong("PlacedAt") : Long.MAX_VALUE;
    preassembled = t.getBoolean("Preassembled");
    placementReceived = true;
    settingsRevision = t.getLong("SettingsRevision");
    enclosed = t.getBoolean("Enclosed");
    networkEnergy = t.getLong("NetworkEnergy");
    networkCapacity = t.getLong("NetworkCapacity");
    networkDemand = t.getLong("NetworkDemand");
    operationStatus = t.contains("OperationStatus") ? t.getString("OperationStatus") : "starting";
    adoptPending = t.getBoolean("AdoptPending");
    fieldName = t.getString("FieldName");
    owner = t.hasUUID("Owner") ? t.getUUID("Owner") : null;
    pendingCardCredentials = t.getCompound(BadgeAccess.PORTABLE_KEY).copy();
    RailGeometry.indexClient(this, false);
    links = new ArrayList<>();
    for (Tag tag : t.getList("Links", Tag.TAG_COMPOUND)) {
      CompoundTag n = (CompoundTag) tag;
      int[] ground =
          n.contains("GroundOffset")
              ? java.util.Arrays.stream(n.getIntArray("GroundOffset"))
                  .map(y -> y + worldPosition.getY())
                  .toArray()
              : n.getIntArray("Ground");
      if (ground.length > 1 && ground.length <= FieldConfig.MAX_CONNECTION_DISTANCE_LIMIT + 1)
        links.add(
            new Link(
                relativePosition(n, "TargetOffset", "Target"),
                n.getInt("DX"),
                n.getInt("DZ"),
                ground,
                n.getInt("DY"),
                n.contains("Normal")
                    ? Direction.Axis.byName(n.getString("Normal"))
                    : n.getInt("DX") != 0 ? Direction.Axis.Z : Direction.Axis.X,
                n.getBoolean("Rail"),
                n.contains("Inward") ? Direction.byName(n.getString("Inward")) : null,
                n.getBoolean("Centered"), n.contains("Width") ? n.getInt("Width") : 1,
                n.contains("AcrossSign") ? n.getInt("AcrossSign") : 1));
    }
    // State-identical server block packets do not dirty the client's baked tint cache.
    // Rebuild all five sections after the authoritative color has actually been loaded.
    if (level != null && level.isClientSide && previousColor != color) {
      for (int i = 0; i < 5; i++) {
        var part = worldPosition.above(i);
        var state = level.getBlockState(part);
        level.sendBlockUpdated(part, state, state, 3);
      }
    }
    RailGeometry.indexClient(this, true);
    // Gaps come from the server; a saved emitter recomputes its own.
    var sentGaps = FieldGaps.read(t);
    if (level == null) gaps = Set.copyOf(sentGaps);
    else if (level.isClientSide) FieldGaps.set(this, sentGaps);
    FieldShelter.update(this);
    if (level != null && level.isClientSide) clientUpdated.accept(this);
  }

  private BlockPos relativePosition(CompoundTag tag, String offsetKey, String legacyKey) {
    int[] offset = tag.getIntArray(offsetKey);
    return offset.length == 3
        ? worldPosition.offset(offset[0], offset[1], offset[2])
        : BlockPos.of(tag.getLong(legacyKey));
  }

  public CompoundTag getUpdateTag(HolderLookup.Provider r) {
    writingClientTag = true;
    try {
      var tag = saveWithoutMetadata(r);
      FieldGaps.save(this, tag);
      activity.write(tag);
      return tag;
    } finally {
      writingClientTag = false;
    }
  }

  @Override
  public void setLevel(net.minecraft.world.level.Level level) {
    super.setLevel(level);
    RailGeometry.indexClient(this, true);
    FieldShelter.update(this);
    if (level.isClientSide && !gaps.isEmpty()) FieldGaps.set(this, gaps);
  }

  @Override
  public void onLoad() {
    super.onLoad();
    if (getLevel() != null && !getLevel().isClientSide) FieldNetwork.add(this);
  }

  @Override
  public void setRemoved() {
    super.setRemoved();
    FieldShelter.update(this);
    FieldNetwork.removed(this);
    RailGeometry.indexClient(this, false);
    FieldGaps.remove(this);
  }

  public ClientboundBlockEntityDataPacket getUpdatePacket() {
    return ClientboundBlockEntityDataPacket.create(this);
  }
}

package com.zerotheabsolute.fieldemitters;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

public final class ControlSettings {
  public static final float MAX_DAMAGE = 1000;
  public static final int MIN_DAMAGE_INTERVAL = 10;
  public static final int MAX_DAMAGE_INTERVAL = 200;
  public static final int DEFAULT_DAMAGE_INTERVAL = 20;

  public com.zeromods.core.animation.SphereFormation projection =
      com.zeromods.core.animation.SphereFormation.LASER_CURTAIN;

  public int linkFormationTicks(int distance) {
    return com.zeromods.core.animation.PlanarProjection.selected(formation)
        ? com.zeromods.core.animation.PlanarProjection.DURATION_TICKS
        : distance * 2;
  }

  public boolean railCentered;
  public int sphereRadius = SphereField.DEFAULT_RADIUS;
  public boolean dome = true;
  public CardPassage cards = new CardPassage();
  public CheckpointSettings checkpoint = new CheckpointSettings();
  public EntityFilter barrier = new EntityFilter(),
      sensor = new EntityFilter(),
      damage = new EntityFilter();
  public final com.zeromods.core.filter.DirectionalRules<Direction, EntityFilter>
      barrierDirections = new com.zeromods.core.filter.DirectionalRules<>();
  public final com.zeromods.core.filter.DirectionalRules<Direction, EntityFilter> sensorDirections =
      new com.zeromods.core.filter.DirectionalRules<>();
  public final com.zeromods.core.filter.DirectionalRules<Direction, EntityFilter> damageDirections =
      new com.zeromods.core.filter.DirectionalRules<>();
  public boolean damageEnabled = false, fizzleEffects = true;
  public float damageAmount = 2;
  public int damageInterval = DEFAULT_DAMAGE_INTERVAL;
  public static final java.util.List<String> PATTERNS = java.util.List.of(
      "hex_lattice", "smooth_glow", "drifting_pixels", "plasma",
      "cut_glass", "aurora", "constellation", "liquid_glass",
      "magnetic_flux", "circuitry", "prism", "event_horizon",
      "silk", "runic", "stealth", "ocean",
      "fireflies");
  public int palette = 0;
  public int intensity = 1;
  public int finish = 0;
  public boolean weather = false;
  public boolean environment = false;
  public boolean passage = true;
  public boolean footsteps = true;
  /** Light and ripples where something is stopped by the field. Sounds have their own switch. */
  public boolean impactEffects = true;
  public boolean approach = false;
  public boolean shelter = false;
  public boolean passageSound = false;
  public int pattern = 0, formation = 0, particleColor = 0xFF55DD;
  public boolean customAccent = false;

  public int accentColor(int fieldColor) {
    return customAccent ? particleColor : fieldColor;
  }

  public boolean sounds = true, powerSounds = true, impactSounds = true, damageSounds = true;
  public int soundStyle = 0;

  public EntityFilter damage(Direction movement) {
    return damageDirections.resolve(movement, damage);
  }

  public boolean damages(
      net.minecraft.world.entity.Entity entity, java.util.UUID owner, Direction movement) {
    return damages(entity, owner, movement, null);
  }

  public boolean damages(
      net.minecraft.world.entity.Entity entity,
      java.util.UUID owner,
      Direction movement,
      Direction inward) {
    var rule = relative(damage, inward) ? damage : damage(movement);
    return damageEnabled
        && damageAmount > 0
        && rule.direction(movement, inward)
        && rule.matches(entity, owner);
  }

  public EntityFilter barrier(Direction movement) {
    return barrierDirections.resolve(movement, barrier);
  }

  public EntityFilter sensor(Direction movement) {
    return sensorDirections.resolve(movement, sensor);
  }

  public boolean blocks(
      net.minecraft.world.entity.Entity entity, java.util.UUID owner, Direction movement) {
    return blocks(entity, owner, movement, null);
  }

  public boolean blocks(
      net.minecraft.world.entity.Entity entity,
      java.util.UUID owner,
      Direction movement,
      Direction inward) {
    var rule = barrierRule(movement, inward);
    return rule.direction(movement, inward) && rule.matches(entity, owner)
        && !cardPasses(rule, entity, owner);
  }

  /** A valid card passes blocking, except where the player list names its holder to be blocked. */
  public boolean cardPasses(EntityFilter rule, net.minecraft.world.entity.Entity entity, java.util.UUID owner) {
    return cards.allows(entity, owner) && !rule.blocksListed(entity, owner);
  }

  /** The blocking rule that governs this crossing, once direction and frame are resolved. */
  public EntityFilter barrierRule(Direction movement, Direction inward) {
    return relative(barrier, inward) ? barrier : barrier(movement);
  }

  /** Whether blocking covers this crossing at all, regardless of which entity is crossing. */
  public boolean barrierCovers(Direction movement, Direction inward) {
    return barrierRule(movement, inward).direction(movement, inward);
  }

  public boolean detects(
      net.minecraft.world.entity.Entity entity, java.util.UUID owner, Direction movement) {
    return detects(entity, owner, movement, null);
  }

  public boolean detects(
      net.minecraft.world.entity.Entity entity,
      java.util.UUID owner,
      Direction movement,
      Direction inward) {
    var rule = relative(sensor, inward) ? sensor : sensor(movement);
    return rule.direction(movement, inward) && rule.matches(entity, owner);
  }

  /**
   * The relative frame describes one rule for every side, so it uses the shared filter rather than
   * the per-direction overrides, which are written in world directions.
   */
  private static boolean relative(EntityFilter filter, Direction inward) {
    return filter.relative(inward);
  }

  /**
   * Folds legacy list settings written into blocking, sensor and damage rules that are already
   * edited as categories and exceptions. Applied wherever settings reach an emitter, so the server
   * and every client agree. Checkpoint rules keep their list editor.
   */
  public ControlSettings foldLegacyWrites() {
    barrier.foldLegacyWrites();
    sensor.foldLegacyWrites();
    damage.foldLegacyWrites();
    barrierDirections.overrides().values().forEach(EntityFilter::foldLegacyWrites);
    sensorDirections.overrides().values().forEach(EntityFilter::foldLegacyWrites);
    damageDirections.overrides().values().forEach(EntityFilter::foldLegacyWrites);
    return this;
  }

  public java.util.List<EntityFilter> filters() {
    var result = new java.util.ArrayList<EntityFilter>();
    result.add(barrier);
    result.add(sensor);
    result.add(damage);
    result.addAll(barrierDirections.overrides().values());
    result.addAll(sensorDirections.overrides().values());
    result.addAll(damageDirections.overrides().values());
    result.add(checkpoint.players);
    result.add(checkpoint.items);
    result.addAll(checkpoint.directions.overrides().values());
    return result;
  }

  public boolean light = true, visible = true, animation = true, countItems = false;
  public int railNormal = 2;
  public int sensorMode = 0, pulseTicks = 4, inputMode = 0;
  public Direction outputFace = Direction.DOWN, inputFace = Direction.UP;
  /** Read the redstone input from every side except the output face. */
  public boolean inputAny = true;

  public ControlSettings() {
    barrier.exemptOwner = true;
    damage.exemptOwner = true;
    sensor.groups = com.zeromods.core.filter.EntityCategories.ALL;
  }

  public CompoundTag save() {
    var t = new CompoundTag();
    t.putString("Projection", projection.name());
    t.putInt("SphereRadius", sphereRadius);
    t.putBoolean("Dome", dome);
    t.put("Checkpoint", checkpoint.save());
    t.put("CardPassage", cards.save());
    t.put("Barrier", barrier.save());
    t.put("Sensor", sensor.save());
    t.put("Damage", damage.save());
    var damageRules = new CompoundTag();
    damageDirections
        .overrides()
        .forEach((direction, rule) -> damageRules.put(direction.getName(), rule.save()));
    t.put("DamageDirections", damageRules);
    t.putBoolean("DamageEnabled", damageEnabled);
    t.putFloat("DamageAmount", damageAmount);
    t.putInt("DamageInterval", damageInterval);
    t.putBoolean("FizzleEffects", fizzleEffects);
    t.putInt("Pattern", pattern);
    t.putInt("Palette", palette);
    t.putInt("Intensity", intensity);
    t.putInt("Finish", finish);
    t.putBoolean("Weather", weather);
    t.putBoolean("Environment", environment);
    t.putBoolean("Passage", passage);
    t.putBoolean("Footsteps", footsteps);
    t.putBoolean("ImpactEffects", impactEffects);
    t.putBoolean("Approach", approach);
    t.putBoolean("Shelter", shelter);
    t.putBoolean("PassageSound", passageSound);
    t.putInt("Formation", formation);
    t.putInt("ParticleColor", particleColor);
    t.putBoolean("CustomAccent", customAccent);
    t.putBoolean("Sounds", sounds);
    t.putBoolean("PowerSounds", powerSounds);
    t.putBoolean("ImpactSounds", impactSounds);
    t.putBoolean("DamageSounds", damageSounds);
    t.putInt("SoundStyle", soundStyle);
    var blocking = new CompoundTag();
    var detection = new CompoundTag();
    barrierDirections
        .overrides()
        .forEach((direction, rule) -> blocking.put(direction.getName(), rule.save()));
    sensorDirections
        .overrides()
        .forEach((direction, rule) -> detection.put(direction.getName(), rule.save()));
    t.put("BarrierDirections", blocking);
    t.put("SensorDirections", detection);
    t.putBoolean("Light", light);
    t.putBoolean("Visible", visible);
    t.putBoolean("Animation", animation);
    t.putInt("RailNormal", railNormal);
    t.putBoolean("RailCentered", railCentered);
    t.putBoolean("CountItems", countItems);
    t.putInt("SensorMode", sensorMode);
    t.putInt("PulseTicks", pulseTicks);
    t.putInt("InputMode", inputMode);
    t.putInt("OutputFace", outputFace.ordinal());
    t.putInt("InputFace", inputFace.ordinal());
    t.putBoolean("InputAny", inputAny);
    return t;
  }

  public void copyFrom(ControlSettings source) {
    projection = source.projection;
    sphereRadius = source.sphereRadius;
    dome = source.dome;
    checkpoint.copyFrom(source.checkpoint);
    cards.copyFrom(source.cards);
    barrier.copyFrom(source.barrier);
    sensor.copyFrom(source.sensor);
    damage.copyFrom(source.damage);
    damageEnabled = source.damageEnabled;
    damageAmount = source.damageAmount;
    damageInterval = source.damageInterval;
    fizzleEffects = source.fizzleEffects;
    pattern = source.pattern;
    palette = source.palette;
    intensity = source.intensity;
    finish = source.finish;
    weather = source.weather;
    environment = source.environment;
    passage = source.passage;
    footsteps = source.footsteps;
    impactEffects = source.impactEffects;
    approach = source.approach;
    shelter = source.shelter;
    passageSound = source.passageSound;
    formation = source.formation;
    customAccent = source.customAccent;
    particleColor = source.particleColor;
    sounds = source.sounds;
    powerSounds = source.powerSounds;
    impactSounds = source.impactSounds;
    damageSounds = source.damageSounds;
    soundStyle = source.soundStyle;
    light = source.light;
    visible = source.visible;
    animation = source.animation;
    railNormal = source.railNormal;
    railCentered = source.railCentered;
    countItems = source.countItems;
    sensorMode = source.sensorMode;
    pulseTicks = source.pulseTicks;
    inputMode = source.inputMode;
    outputFace = source.outputFace;
    inputFace = source.inputFace;
    inputAny = source.inputAny;
    for (var direction : Direction.values()) {
      if (!source.barrierDirections.has(direction)) barrierDirections.inherit(direction);
      else if (barrierDirections.has(direction)) barrierDirections.overrides().get(direction).copyFrom(source.barrierDirections.overrides().get(direction));
      else barrierDirections.set(direction, EntityFilter.load(source.barrierDirections.overrides().get(direction).save()));
    }
    for (var direction : Direction.values()) {
      if (!source.sensorDirections.has(direction)) sensorDirections.inherit(direction);
      else if (sensorDirections.has(direction)) sensorDirections.overrides().get(direction).copyFrom(source.sensorDirections.overrides().get(direction));
      else sensorDirections.set(direction, EntityFilter.load(source.sensorDirections.overrides().get(direction).save()));
    }
    for (var direction : Direction.values()) {
      if (!source.damageDirections.has(direction)) damageDirections.inherit(direction);
      else if (damageDirections.has(direction)) damageDirections.overrides().get(direction).copyFrom(source.damageDirections.overrides().get(direction));
      else damageDirections.set(direction, EntityFilter.load(source.damageDirections.overrides().get(direction).save()));
    }
  }

  public static ControlSettings load(CompoundTag t) {
    var s = new ControlSettings();
    s.projection = com.zeromods.core.animation.SphereFormation.fromId(t.getString("Projection"));
    s.sphereRadius =
        t.contains("SphereRadius")
            ? Math.max(
                SphereField.MIN_RADIUS, Math.min(SphereField.MAX_RADIUS, t.getInt("SphereRadius")))
            : SphereField.DEFAULT_RADIUS;
    s.dome = !t.contains("Dome") || t.getBoolean("Dome");
    if (t.contains("Checkpoint"))
      s.checkpoint = CheckpointSettings.load(t.getCompound("Checkpoint"));
    s.cards = CardPassage.load(t.getCompound("CardPassage"));
    s.barrier = EntityFilter.load(t.getCompound("Barrier"));
    s.sensor = EntityFilter.load(t.getCompound("Sensor"));
    if (t.contains("Damage", 10)) s.damage = EntityFilter.load(t.getCompound("Damage"));
    var damageRules = t.getCompound("DamageDirections");
    for (var direction : Direction.values())
      if (damageRules.contains(direction.getName(), 10))
        s.damageDirections.set(
            direction, EntityFilter.load(damageRules.getCompound(direction.getName())));
    s.damageEnabled = t.getBoolean("DamageEnabled");
    float amount = t.contains("DamageAmount") ? t.getFloat("DamageAmount") : 2;
    s.damageAmount = Float.isFinite(amount) ? Math.max(0, Math.min(MAX_DAMAGE, amount)) : 0;
    s.damageInterval =
        t.contains("DamageInterval")
            ? Math.max(
                MIN_DAMAGE_INTERVAL, Math.min(MAX_DAMAGE_INTERVAL, t.getInt("DamageInterval")))
            : DEFAULT_DAMAGE_INTERVAL;
    s.fizzleEffects = !t.contains("FizzleEffects") || t.getBoolean("FizzleEffects");
    s.pattern = Math.max(0, Math.min(PATTERNS.size() - 1, t.getInt("Pattern")));
    if (t.contains("Palette")) s.palette = Math.max(0, Math.min(5, t.getInt("Palette")));
    if (t.contains("Intensity")) s.intensity = Math.max(0, Math.min(2, t.getInt("Intensity")));
    if (t.contains("Finish")) s.finish = Math.max(0, Math.min(6, t.getInt("Finish")));
    if (t.contains("Weather")) s.weather = t.getBoolean("Weather");
    if (t.contains("Environment")) s.environment = t.getBoolean("Environment");
    if (t.contains("Passage")) s.passage = t.getBoolean("Passage");
    if (t.contains("Footsteps")) s.footsteps = t.getBoolean("Footsteps");
    if (t.contains("ImpactEffects")) s.impactEffects = t.getBoolean("ImpactEffects");
    if (t.contains("Approach")) s.approach = t.getBoolean("Approach");
    if (t.contains("Shelter")) s.shelter = t.getBoolean("Shelter");
    if (t.contains("PassageSound")) s.passageSound = t.getBoolean("PassageSound");
    s.formation =
        Math.max(
            0,
            Math.min(
                com.zeromods.core.animation.PlanarProjection.PRESET_COUNT - 1,
                t.getInt("Formation")));
    s.customAccent = t.getBoolean("CustomAccent");
    s.particleColor = t.contains("ParticleColor") ? t.getInt("ParticleColor") & 0xFFFFFF : 0xFF55DD;
    s.sounds = !t.contains("Sounds") || t.getBoolean("Sounds");
    s.powerSounds = !t.contains("PowerSounds") || t.getBoolean("PowerSounds");
    s.impactSounds = !t.contains("ImpactSounds") || t.getBoolean("ImpactSounds");
    s.damageSounds = !t.contains("DamageSounds") || t.getBoolean("DamageSounds");
    s.soundStyle = Math.max(0, Math.min(FieldSounds.PALETTES - 1, t.getInt("SoundStyle")));
    var blocking = t.getCompound("BarrierDirections");
    var detection = t.getCompound("SensorDirections");
    for (var direction : Direction.values()) {
      if (blocking.contains(direction.getName(), 10))
        s.barrierDirections.set(
            direction, EntityFilter.load(blocking.getCompound(direction.getName())));
      if (detection.contains(direction.getName(), 10))
        s.sensorDirections.set(
            direction, EntityFilter.load(detection.getCompound(direction.getName())));
    }
    s.light = t.getBoolean("Light");
    s.visible = t.getBoolean("Visible");
    s.animation = t.getBoolean("Animation");
    s.railCentered = t.getBoolean("RailCentered");
    s.railNormal = Math.max(0, Math.min(2, t.getInt("RailNormal")));
    s.countItems = t.getBoolean("CountItems");
    s.sensorMode = Math.max(0, Math.min(2, t.getInt("SensorMode")));
    s.pulseTicks = Math.max(2, Math.min(40, t.getInt("PulseTicks")));
    s.inputMode = Math.max(0, Math.min(2, t.getInt("InputMode")));
    s.outputFace = Direction.from3DDataValue(Math.max(0, Math.min(5, t.getInt("OutputFace"))));
    s.inputFace = Direction.from3DDataValue(Math.max(0, Math.min(5, t.getInt("InputFace"))));
    if (s.inputFace == s.outputFace) s.inputFace = s.outputFace.getOpposite();
    // Older saves specify one input face without an any-side flag.
    s.inputAny = t.contains("InputAny") ? t.getBoolean("InputAny") : !t.contains("InputFace");
    return s;
  }
}

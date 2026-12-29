package com.zerotheabsolute.fieldemitters;

import net.minecraftforge.common.ForgeConfigSpec;

public final class FieldConfig {
  public static final ForgeConfigSpec SPEC;
  public static final ForgeConfigSpec CLIENT_SPEC;
  public static final ForgeConfigSpec.IntValue VISUAL_QUALITY, DETAIL, WEATHER_BUDGET, HARDWARE_FINISH;
  public static final ForgeConfigSpec.BooleanValue REFRACTION, MOVING_PARTS, QUIET_CROSSINGS;
  public static final ForgeConfigSpec.BooleanValue SHOW_GUIDES, PROTECT_REACH;
  public static final ForgeConfigSpec.IntValue ENERGY_PER_CELL;
  public static final ForgeConfigSpec.IntValue CAPACITY;
  public static final ForgeConfigSpec.IntValue TRANSFER;
  public static final ForgeConfigSpec.IntValue MAX_CONNECTION_DISTANCE;
  public static final ForgeConfigSpec.IntValue FIELD_RENDER_DISTANCE;

  public static final int DEFAULT_ENERGY_PER_CELL = 2;
  public static final int DEFAULT_CAPACITY = 100000;
  public static final int DEFAULT_TRANSFER = 10000;
  public static final int DEFAULT_CONNECTION_DISTANCE = 20;
  public static final int MAX_CONNECTION_DISTANCE_LIMIT = 128;
  public static final int DEFAULT_RENDER_DISTANCE = 128;

  static {
    var b = new ForgeConfigSpec.Builder();
    b.push("balance");
    ENERGY_PER_CELL =
        b.comment("FE consumed per projected field block each tick while a field is running.")
            .translation("configuration.fieldemitters.energyPerCellTick")
            .defineInRange("energyPerCellTick", DEFAULT_ENERGY_PER_CELL, 0, 10000);
    CAPACITY =
        b.comment("FE stored by each Field Emitter and Field Rail.")
            .translation("configuration.fieldemitters.emitterCapacity")
            .defineInRange("emitterCapacity", DEFAULT_CAPACITY, 1000, 1000000000);
    TRANSFER =
        b.comment("Maximum FE per tick an emitter or rail accepts from cables and generators.")
            .translation("configuration.fieldemitters.emitterTransferRate")
            .defineInRange("emitterTransferRate", DEFAULT_TRANSFER, 1, 1000000000);
    b.pop();
    b.push("fields");
    PROTECT_REACH =
        b.comment("Stop players from building, mining, using blocks or boarding vehicles through fields that block them.")
            .define("protectInteractions", true);
    MAX_CONNECTION_DISTANCE =
        b.comment("Maximum distance in blocks between linked emitter posts or opposing rails. Only loaded chunks can contain an active field.")
            .translation("configuration.fieldemitters.maxConnectionDistance")
            .defineInRange("maxConnectionDistance", DEFAULT_CONNECTION_DISTANCE, 2, MAX_CONNECTION_DISTANCE_LIMIT);
    b.pop();
    SPEC = b.build();
    var client = new ForgeConfigSpec.Builder();
    SHOW_GUIDES =
        client
            .comment("Show direction arrows while holding the tuner or previewing a connection.")
            .translation("configuration.fieldemitters.showDirectionGuides")
            .define("showDirectionGuides", true);
    FIELD_RENDER_DISTANCE =
        client
            .comment("Distance in blocks from the nearest part of a field at which it is drawn. Limited by loaded chunks; does not change field operation.")
            .translation("configuration.fieldemitters.fieldRenderDistance")
            .defineInRange("fieldRenderDistance", DEFAULT_RENDER_DISTANCE, 32, 512);
    client.translation("configuration.fieldemitters.visuals").push("visuals");
    VISUAL_QUALITY = client.comment("0 Minimal, 1 Balanced, 2 High, 3 Ultra, 4 Custom.")
        .translation("configuration.fieldemitters.quality").defineInRange("quality", 2, 0, 4);
    DETAIL = client.comment("Rendering detail in Custom mode. Higher levels smooth curved fields and draw finer effects.").translation("configuration.fieldemitters.detail").defineInRange("detail", 3, 0, 3);
    WEATHER_BUDGET = client.comment("Maximum nearby weather effects per frame in Custom mode.")
        .translation("configuration.fieldemitters.weatherBudget").defineInRange("weatherBudget", 240, 0, 1000);
    HARDWARE_FINISH = client.comment("Default for inventory models and hardware with no individual finish.")
        .translation("configuration.fieldemitters.hardwareFinish").defineInRange("hardwareFinish", 0, 0, 6);
    REFRACTION = client.translation("configuration.fieldemitters.refraction").define("refraction", true);
    MOVING_PARTS = client.translation("configuration.fieldemitters.movingParts").define("movingParts", true);
    QUIET_CROSSINGS = client.translation("configuration.fieldemitters.quietCrossings").define("quietCrossings", false);
    client.pop();
    CLIENT_SPEC = client.build();
  }

  public static int maxConnectionDistance() {
    return SPEC.isLoaded() ? MAX_CONNECTION_DISTANCE.get() : DEFAULT_CONNECTION_DISTANCE;
  }

  public static int fieldRenderDistance() {
    return CLIENT_SPEC.isLoaded() ? FIELD_RENDER_DISTANCE.get() : DEFAULT_RENDER_DISTANCE;
  }

  public static int energyPerCell() {
    return SPEC.isLoaded() ? ENERGY_PER_CELL.get() : DEFAULT_ENERGY_PER_CELL;
  }

  public static int capacity() {
    return SPEC.isLoaded() ? CAPACITY.get() : DEFAULT_CAPACITY;
  }

  public static int transfer() {
    return SPEC.isLoaded() ? TRANSFER.get() : DEFAULT_TRANSFER;
  }
}

package com.zerotheabsolute.fieldemitters;

import net.minecraftforge.common.ForgeConfigSpec;

public final class FieldConfig {
  public static final ForgeConfigSpec SPEC;
  public static final ForgeConfigSpec CLIENT_SPEC;
  public static final ForgeConfigSpec.BooleanValue SHOW_GUIDES;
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

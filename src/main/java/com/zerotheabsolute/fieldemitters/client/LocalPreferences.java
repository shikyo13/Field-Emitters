package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.FieldConfig;
import net.minecraft.nbt.CompoundTag;

/** Device preferences share the editor history but never go in a network packet. */
final class LocalPreferences {
  static CompoundTag read() {
    var data=new CompoundTag();
    data.putInt("Quality",FieldVisuals.quality());
    data.putInt("Detail",FieldConfig.DETAIL.get());
    data.putInt("Budget",FieldConfig.WEATHER_BUDGET.get());
    data.putInt("Inventory",FieldVisuals.finish());
    data.putBoolean("Glass",FieldConfig.REFRACTION.get());
    data.putBoolean("Motion",FieldConfig.MOVING_PARTS.get());
    data.putBoolean("Quiet",FieldConfig.QUIET_CROSSINGS.get());
    data.putBoolean("Guides",FieldConfig.SHOW_GUIDES.get());
    return data;
  }

  static void save(CompoundTag before,CompoundTag data) {
    var merged=read();
    for(String key:data.getAllKeys())
      if(!java.util.Objects.equals(data.get(key),before.get(key)))merged.put(key,data.get(key).copy());
    FieldConfig.VISUAL_QUALITY.set(merged.getInt("Quality"));
    FieldConfig.DETAIL.set(merged.getInt("Detail"));
    FieldConfig.WEATHER_BUDGET.set(merged.getInt("Budget"));
    FieldConfig.HARDWARE_FINISH.set(merged.getInt("Inventory"));
    FieldConfig.REFRACTION.set(merged.getBoolean("Glass"));
    FieldConfig.MOVING_PARTS.set(merged.getBoolean("Motion"));
    FieldConfig.QUIET_CROSSINGS.set(merged.getBoolean("Quiet"));
    FieldConfig.SHOW_GUIDES.set(merged.getBoolean("Guides"));
    FieldConfig.VISUAL_QUALITY.save();
  }
}

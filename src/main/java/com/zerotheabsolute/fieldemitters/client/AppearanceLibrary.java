package com.zerotheabsolute.fieldemitters.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zerotheabsolute.fieldemitters.ControlSettings;
import java.io.IOException;
import java.nio.file.*;
import net.minecraft.client.Minecraft;

/** Local styles cannot change access rules, radius, weather protection or energy use. */
final class AppearanceLibrary {
  private static final String[] NUMBERS={"Pattern","Palette","Intensity","Finish","Formation","ParticleColor"};
  private static final String[] FLAGS={"CustomAccent","Weather","Environment","Passage","Footsteps","Approach",
      "Animation","ImpactEffects"};
  private final Path folder=Minecraft.getInstance().gameDirectory.toPath().resolve("config/fieldemitters/styles");
  private final JsonObject[] slots=new JsonObject[6];

  AppearanceLibrary() {
    for(int i=0;i<slots.length;i++) {
      Path p=path(i);
      try {
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS) || Files.size(p)>8192) continue;
        JsonObject object=JsonParser.parseString(Files.readString(p)).getAsJsonObject();
        // Looks saved before this switch existed always showed impacts.
        if (!object.has("ImpactEffects")) object.addProperty("ImpactEffects",true);
        if (object.has("name") && object.get("name").getAsString().length()<=32) {
          restore(object,new ControlSettings());
          slots[i]=object;
        }
      } catch (IOException | RuntimeException ignored) {
        // A broken slot should not prevent loading the other styles.
      }
    }
  }

  private Path path(int i) { return folder.resolve("style-"+(i+1)+".json"); }
  String name(int slot) { return slots[slot]==null?"":slots[slot].get("name").getAsString(); }
  boolean used(int slot) { return slots[slot]!=null || Files.exists(path(slot)); }
  boolean available(int slot) { return slots[slot]!=null; }
  int restore(int slot,ControlSettings target) { return restore(slots[slot],target); }

  static void copy(ControlSettings from,ControlSettings target) {
    var src=from.save();
    var dest=target.save();
    for (String key:NUMBERS) dest.putInt(key,src.getInt(key));
    for (String key:FLAGS) dest.putBoolean(key,src.getBoolean(key));
    dest.putString("Projection",src.getString("Projection"));
    target.copyFrom(ControlSettings.load(dest));
  }

  private static int restore(JsonObject object,ControlSettings target) {
    int color=object.get("color").getAsInt();
    var tag=target.save();
    for(String key:NUMBERS) tag.putInt(key,object.get(key).getAsInt());
    for(String key:FLAGS) tag.putBoolean(key,object.get(key).getAsBoolean());
    tag.putString("Projection",object.get("Projection").getAsString());
    copy(ControlSettings.load(tag),target);
    return color&0xFFFFFF;
  }

  void remove(int slot) throws IOException {
    Files.deleteIfExists(path(slot));
    slots[slot]=null;
  }

  void rename(int slot,String name) throws IOException {
    var obj=slots[slot].deepCopy();
    obj.addProperty("name",name);
    obj.remove("PassageSound");
    obj.remove("Flow");
    write(slot,obj);
  }

  void save(int slot,String name,int color,ControlSettings s) throws IOException {
    var tag=s.save();
    var data=new JsonObject();
    data.addProperty("name",name);
    data.addProperty("color",color);
    for(String key:NUMBERS)data.addProperty(key,tag.getInt(key));
    for(String key:FLAGS)data.addProperty(key,tag.getBoolean(key));
    data.addProperty("Projection",tag.getString("Projection"));
    write(slot,data);
  }

  private void write(int slot,JsonObject data) throws IOException {
    Files.createDirectories(folder);
    var tmp=Files.createTempFile(folder,"style-", ".tmp");
    try {
      Files.writeString(tmp,data.toString());
      try { Files.move(tmp,path(slot),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
      catch (AtomicMoveNotSupportedException ex) { Files.move(tmp,path(slot),StandardCopyOption.REPLACE_EXISTING); }
      slots[slot]=data;
    } finally { Files.deleteIfExists(tmp); }
  }
}

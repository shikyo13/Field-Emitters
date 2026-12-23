package com.zerotheabsolute.fieldemitters.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zerotheabsolute.fieldemitters.ControlSettings;
import java.io.IOException;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.*;

/** Portable settings are deliberately a small allowlist, separate from world and access data. */
final class RuleShelf {
  private static final String[] FILTER={"Groups","Age","Directions","DirectionFrame","Crossings","OwnerExempt"};
  private static final String[][] FIELDS={
    {},
    {"SensorMode","CountItems","PulseTicks","OutputFace"},
    {"DamageEnabled","DamageAmount","DamageInterval","FizzleEffects"},
    {"Sounds","PowerSounds","ImpactSounds","DamageSounds","SoundStyle","PassageSound"},
    {"Visible","Light","Animation","Pattern","Palette","Intensity","Formation","Projection","Finish",
      "Weather","Environment","Passage","Footsteps","Approach","CustomAccent","ParticleColor","ImpactEffects"}
  };
  private final Path folder=Minecraft.getInstance().gameDirectory.toPath().resolve("config/fieldemitters/setups");
  static final int COUNT=8;
  private final JsonObject[] slots=new JsonObject[COUNT];

  RuleShelf() {
    for(int i=0;i<COUNT;i++) {
      Path p=path(i);
      try {
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>8192)continue;
        JsonObject data=JsonParser.parseString(Files.readString(p)).getAsJsonObject();
        // Setups saved before this switch existed always showed impacts.
        if(!data.has("ImpactEffects"))data.addProperty("ImpactEffects",1);
        String name=data.get("name").getAsString();
        int mask=data.get("sections").getAsInt();
        if(name.isBlank()||name.length()>32||mask<=0||mask>RuleDraft.FULL_MASK
            ||data.get("version").getAsInt()!=1)continue;
        var test=new RuleDraft(new ControlSettings(),0,false);
        transfer(data,mask,test,true);
        slots[i]=data;
      } catch(IOException | RuntimeException ignored) {
        // Keep unreadable slots intact until the player chooses to replace or remove one.
      }
    }
  }

  private Path path(int slot) { return folder.resolve("setup-"+(slot+1)+".json"); }
  boolean exists(int i) { return slots[i]!=null||Files.exists(path(i),LinkOption.NOFOLLOW_LINKS); }
  String name(int i) { return slots[i]==null?"":slots[i].get("name").getAsString(); }
  int sections(int i) { return slots[i]==null?0:slots[i].get("sections").getAsInt(); }

  private static void field(JsonObject data,String prefix,CompoundTag values,String key,boolean load) {
    String id=prefix+key;
    var value=values.get(key);
    if(!load) {
      if(value instanceof StringTag)data.addProperty(id,values.getString(key));
      else data.addProperty(id,((NumericTag)value).getAsNumber());
      return;
    }
    var entry=data.get(id);
    switch(value.getId()) {
      case Tag.TAG_BYTE -> values.putBoolean(key,entry.getAsInt()!=0);
      case Tag.TAG_INT -> values.putInt(key,entry.getAsInt());
      case Tag.TAG_FLOAT -> values.putFloat(key,entry.getAsFloat());
      case Tag.TAG_STRING -> values.putString(key,entry.getAsString());
      default -> throw new IllegalArgumentException(key);
    }
  }

  private static void transfer(JsonObject data,int mask,RuleDraft draft,boolean load) {
    var tag=draft.s.save();
    for(int i=0;i<FIELDS.length;i++) {
      if((mask&(1<<i))==0)continue;
      if(i<3) {
        String name=RuleDraft.RULES[i];
        for(String key:FILTER)field(data,name+".",tag.getCompound(name),key,load);
      }
      for(String key:FIELDS[i]) {
        if(load&&draft.link&&(i==1||key.equals("FizzleEffects")))continue;
        if(load&&key.equals("OutputFace")&&draft.s.inputFace.ordinal()==data.get(key).getAsInt())continue;
        field(data,"",tag,key,load);
      }
    }
    if(load)draft.s.copyFrom(ControlSettings.load(tag));
    if((mask&(1<<RuleDraft.LOOK))!=0) {
      if(load)draft.color=data.get("color").getAsInt()&0xFFFFFF;
      else data.addProperty("color",draft.color);
    }
  }

  void load(int i,int mask,RuleDraft draft) {
    transfer(slots[i],mask&sections(i)&(draft.link?RuleDraft.RULE_MASK:RuleDraft.FULL_MASK),draft,true);
  }

  void save(int i,String name,int mask,RuleDraft draft) throws IOException {
    var data=new JsonObject();
    data.addProperty("version",1);
    data.addProperty("name",name);
    data.addProperty("sections",mask);
    transfer(data,mask,draft,false);
    write(i,data);
  }

  void rename(int i,String name) throws IOException {
    var data=slots[i].deepCopy();
    data.remove("Flow");
    data.addProperty("name",name);
    write(i,data);
  }

  void remove(int i) throws IOException {
    Files.deleteIfExists(path(i));
    slots[i]=null;
  }

  private void write(int i,JsonObject data) throws IOException {
    Files.createDirectories(folder);
    Path tmp=Files.createTempFile(folder,"setup-",".tmp");
    try {
      Files.writeString(tmp,data.toString());
      try { Files.move(tmp,path(i),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
      catch(AtomicMoveNotSupportedException ex) { Files.move(tmp,path(i),StandardCopyOption.REPLACE_EXISTING); }
      slots[i]=data;
    } finally { Files.deleteIfExists(tmp); }
  }
}

package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.filter.CrossingSense;
import com.zeromods.core.filter.DirectionFrame;
import com.zeromods.core.filter.DirectionalRules;
import com.zerotheabsolute.fieldemitters.*;
import java.util.ArrayDeque;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/** One local transaction. A history entry includes all sections touched by one action. */
final class RuleDraft {
  static final int BLOCK=0, SENSOR=1, DAMAGE=2, SOUND=3, LOOK=4, FIELD=5, ACCESS=6, POWER=7, DEVICE=8;
  static final String[] RULES={"Barrier","Sensor","Damage"};
  static final int RULE_MASK=7, FULL_MASK=31;
  final boolean link;
  final ControlSettings s;
  CompoundTag base;
  boolean enabled=true, clearCounter;
  CompoundTag device=new CompoundTag();
  final ArrayDeque<CompoundTag> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
  int color;
  private CompoundTag current;
  int modified;

  RuleDraft(ControlSettings source,int tint,boolean link) {
    this.link=link;
    color=tint;
    s=ControlSettings.load(source.save());
    base=current=snapshot();
  }

  void begin(boolean power) {
    enabled=power;
    device=LocalPreferences.read();
    base=current=snapshot();
    modified=0;
    undo.clear();
    redo.clear();
  }

  boolean dirty() {return modified!=0;}
  boolean worldChanged() {return (modified&~(1<<DEVICE))!=0;}
  boolean localChanged() {return (modified&(1<<DEVICE))!=0;}

  private CompoundTag snapshot() {
    var value=SettingsPatch.snapshot(s,color,enabled);
    value.putBoolean("ClearCounter",clearCounter);
    value.put("Device",device.copy());
    return value;
  }
  CompoundTag current() { return current; }

  void change(Runnable operation) {
    operation.run();
    record();
  }

  void record() {
    var next=snapshot();
    if(current.equals(next))return;
    undo.push(current);
    if(undo.size()>24)undo.removeLast();
    redo.clear();
    update(next);
  }

  void history(boolean back) {
    var from=back?undo:redo;
    if(from.isEmpty())return;
    (back?redo:undo).push(current);
    var value=from.pop();
    s.copyFrom(ControlSettings.load(value.getCompound("Controls")));
    color=value.getInt("Color");
    enabled=value.getBoolean("Enabled");
    clearCounter=value.getBoolean("ClearCounter");
    device=value.getCompound("Device").copy();
    update(value);
  }

  private void update(CompoundTag next) {
    current=next;
    modified=0;
    var a=base.getCompound("Controls");
    var b=next.getCompound("Controls");
    for(String key:b.getAllKeys()) {
      if(java.util.Objects.equals(a.get(key),b.get(key)))continue;
      int index=switch(key) {
        case "Barrier","BarrierDirections" -> BLOCK;
        case "RailNormal","RailCentered","SphereRadius","Dome","Shelter" -> FIELD;
        case "InputAny","InputMode","InputFace" -> POWER;
        case "Checkpoint","Cards","CardPassage" -> ACCESS;
        case "Sensor","SensorDirections","SensorMode","OutputFace","CountItems","PulseTicks" -> SENSOR;
        case "Damage","DamageDirections","DamageAmount","DamageInterval","DamageEnabled","FizzleEffects" -> DAMAGE;
        case "Sounds","SoundStyle","DamageSounds","PowerSounds","ImpactSounds","PassageSound" -> SOUND;
        default -> LOOK;
      };
      modified|=1<<index;
    }
    if(clearCounter)modified|=1<<SENSOR;
    if(enabled!=base.getBoolean("Enabled"))modified|=1<<POWER;
    if(!device.equals(base.getCompound("Device")))modified|=1<<DEVICE;
    if(base.getInt("Color")!=color)modified|=1<<LOOK;
  }

  EntityFilter filter(int section) {
    return switch(section) {case BLOCK -> s.barrier;case SENSOR -> s.sensor;default -> s.damage;};
  }

  DirectionalRules<Direction,EntityFilter> directions(int section) {
    return switch(section) {case BLOCK -> s.barrierDirections;case SENSOR -> s.sensorDirections;default -> s.damageDirections;};
  }

  boolean hasDetails() {
    for(int i=0;i<3;i++) {
      var f=filter(i);
      if(!directions(i).overrides().isEmpty()||!f.included.isEmpty()||!f.excluded.isEmpty()
          ||!f.identity.isEmpty()||!f.entityTag.isEmpty()||!f.entityType.isEmpty()||!f.itemType.isEmpty()
          ||f.age!=0||f.inverted||f.playerMode!=0||f.mobMode!=0||f.itemMode!=0)return true;
    }
    return false;
  }

  void reset(int section) {
    if(section<0) {
      for(int i=0;i<=(link?DAMAGE:SOUND);i++)reset(i);
      if(!link) {
        var fresh=new ControlSettings();
        AppearanceLibrary.copy(fresh,s);
        color=0x52E5FF;
        s.light=s.visible=true;
        s.shelter=false;
        s.inputMode=fresh.inputMode;
        s.inputAny=true;
        s.inputFace=fresh.inputFace;
        s.outputFace=fresh.outputFace;
      }
      return;
    }
    if(section<SOUND) {
      var def=new ControlSettings();
      filter(section).copyFrom(section==BLOCK?def.barrier:section==SENSOR?def.sensor:def.damage);
      for(var d:Direction.values())directions(section).inherit(d);
      if(section==SENSOR&&!link) {
        s.sensorMode=def.sensorMode;
        s.countItems=false;
        s.pulseTicks=def.pulseTicks;
        s.outputFace=s.inputFace!=def.outputFace?def.outputFace:Direction.UP;
      }
      if(section==DAMAGE) {
        s.damageEnabled=false;
        s.damageAmount=def.damageAmount;
        s.damageInterval=def.damageInterval;
        if(!link)s.fizzleEffects=true;
      }
    } else if(section==SOUND&&!link){sound(0);s.soundStyle=0;}
  }

  void sound(int choice) {
    if(link)return;
    s.sounds=choice!=3;

    s.powerSounds=choice==0||choice==1;
    s.impactSounds=choice==0||choice==2;
    s.damageSounds=choice==0||choice==2;
    s.passageSound=false;
  }

  static void travel(EntityFilter f,Direction move,Direction inward,int choice) {
    if(inward!=null) {
      f.frame=DirectionFrame.RELATIVE;
      f.crossings=choice==0?CrossingSense.ALL:choice==1?CrossingSense.INWARD.bit():CrossingSense.OUTWARD.bit();
      f.directions=63;
    } else {
      f.frame=DirectionFrame.WORLD;
      f.directions=choice==0?63:1<<(choice==1?move:move.getOpposite()).ordinal();
    }
  }

  /** Preserve explicit exceptions. A preset never imports identities or changes who can manage a field. */
  void preset(String name,Direction forward,Direction inward) {
    if(link)return;
    if(name.equals("shelter")){s.shelter=true;return;}
    if(name.equals("bridge")) {
      s.railNormal=Direction.Axis.Y.ordinal();
      s.railCentered=false;
      s.barrier.groups=63;
      s.barrier.exemptOwner=false;
      travel(s.barrier,Direction.DOWN,null,1);
      s.damageEnabled=false;
      return;
    }
    var b=s.barrier;
    var detector=s.sensor;
    var damage=s.damage;
    b.groups=0;b.exemptOwner=true;
    s.damageEnabled=false;
    s.sensorMode=0;
    s.countItems=false;
    travel(b,forward,inward,0);
    switch(name) {
      case "guard" -> b.groups=1;
      case "private" -> b.groups=4;
      case "entry","exit" -> {
        b.groups=63;
        travel(b,forward,inward,name.equals("entry")?2:1);
      }
      case "pets","contain" -> {
        b.groups=name.equals("pets")?2:1;
        travel(b,forward,inward,2);
      }
      case "alarm","counter","items" -> {
        boolean alarm=name.equals("alarm"),items=name.equals("items");
        if(alarm)b.groups=1;
        detector.groups=alarm?1:items?8:4;
        detector.exemptOwner=false;
        travel(detector,forward,inward,0);
        s.sensorMode=alarm?2:1;
        s.countItems=items;
      }
      case "gate" -> {
        b.groups=detector.groups=damage.groups=1;
        damage.exemptOwner=true;
        for(var f:new EntityFilter[]{b,detector,damage})travel(f,forward,inward,inward!=null&&forward!=inward?2:1);
        detector.exemptOwner=false;
        s.sensorMode=2;
        s.damageEnabled=true;
        s.damageAmount=2;
        s.damageInterval=20;
      }
      case "open" -> { }
      default -> throw new IllegalArgumentException(name);
    }
  }
}

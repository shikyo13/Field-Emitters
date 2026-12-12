package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/** The guide drives the same examples as the tuner from its seekable lesson clock. */
public final class QuickLesson {
  private int step=-1;
  private CrossingScene crossing;
  private AppearancePreview preview;
  private FieldButton[] options;
  private String outcome, detection;
  private boolean blocked;

  private void select(int next) {
    step=next;
    var source=new EmitterEntity(BlockPos.ZERO,FieldEmitters.EMITTER.get().defaultBlockState());
    source.setLevel(Minecraft.getInstance().level);
    var draft=new RuleDraft(source.controls,0x61DAFF,false);
    draft.preset(step==2?"counter":"gate",Direction.SOUTH,null);
    var probe=new RuleProbe(source,draft.s);
    var who=probe.actor(probe.find(step==2?4:1));
    Direction move=step==1?Direction.NORTH:Direction.SOUTH;
    var result=probe.evaluate(draft.s,draft.s,who,move,null);
    preview=new AppearancePreview(source,draft.s);
    preview.yaw=136;
    crossing=new CrossingScene(who,result,move,false,draft.s.pulseTicks);
    blocked=result.blocked();
    outcome=SetupScreen.text(blocked?"blocked":"passes");
    if(result.hit())outcome+="   /   "+SetupScreen.common("damage",(int)draft.s.damageAmount+" HP");
    detection=UiText.text(ControlTab.SENSOR.translationKey())+"   /   "+
        SetupScreen.text(result.contact()?"touch":result.pulse()?"pulse":"notTriggered");
    String[] labels=switch(step) {
      case 0 -> new String[]{UiText.text(ControlTab.PRESETS.translationKey()),SetupScreen.text("gate"),SetupScreen.text("as",who.name())};
      case 1 -> new String[]{SetupScreen.text("test"),UiText.direction(Direction.SOUTH)+" → "+UiText.direction(Direction.NORTH),
          SetupScreen.text("as",who.name())};
      case 2 -> new String[]{SetupScreen.text("counter"),UiText.text(ControlTab.SENSOR.translationKey()),
          SetupScreen.common("pulse_on_crossing")};
      default -> new String[]{SetupScreen.text("mine"),SetupScreen.text("savePreset"),SetupScreen.text("undo"),
          SetupScreen.text("applyNetwork")};
    };
    options=new FieldButton[labels.length];
    for(int i=0;i<options.length;i++)options[i]=new FieldButton(280,37+i*26,190,22,
        Component.literal(labels[i]),b->{},false);
  }

  public void draw(GuiGraphics g,int index,double seconds) {
    if(index!=step)select(index);
    double time=Math.max(0,seconds-1.2);
    if(step==3)time=0;
    if(time<CrossingScene.CONTACT)preview.clearImpact();
    if(step==3) {
      g.fill(0,0,267,180,0xFF0D2030);
      for(int i=0;i<3;i++) {
        String action=UiText.text((i==0?ControlTab.BLOCKING:i==1?ControlTab.SENSOR:ControlTab.DAMAGE).translationKey());
        int y=58+i*23;
        g.fill(20,y,245,y+18,0xFF173849);
        g.fill(20,y,23,y+18,0xFF6AEADD);
        g.drawString(Minecraft.getInstance().font,action,31,y+5,0xFFE6F8FF,false);
      }
      g.drawString(Minecraft.getInstance().font,SetupScreen.text("mine"),20,35,0xFF99F6E0,false);
    } else {
      preview.crossing(g,1,1,266,178,0x61DAFF,crossing,time,blocked&&time>=CrossingScene.CONTACT&&time<3.4);
    }
    var font=Minecraft.getInstance().font;
    g.fill(270,0,480,180,0xFF101F2F);
    g.drawString(font,UiText.text(ControlTab.PRESETS.translationKey()),282,16,0xFFBBF8FF,false);
    int active=Math.min((int)(seconds/1.45),options.length-1);
    for(int i=0;i<options.length;i++) {
      var button=options[i];
      button.render(g,-100,-100,0);
      if(i==active)g.fill(280,button.getY(),283,button.getY()+22,0xFF75F1DB);
    }
    if(time>=CrossingScene.CONTACT+(blocked?0:crossing.clearance())) {
      g.drawString(font,font.plainSubstrByWidth(outcome,187),282,135,blocked?0xFFFFBD83:0xFF74E1B6,false);
      g.drawString(font,font.plainSubstrByWidth(detection,187),282,153,0xFFFFD98E,false);
    }
  }
}

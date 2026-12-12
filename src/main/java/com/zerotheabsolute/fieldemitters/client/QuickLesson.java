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
  private String outcome;
  private boolean blocked;

  private void select(int next) {
    step=next;
    var source=new EmitterEntity(BlockPos.ZERO,FieldEmitters.EMITTER.get().defaultBlockState());
    source.setLevel(Minecraft.getInstance().level);
    var draft=new RuleDraft(source.controls,0x61DAFF,false);
    draft.preset(step==2?"counter":step==3?"guard":"gate",Direction.SOUTH,null);
    var probe=new RuleProbe(source,draft.s);
    var who=probe.actor(probe.find(step==2?4:step==3?2:1));
    Direction move=step==1?Direction.NORTH:Direction.SOUTH;
    var result=probe.evaluate(draft.s,draft.s,who,move,null);
    preview=new AppearancePreview(source,draft.s);
    preview.yaw=136;
    crossing=new CrossingScene(who,result,move,false,draft.s.pulseTicks);
    blocked=result.blocked();
    outcome=SetupScreen.text(blocked?"blocked":"passes")+"   /   "+
        (result.hit()?"2 HP":result.pulse()?SetupScreen.text("pulse"):SetupScreen.common("off"));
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
    if(time<CrossingScene.CONTACT)preview.clearImpact();
    preview.crossing(g,1,1,266,178,0x61DAFF,crossing,time,blocked&&time>=CrossingScene.CONTACT&&time<3.4);
    var font=Minecraft.getInstance().font;
    g.fill(270,0,480,180,0xFF101F2F);
    g.drawString(font,UiText.text(ControlTab.PRESETS.translationKey()),282,16,0xFFBBF8FF,false);
    int active=Math.min((int)(seconds/1.45),options.length-1);
    for(int i=0;i<options.length;i++) {
      var button=options[i];
      button.render(g,-100,-100,0);
      if(i==active)g.fill(280,button.getY(),283,button.getY()+22,0xFF75F1DB);
    }
    if(time>=CrossingScene.CONTACT)g.drawString(font,font.plainSubstrByWidth(outcome,187),282,154,
        blocked?0xFFFFBD83:0xFF74E1B6,false);
  }
}

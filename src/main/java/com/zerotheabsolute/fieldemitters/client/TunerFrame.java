package com.zerotheabsolute.fieldemitters.client;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static com.zerotheabsolute.fieldemitters.client.SetupScreen.*;

/** Shared navigation, edit target and transaction controls for every page. */
final class TunerFrame {
  static final int NAV=128, BODY=590, HEIGHT=434;
  private static final ControlTab[] CHANGED={ControlTab.BLOCKING,ControlTab.SENSOR,ControlTab.DAMAGE,
      ControlTab.SOUNDS,ControlTab.APPEARANCE,ControlTab.FIELD,ControlTab.ACCESS,ControlTab.OVERVIEW};
  private final ControlScreen parent;
  private final int x,y,end;
  private final String heading;
  private final Consumer<FieldButton> add;
  private final FieldButton undo,redo,discard,apply;
  private String pending="";
  private int previous=-1;

  TunerFrame(ControlScreen parent, int x, int y, int body, ControlTab tab,
      Consumer<FieldButton> add, Consumer<Boolean> history) {
    this.parent=parent;
    this.x=x;
    this.y=y;
    this.end=x+NAV+body;
    this.heading=parent.scopeName();
    this.add=add;
    var draft=parent.revision;
    int index=0;
    for(var section:ControlTab.values()) {
      var b=button(x+6,y+40+index*27,NAV-12,25,Component.translatable(section.translationKey()).getString(),
          section==tab,()->parent.open(section)).navigation(section);
      if(draft.link && (section==ControlTab.SOUNDS||section==ControlTab.APPEARANCE||
          section==ControlTab.FIELD||section==ControlTab.ACCESS)) {
        b.withTooltip(common("this_setting_belongs_to_the_emitter_in_connections")).active=false;
      }
      index++;
    }
    button(x+8,y+336,NAV-16,21,UiText.text("screen.fieldemitters.guide.open"),false,parent::guide);
    button(x+8,y+361,NAV-16,21,com.zerotheabsolute.fieldemitters.client.tutorial.FieldTutorial.text("all").getString(),
        false,parent::lessons);
    button(end-75,y+9,66,20,common("close"),false,parent::onClose);
    undo=button(x+8,y+401,54,23,text("undo"),false,()->history.accept(true));
    redo=button(x+66,y+401,54,23,text("redo"),false,()->history.accept(false));
    discard=button(end-221,y+401,78,23,text("discard"),false,parent::discard);
    apply=button(end-139,y+401,130,23,text(draft.link?"applyLink":"applyNetwork"),true,parent::apply);
    sync();
  }

  private FieldButton button(int x,int y,int w,int h,String label,boolean selected,Runnable action) {
    var b=new FieldButton(x,y,w,h,Component.literal(label),unused->action.run(),selected);
    add.accept(b);
    return b;
  }

  FieldButton applyButton() { return apply; }

  void sync() {
    var draft=parent.revision;
    boolean ready=!parent.sending();
    undo.active=ready&&!draft.undo.isEmpty();
    redo.active=ready&&!draft.redo.isEmpty();
    discard.active=ready&&draft.dirty();
    apply.active=discard.active&&parent.permitted();
    if(previous==draft.modified)return;
    previous=draft.modified;
    var list=new java.util.StringJoiner(" · ");
    for(int i=0;i<CHANGED.length;i++)if((previous&(1<<i))!=0)
      list.add(Component.translatable(CHANGED[i].translationKey()).getString());
    if(draft.localChanged())list.add(AppearanceScreen.text("local"));
    pending=previous==0?text("clean"):text("pending")+"   "+list;
    apply.setMessage(Component.literal(text(draft.localChanged()&&!draft.worldChanged()?"applyLocal":
        draft.link?"applyLink":"applyNetwork")+(draft.link?" "+parent.linkNumber():"")));
    apply.withTooltip(parent.permitted()?pending:parent.status());
  }

  void draw(GuiGraphics g,int width,int height) {
    var font=Minecraft.getInstance().font;
    int bottom=y+HEIGHT;
    g.fill(0,0,width,height,0xB5080F19);
    g.fill(x,y,end,bottom,0xFF111D2C);
    g.fill(x+1,y+35,x+NAV,bottom-42,0xFF0C1723);
    g.fill(x,y,end,y+2,0xFF000000|parent.revision.color);
    g.fill(x,y+34,end,y+35,0xFF284053);
    g.fill(x,y+392,end,y+393,0xFF345063);
    g.renderItem(parent.tuner,x+10,y+10);
    g.drawString(font,font.plainSubstrByWidth(common("controls"),NAV-35),x+31,y+15,0xFF9CEDF0,false);
    g.drawString(font,font.plainSubstrByWidth(heading,end-x-NAV-92),x+NAV+12,y+14,0xFFDEF4FF,false);
    int available=end-x-NAV-235;
    String status=parent.status();
    if(!status.isEmpty()) {
      g.drawString(font,font.plainSubstrByWidth(status,available),x+NAV+4,y+401,0xFFFFC483,false);
    }
    g.drawString(font,font.plainSubstrByWidth(pending,available),x+NAV+4,y+(status.isEmpty()?409:414),
        previous==0?0xFF91ACBE:0xFFFFD18E,false);
  }
}

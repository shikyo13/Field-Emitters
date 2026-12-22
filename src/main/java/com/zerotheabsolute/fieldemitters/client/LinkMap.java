package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.client.FittedScreen;
import com.zerotheabsolute.fieldemitters.EmitterEntity;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** North-up view of the connections known to this emitter, with height shown on each endpoint. */
final class LinkMap extends FittedScreen {
  private final ControlScreen parent;
  private final List<FieldConnection> links;
  private int left,top,selected,first;
  private final BlockPos origin;
  private final int range;
  LinkMap(ControlScreen parent,EmitterEntity emitter,int index) {
    super(Component.literal(SetupScreen.text("map")));
    this.parent=parent;
    origin=emitter.getBlockPos();
    links=FieldConnection.of(emitter);
    selected=Math.max(0,index);
    first=selected/6*6;
    range=links.stream().mapToInt(l->Math.max(Math.abs(l.endpoint().getX()-origin.getX()),
        Math.abs(l.endpoint().getZ()-origin.getZ()))).max().orElse(1);
  }

  private void button(int x,int y,int w,int h,String label,boolean selected,Runnable action) {
    addRenderableWidget(new FieldButton(left+x,top+y,w,h,Component.literal(label),b->action.run(),selected));
  }

  @Override protected void init() {
    fit(512,304);
    left=(width-512)/2;top=(height-304)/2;
    for(int i=first;i<Math.min(links.size(),first+6);i++) {
      int id=i;
      var endpoint=links.get(i).endpoint();
      String detail=links.get(i).custom()?SetupScreen.common("custom"):
          SetupScreen.common("default_rules_for_this_emitter");
      addRenderableWidget(new FieldButton(left+258,top+37+32*(i-first),242,29,
          Component.literal((i+1)+"   /   "+endpoint.toShortString()),b->{
            selected=id;clearWidgets();init();
          },selected==i).detail(detail));
    }
    if(links.size()>6) {
      button(258,231,119,20,"◀",false,()->{first=first>0?first-6:(links.size()-1)/6*6;selected=first;clearWidgets();init();});
      button(381,231,119,20,"▶",false,()->{first=first+6<links.size()?first+6:0;selected=first;clearWidgets();init();});
    }
    button(12,267,79,24,AppearanceScreen.text("cancel"),false,this::onClose);
    button(95,267,157,24,SetupScreen.common("default_rules_for_this_emitter"),false,parent::inspectNetwork);
    button(258,267,242,24,SetupScreen.text("testLink")+" "+(selected+1),true,()->parent.inspect(links.get(selected)));
  }

  @Override public void onClose() {parent.returnTo(ControlTab.OVERVIEW);}
  @Override public void tick() {if(!parent.canConfigure())minecraft.setScreen(null);}
  @Override public boolean isPauseScreen(){return false;}
  @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial) {}
  @Override public void render(GuiGraphics g,int mx,int my,float partial) {
    beginFit(g);
    g.fill(0,0,width,height,0xB5080F19);
    g.fill(left,top,left+512,top+304,0xFF111D2C);
    g.fill(left,top,left+512,top+2,0xFF62DFE2);
    g.drawString(font,title,left+14,top+14,0xFFBEFAFF,false);
    g.drawString(font,origin.toShortString(),left+260,top+14,0xFFB9CBDC,false);
    int cx=left+131,cy=top+145;
    g.fill(cx-119,cy-108,cx+119,cy+108,0xFF0C1723);
    for(int i=-100;i<=100;i+=20) {
      g.fill(cx+i,cy-106,cx+i+1,cy+106,0xFF1C3041);
      g.fill(cx-118,cy+i,cx+118,cy+i+1,0xFF1C3041);
    }
    g.drawString(font,"↑ "+UiText.direction(net.minecraft.core.Direction.NORTH),cx-109,cy-99,0xFFADC4D5,false);
    for(int n=0;n<links.size();n++) {
      int id=(selected+1+n)%links.size();
      var pos=links.get(id).endpoint();
      int dx=(pos.getX()-origin.getX())*89/Math.max(1,range);
      int dz=(pos.getZ()-origin.getZ())*89/Math.max(1,range);
      if(dx==0&&dz==0)dz=pos.getY()>origin.getY()?-46:46;
      int ink=id==selected?0xFF75F2E3:0xFF587F97;
      for(int i=0;i<90;i++) {
        int x=cx+dx*i/90,y=cy+dz*i/90;
        g.fill(x-1,y-1,x+1,y+1,ink);
      }
      g.fill(cx+dx-8,cy+dz-8,cx+dx+9,cy+dz+9,ink);
      String number=Integer.toString(id+1);
      // Dark digits on a bright marker smear with a shadow behind them.
      g.drawString(font,number,cx+dx+1-font.width(number)/2,cy+dz-3,0xFF132A36,false);
    }
    g.fill(cx-5,cy-5,cx+6,cy+6,0xFFFFFFFF);
    super.render(g,fitMouse(mx),fitMouse(my),partial);
    endFit(g);
  }
}

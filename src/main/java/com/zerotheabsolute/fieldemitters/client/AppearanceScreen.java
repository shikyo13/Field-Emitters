package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.client.FittedScreen;
import com.zerotheabsolute.fieldemitters.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Try a complete look on a detached field before submitting a single network edit. */
final class AppearanceScreen extends FittedScreen {
  private static final int W=570, H=360, R=292, PANEL=264, VIEW=266;
  private static final String[] TABS={"field","hardware","response","library","quality"};
  private static final int[] SWATCHES={0x58F6CF,0x53DFFF,0x5973FC,0xA577FF,0xF779B8,0xFF545A,0xFFA553,0xF6FAFF};
  private static final String[] HUES={"aqua","cyan","blue","purple","pink","red","orange","white"};
  private final ControlScreen parent;
  private final EmitterEntity emitter;
  private final ControlSettings s;
  private final AppearancePreview preview;
  private TunerFrame frame;
  private boolean tutorial;
  AppearanceScreen lesson() {tutorial=true;return this;}

  net.minecraft.client.gui.components.AbstractWidget focus(String lesson) {
    int y=switch(lesson){case "studio" -> 256;case "formations" -> 289;default -> 93;};
    for(var child:children())if(child instanceof FieldButton b && b.getY()==top+y &&
        b.getX()==left+(lesson.equals("studio")?77:lesson.equals("formations")?R:R+134))return b;
    return null;
  }
  private int left,top,tab,color;
  private int quality=FieldVisuals.quality(), detail=FieldConfig.DETAIL.get();
  private int budget=FieldConfig.WEATHER_BUDGET.get(), defaultFinish=FieldVisuals.finish();
  private boolean glass=FieldConfig.REFRACTION.get(), parts=FieldConfig.MOVING_PARTS.get();
  private boolean quiet=FieldConfig.QUIET_CROSSINGS.get();
  private boolean dragging;
  private net.minecraft.client.resources.sounds.SimpleSoundInstance audition;
  private long lastSample;

  private void audition(boolean impact) {
    if (!parent.testAudio || !s.sounds || minecraft.player==null || (impact && !s.impactSounds)) return;
    long now=System.nanoTime();
    if (now-lastSample<120_000_000L) return;
    lastSample=now;
    var player=minecraft.player;
    var voice=preview.hardware
        ? new FieldSounds.Voice(emitter.isRail()?MechanicalSounds.RAIL.get():
            emitter.isTower()?MechanicalSounds.TOWER.get():MechanicalSounds.POST.get(),.38f,1f)
        : FieldSounds.voice(s.soundStyle,impact?2:0);
    if (!preview.hardware && !impact && !s.powerSounds) return;
    stopSample();
    float gain=!preview.hardware&&impact&&s.soundStyle==1?.8f:1f;
    audition=new net.minecraft.client.resources.sounds.SimpleSoundInstance(voice.sound(),
        net.minecraft.sounds.SoundSource.BLOCKS,voice.volume()*gain,voice.pitch(),
        net.minecraft.util.RandomSource.create(),player.getX(),player.getEyeY(),player.getZ());
    minecraft.getSoundManager().play(audition);
  }

  private void stopSample() {
    if (audition!=null&&minecraft.getSoundManager().isActive(audition)) minecraft.getSoundManager().stop(audition);
    audition=null;
  }

  @Override public void removed() {
    stopSample();
    super.removed();
  }

  private void strike(double u,double v) {
    preview.strike(u,v);
    audition(true);
  }

  private double dx,dy;

  AppearanceScreen(ControlScreen parent,EmitterEntity emitter) {
    super(Component.literal(text("title")));
    this.parent=parent;
    this.emitter=emitter;
    revision=parent.revision;
    s=revision.s;
    readPreferences();
    preview=new AppearancePreview(emitter,s,emitter.isRail()&&RailGeometry.normal(s,
        emitter.getBlockState(),emitter.getBlockState().getValue(RailBlock.FACING))==net.minecraft.core.Direction.Axis.Y);
  }

  static String text(String key) { return UiText.text("screen.fieldemitters.studio."+key); }
  private static String common(String key) { return UiText.text("screen.fieldemitters.control."+key); }
  private static String choice(String key,boolean value) { return text(key)+": "+common(value?"on":"off"); }
  private static String pair(String key,String value) { return text(key)+": "+value; }
  private String pattern() { return common(ControlSettings.PATTERNS.get(s.pattern)); }
  private final RuleDraft revision;

  private void readPreferences() {
    var data=revision.device;
    color=revision.color;
    quality=data.getInt("Quality");
    detail=data.getInt("Detail");
    defaultFinish=data.getInt("Inventory");
    budget=data.getInt("Budget");
    glass=data.getBoolean("Glass");
    parts=data.getBoolean("Motion");
    quiet=data.getBoolean("Quiet");
  }

  private void refresh() {
    revision.color=color;
    var data=revision.device;
    data.putInt("Quality",quality);
    data.putInt("Detail",detail);
    data.putInt("Budget",budget);
    data.putInt("Inventory",defaultFinish);
    data.putBoolean("Glass",glass);
    data.putBoolean("Motion",parts);
    data.putBoolean("Quiet",quiet);
    if(!tutorial)parent.edited();
    revision.record();
    clearWidgets();init();
  }

  private void history(boolean back) {
    revision.history(back);
    readPreferences();
    refresh();
  }

  private void resetSection() {
    var defaults=new ControlSettings();
    switch(tab) {
      case 0 -> {
        s.pattern=defaults.pattern;s.palette=defaults.palette;s.intensity=defaults.intensity;
        s.animation=defaults.animation;s.formation=defaults.formation;s.projection=defaults.projection;
        color=0x52E5FF;s.customAccent=false;s.particleColor=defaults.particleColor;
      }
      case 1 -> {s.finish=0;defaultFinish=0;}
      case 2 -> {
        s.weather=s.environment=s.approach=false;
        s.impactEffects=s.passage=s.footsteps=true;
      }
      case 4 -> {quality=2;detail=3;budget=240;glass=parts=true;quiet=false;}
    }
    refresh();
  }

  private FieldButton button(int x,int y,int w,int h,String label,boolean current,Runnable action) {
    return addRenderableWidget(new FieldButton(left+x,top+y,w,h,Component.literal(label),
        b -> action.run(),current));
  }
  private FieldButton setting(int row,String label,boolean selected,Runnable action) {
    return button(R,69+row*25,PANEL,21,label,selected,()->{ action.run();refresh(); });
  }
  private FieldButton toggle(int row,String key,boolean value,Consumer<Boolean> action) {
    return setting(row,choice(key,value),value,()->action.accept(!value)).setting().withTooltip(text(key+"Hint"));
  }
  @Override protected void init() {
    fit(TunerFrame.NAV+TunerFrame.BODY,TunerFrame.HEIGHT);
    int x=(width-TunerFrame.NAV-TunerFrame.BODY)/2,y=(height-TunerFrame.HEIGHT)/2;
    left=x+TunerFrame.NAV+10;
    top=y+35;
    frame=new TunerFrame(parent,x,y,TunerFrame.BODY,ControlTab.APPEARANCE,
        b->addRenderableWidget(b),this::history);
    button(225,8,129,20,SetupScreen.text("testAudio",common(parent.testAudio?"on":"off")),
        parent.testAudio,()->{parent.testAudio=!parent.testAudio;stopSample();refresh();}).quiet()
        .withTooltip(SetupScreen.text("testHelp"));
    button(361,8,96,20,SetupScreen.text("resetSection"),false,this::resetSection);
    button(461,8,97,20,SetupScreen.text("advanced"),false,
        ()->parent.advanced(ControlTab.APPEARANCE,null,false));
    for(int i=0;i<TABS.length;i++) {
      int id=i;
      if(i==3)continue;
      button(12+138*(i>3?i-1:i),36,133,22,text(TABS[i]),tab==id,()->{
        stopSample();tab=id;preview.hardware=tab==1;preview.compact=false;refresh();
      });
    }
    button(12,256,62,20,text("replay"),false,()->{preview.replay();audition(false);refresh();}).quiet();
    if(preview.hardware) {
      button(77,256,65,20,text(preview.compact?"extended":"folded"),preview.compact,()->{
        stopSample();preview.compact=!preview.compact;
        refresh();
      });
    } else button(77,256,65,20,text("hit"),false,()->strike(.66,.43)).quiet();
    button(145,256,58,20,text(preview.night?"day":"night"),false,()->{preview.night=!preview.night;refresh();}).withTooltip(text("light"));
    button(206,256,72,20,text("reset"),false,()->preview.yaw=-24);
    for (int i=0;i<8;i++) {
      int value=SWATCHES[i];
      addRenderableWidget(new FieldButton(left+12+i*34,top+282,28,17,Component.literal(common(HUES[i])),
          b->{ color=value;if(s.pattern==5)s.palette=5;refresh(); },color==value,value).withTooltip(common(HUES[i])));
    }
    button(12,305,129,21,pair("strength",text("level"+s.intensity)),false,
        ()->{s.intensity=(s.intensity+1)%3;refresh();});
    button(146,305,132,21,UiText.text("screen.fieldemitters.control.animate_field_pattern",common(s.animation?"on":"off")),
        s.animation,()->{s.animation=!s.animation;refresh();});
    switch(tab) {
      case 0 -> field();
      case 1 -> hardware();
      case 2 -> response();
      case 4 -> graphics();
    }
  }

  private void field() {
    for(int i=0;i<ControlSettings.PATTERNS.size();i++) {
      int id=i;
      button(R+134*(i%2),69+i/2*24,130,21,common(ControlSettings.PATTERNS.get(i)),
          i==s.pattern,()->{s.pattern=id;refresh();});
    }
    if(s.pattern==FieldVisuals.AURORA)
      button(R+134,261,130,21,text("palette"+s.palette),false,()->{s.palette=(s.palette+1)%6;refresh();});
    String title=emitter.isTower()?UiText.formation(s.projection):UiText.formation(s.formation);
    button(R,289,PANEL,25,UiText.text("screen.fieldemitters.control.formation",title),false,()->{
      if(emitter.isTower())s.projection=s.projection.next();
      else s.formation=(s.formation+1)%com.zeromods.core.animation.PlanarProjection.PRESET_COUNT;
      preview.replay();refresh();
    });
  }

  private void hardware() {
    for(int i=0;i<=6;i++){
      int id=i;
      setting(i,text("finish"+i),s.finish==i,()->s.finish=id);
    }
    setting(8,pair("inventory",text("finish"+defaultFinish)),false,()->defaultFinish=(defaultFinish+1)%7).setting()
        .withTooltip(text("inventoryHint"));
  }

  private void response() {
    int row=0;
    toggle(row++,"impactEffect",s.impactEffects,v->s.impactEffects=v);
    toggle(row++,"passage",s.passage,v->s.passage=v);
    toggle(row++,"approach",s.approach,v->s.approach=v);
    if(emitter.isRail()) toggle(row++,"footsteps",s.footsteps,v->s.footsteps=v);
    toggle(row++,"weather",s.weather,v->s.weather=v);
    // Only domes and spheres draw biome and dimension effects.
    if(emitter.isTower()) toggle(row,"environment",s.environment,v->s.environment=v);
  }

  private int renderingDetail() { return quality==4?detail:quality; }
  private int weatherLimit() { return quality==4?budget:FieldWeather.budget(quality); }

  private void graphics() {
    for(int i=0;i<5;i++) {
      int id=i;
      setting(i,text("quality"+i),quality==i,()->quality=id);
    }
    setting(5,pair("detail",text("quality"+renderingDetail())),false,()->detail=(detail+1)%4)
        .setting().withTooltip(text("detailHint")).active=quality==4;
    setting(6,pair("drops",Integer.toString(weatherLimit())),false,()->{
      budget=budget>=1000?0:Math.min(1000,budget<60?60:budget*2);
    }).setting().withTooltip(text("dropsHint")).active=quality==4;
    toggle(7,"refraction",quality==4?glass:quality==3,v->glass=v).active=quality==4;
    toggle(8,"motion",quality==4?parts:quality>=1,v->parts=v).active=quality==4;
    toggle(9,"quiet",quiet,v->quiet=v);
  }

  @Override public void onClose() {parent.onClose();}
  @Override public boolean isPauseScreen() { return false; }
  @Override public void tick() { if(!parent.canConfigure()) minecraft.setScreen(null); }
  @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial) {}

  private boolean inside(int x,int y) {
    return x>=left+12 && x<left+278 && y>=top+69 && y<top+250;
  }
  @Override public boolean mouseClicked(double x,double y,int b) {
    if (b==0 && inside(fitMouse((int)x),fitMouse((int)y))) {
      dragging=true;dx=x;dy=y;return true;
    }
    return super.mouseClicked(x,y,b);
  }
  @Override public boolean mouseDragged(double x,double y,int b,double mx,double my) {
    if(dragging) { preview.yaw+=mx*.72f;return true; }
    return super.mouseDragged(x,y,b,mx,my);
  }
  @Override public boolean mouseReleased(double x,double y,int b) {
    if(dragging) {
      dragging=false;
      if(Math.abs(x-dx)+Math.abs(y-dy)<3 && !preview.hardware)
        strike(Mth.clamp((fitMouse((int)x)-left-12)/266.,0,1),Mth.clamp((fitMouse((int)y)-top-69)/181.,0,1));
      return true;
    }
    return super.mouseReleased(x,y,b);
  }

  private void label(GuiGraphics g,String value,int x,int y,int max,int tint) {
    g.drawString(font,font.plainSubstrByWidth(value,max),left+x,top+y,tint,false);
  }
  @Override public void render(GuiGraphics g,int mx,int my,float partial) {
    beginFit(g);
    mx=fitMouse(mx);my=fitMouse(my);
    frame.draw(g,width,height);
    g.fill(left+285,top+65,left+286,top+327,0xFF2E4255);
    String value=preview.hardware?pair("finish",text("finish"+s.finish))
        :UiText.text("screen.fieldemitters.control.pattern",pattern());
    label(g,tab==4?text("local"):value,13,14,207,0xFFF1FAFF);
    if(!tutorial)drawExample(g);
    if(tab==1) {
      int y=304;
      for(var line:font.split(Component.literal(text("inventoryHint")),PANEL)) {
        g.drawString(font,line,left+R,top+y,0xFFA7C5D3,false);y+=10;
        if(y>338)break;
      }
    }
    label(g,text(preview.hardware?"rotate":"gesture"),12,337,VIEW,0xFF9DBACB);
    super.render(g,mx,my,partial);
    endFit(g);
  }

  private void drawExample(GuiGraphics g) {
    fitScissor(g,left+12,top+69,left+278,top+250);
    int appliedFinish=s.finish;
    int oldDetail=FieldRenderClock.previewDetail, oldLimit=FieldRenderClock.previewWeather;
    FieldRenderClock.previewDetail=renderingDetail();
    FieldRenderClock.previewWeather=weatherLimit();
    if (appliedFinish==0) s.finish=defaultFinish;
    try { preview.draw(g,left+12,top+69,VIEW,181,color); }
    finally {
      s.finish=appliedFinish;
      FieldRenderClock.previewDetail=oldDetail;
      FieldRenderClock.previewWeather=oldLimit;
      g.disableScissor();
    }
  }
}

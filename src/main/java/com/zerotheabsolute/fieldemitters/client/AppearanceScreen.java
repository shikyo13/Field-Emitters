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
  private final AppearanceLibrary library=new AppearanceLibrary();
  private int left,top,tab,color,slot;
  private boolean replace;
  private String notice="", name="";
  private int quality=FieldVisuals.quality(), detail=FieldConfig.DETAIL.get();
  private int budget=FieldConfig.WEATHER_BUDGET.get(), defaultFinish=FieldVisuals.finish();
  private boolean glass=FieldConfig.REFRACTION.get(), parts=FieldConfig.MOVING_PARTS.get();
  private boolean quiet=FieldConfig.QUIET_CROSSINGS.get();
  private boolean dragging;
  private net.minecraft.client.resources.sounds.SimpleSoundInstance audition;
  private long lastSample;

  private void audition(boolean impact) {
    if (!s.sounds || minecraft.player==null || (impact && !s.impactSounds)) return;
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
    audition=new net.minecraft.client.resources.sounds.SimpleSoundInstance(voice.sound(),
        net.minecraft.sounds.SoundSource.BLOCKS,voice.volume(),voice.pitch(),
        net.minecraft.util.RandomSource.create(),player.getX(),player.getEyeY(),player.getZ());
    minecraft.getSoundManager().play(audition);
  }

  private void stopSample() {
    if (audition!=null) minecraft.getSoundManager().stop(audition);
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

  AppearanceScreen(ControlScreen parent,EmitterEntity emitter,ControlSettings settings,int color) {
    super(Component.literal(text("title")));
    this.parent=parent;
    this.emitter=emitter;
    revision=new RuleDraft(settings,color,false);
    s=ControlSettings.load(settings.save());
    this.color=color;
    s.visible=true;
    preview=new AppearancePreview(emitter,s);
    name=library.name(0);
    current=capture();
  }

  static String text(String key) { return UiText.text("screen.fieldemitters.studio."+key); }
  private static String common(String key) { return UiText.text("screen.fieldemitters.control."+key); }
  private static String choice(String key,boolean value) { return text(key)+"   "+common(value?"on":"off"); }
  private static String pair(String key,String value) { return text(key)+"   /   "+value; }
  private String pattern() { return common(ControlSettings.PATTERNS.get(s.pattern)); }
  private record View(net.minecraft.nbt.CompoundTag controls,int color,int quality,int detail,
      int budget,int finish,boolean glass,boolean parts,boolean quiet) {}
  private final java.util.ArrayDeque<View> past=new java.util.ArrayDeque<>(),future=new java.util.ArrayDeque<>();
  private final RuleDraft revision;
  private View current;
  private boolean deleting,advance;

  private View capture() {
    return new View(s.save(),color,quality,detail,budget,defaultFinish,glass,parts,quiet);
  }

  private void refresh() {
    View next=capture();
    if(!current.equals(next)) {
      past.push(current);
      if(past.size()>24)past.removeLast();
      current=next;
      future.clear();
      advance=false;
    }
    clearWidgets();init();
  }

  private void history(boolean back) {
    var entries=back?past:future;
    if(entries.isEmpty())return;
    (back?future:past).push(current);
    current=entries.pop();
    s.copyFrom(ControlSettings.load(current.controls));
    color=current.color;quality=current.quality;detail=current.detail;budget=current.budget;
    defaultFinish=current.finish;glass=current.glass;parts=current.parts;quiet=current.quiet;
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
        s.weather=s.environment=s.approach=s.flow=s.passageSound=s.shelter=false;
        s.passage=s.footsteps=true;
        if(emitter.isTower()){s.dome=true;s.sphereRadius=defaults.sphereRadius;}
      }
      case 4 -> {quality=2;detail=3;budget=240;glass=parts=true;quiet=false;}
    }
    refresh();
  }

  private void removeStyle() {
    if(!deleting){deleting=true;replace=false;refresh();return;}
    try {
      library.remove(slot);name="";notice=SetupScreen.text("removed");
    } catch(java.io.IOException ex) {notice=text("error");}
    deleting=false;refresh();
  }

  private FieldButton button(int x,int y,int w,int h,String label,boolean current,Runnable action) {
    return addRenderableWidget(new FieldButton(left+x,top+y,w,h,Component.literal(label),
        b -> { notice=""; action.run(); },current));
  }
  private FieldButton setting(int row,String label,boolean selected,Runnable action) {
    return button(R,69+row*25,PANEL,21,label,selected,()->{ action.run();refresh(); });
  }
  private FieldButton toggle(int row,String key,boolean value,Consumer<Boolean> action) {
    return setting(row,choice(key,value),value,()->action.accept(!value));
  }
  @Override protected void init() {
    fit(W,H);
    left=(width-W)/2;
    top=(height-H)/2;
    button(225,8,64,20,SetupScreen.text("undo"),false,()->history(true)).active=!past.isEmpty();
    button(293,8,64,20,SetupScreen.text("redo"),false,()->history(false)).active=!future.isEmpty();
    if(tab==3)button(361,8,96,20,SetupScreen.text(deleting?"confirm":"delete"),deleting,this::removeStyle)
        .active=library.used(slot);
    else button(361,8,96,20,SetupScreen.text("resetSection"),false,this::resetSection);
    button(461,8,97,20,advance?SetupScreen.text("confirm"):SetupScreen.text("advanced"),advance,()->{
      if(!past.isEmpty()&&!advance){advance=true;notice=SetupScreen.text("applyFirst");refresh();return;}
      if(advance) apply();else parent.returnTo(ControlTab.APPEARANCE);
    }).withTooltip(SetupScreen.text("advancedHelp"));
    for(int i=0;i<TABS.length;i++) {
      int id=i;
      button(12+110*i,36,106,22,text(TABS[i]),tab==id,()->{
        stopSample();tab=id;replace=deleting=advance=false;preview.hardware=tab==1;preview.compact=false;refresh();
      });
    }
    button(12,256,85,20,text("replay"),false,()->{preview.replay();audition(false);refresh();});
    if(preview.hardware) {
      button(102,256,86,20,text(preview.compact?"extended":"folded"),preview.compact,()->{
        stopSample();preview.compact=!preview.compact;
        refresh();
      });
    } else button(102,256,86,20,text("impact"),false,()->strike(.66,.43));
    button(193,256,85,20,text(preview.night?"day":"night"),false,()->{preview.night=!preview.night;refresh();}).withTooltip(text("light"));
    for (int i=0;i<8;i++) {
      int value=SWATCHES[i];
      addRenderableWidget(new FieldButton(left+12+i*34,top+282,28,17,Component.literal(common(HUES[i])),
          b->{ color=value;if(s.pattern==5)s.palette=5;refresh(); },color==value,value).withTooltip(common(HUES[i])));
    }
    button(12,305,129,21,pair("strength",text("level"+s.intensity)),false,
        ()->{s.intensity=(s.intensity+1)%3;refresh();});
    if(s.pattern==FieldVisuals.AURORA)
      button(146,305,132,21,text("palette"+s.palette),false,()->{s.palette=(s.palette+1)%6;refresh();});
    else button(146,305,132,21,UiText.text("screen.fieldemitters.control.animate_field_pattern",common(s.animation?"on":"off")),
        s.animation,()->{s.animation=!s.animation;refresh();});
    switch(tab) {
      case 0 -> field();
      case 1 -> hardware();
      case 2 -> response();
      case 3 -> library();
      case 4 -> graphics();
    }
    button(R,332,102,21,text("cancel"),false,this::onClose);
    button(R+107,332,157,21,text("apply"),true,this::apply);
  }

  private void field() {
    for(int i=0;i<ControlSettings.PATTERNS.size();i++) {
      int id=i;
      button(R+134*(i%2),69+i/2*24,130,21,common(ControlSettings.PATTERNS.get(i)),
          i==s.pattern,()->{s.pattern=id;refresh();});
    }
    button(R+134,261,130,21,text("reset"),false,()->preview.yaw=-24);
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
    setting(8,pair("inventory",text("finish"+defaultFinish)),false,()->defaultFinish=(defaultFinish+1)%7)
        .withTooltip(text("inventoryHint"));
  }

  private void response() {
    toggle(0,"weather",s.weather,v->s.weather=v);
    toggle(1,"environment",s.environment,v->s.environment=v);
    toggle(2,"passage",s.passage,v->s.passage=v);
    toggle(3,"passageSound",s.passageSound,v->s.passageSound=v).active=s.passage && s.sounds;
    toggle(4,"approach",s.approach,v->s.approach=v);
    if(emitter.isTower()) {
      setting(5,common(s.dome?"dome":"full_sphere"),false,()->s.dome=!s.dome);
      button(R,219,32,21,"−",false,()->{s.sphereRadius=Math.max(SphereField.MIN_RADIUS,s.sphereRadius-2);refresh();})
          .active=s.sphereRadius>SphereField.MIN_RADIUS;
      button(R+36,219,192,21,UiText.text("screen.fieldemitters.control.radius_blocks",s.sphereRadius),
          false,()->{s.sphereRadius=SphereField.DEFAULT_RADIUS;refresh();});
      button(R+232,219,32,21,"+",false,()->{s.sphereRadius=Math.min(SphereField.MAX_RADIUS,s.sphereRadius+2);refresh();})
          .active=s.sphereRadius<SphereField.MAX_RADIUS;
    } else if(emitter.isRail()) {
      toggle(5,"footsteps",s.footsteps,v->s.footsteps=v);
      toggle(6,"flow",s.flow,v->s.flow=v);
    }
    toggle(7,"shelter",s.shelter,v->s.shelter=v).withTooltip(text("shelterHint")).active=emitter.isRail()||emitter.isTower();
    if(s.pattern==FieldVisuals.AURORA) setting(8,UiText.text("screen.fieldemitters.control.animate_field_pattern",common(s.animation?"on":"off")),
        s.animation,()->s.animation=!s.animation);
  }

  private void library() {
    for(int i=0;i<6;i++){
      int n=i;
      String value=library.name(i);
      setting(i,(i+1)+"   /   "+(value.isBlank()?text("empty"):value),i==slot,()->{
        slot=n;name=library.name(n);replace=deleting=false;
      });
    }
    var field=addRenderableWidget(new FieldEditBox(font,left+R+1,top+226,PANEL-2,20,Component.literal(text("name"))));
    field.setMaxLength(28);
    field.setValue(name);
    field.setHint(Component.literal(text("name")));
    field.setResponder(value->{name=value;});
    button(R,254,130,22,text("load"),false,()->{
      color=library.restore(slot,s);replace=false;refresh();
    }).active=library.available(slot);
    button(R+134,254,130,22,text(replace?"replace":"save"),replace,()->{
      if (library.used(slot) && !replace) { replace=true;refresh();return; }
      if (name.isBlank())name=pattern();
      try {
        library.save(slot,name.strip(),color,s);
        notice=text("saved");
      } catch (java.io.IOException ex) { notice=text("error"); }
      replace=false;refresh();
    });
  }

  private int renderingDetail() { return quality==4?detail:quality; }
  private int weatherLimit() { return quality==4?budget:FieldWeather.budget(quality); }

  private void graphics() {
    for(int i=0;i<5;i++) {
      int id=i;
      setting(i,text("quality"+i),quality==i,()->quality=id);
    }
    setting(5,pair("detail",text("quality"+renderingDetail())),false,()->detail=(detail+1)%4)
        .withTooltip(text("detailHint")).active=quality==4;
    setting(6,pair("drops",Integer.toString(weatherLimit())),false,()->{
      budget=budget>=1000?0:Math.min(1000,budget<60?60:budget*2);
    }).withTooltip(text("dropsHint")).active=quality==4;
    toggle(7,"refraction",quality==4?glass:quality==3,v->glass=v).active=quality==4;
    toggle(8,"motion",quality==4?parts:quality>=1,v->parts=v).active=quality==4;
    toggle(9,"quiet",quiet,v->quiet=v);
  }

  private void apply() {
    if (!parent.canConfigure()) { minecraft.setScreen(null); return; }
    revision.change(()->{
      AppearanceLibrary.copy(s,revision.s);
      revision.s.shelter=s.shelter;
      if(emitter.isTower()){revision.s.sphereRadius=s.sphereRadius;revision.s.dome=s.dome;}
      revision.color=color;
    });
    if(revision.modified!=0) {
      var error=parent.acceptSetup(revision,null);
      if(!error.isEmpty()){notice=error;return;}
    }
    if (quality!=FieldVisuals.quality() || detail!=FieldConfig.DETAIL.get() || budget!=FieldConfig.WEATHER_BUDGET.get()
        || defaultFinish!=FieldVisuals.finish() || glass!=FieldConfig.REFRACTION.get()
        || parts!=FieldConfig.MOVING_PARTS.get() || quiet!=FieldConfig.QUIET_CROSSINGS.get()) {
      FieldConfig.VISUAL_QUALITY.set(quality);
      FieldConfig.DETAIL.set(detail);
      FieldConfig.WEATHER_BUDGET.set(budget);
      FieldConfig.HARDWARE_FINISH.set(defaultFinish);
      FieldConfig.REFRACTION.set(glass);
      FieldConfig.MOVING_PARTS.set(parts);
      FieldConfig.QUIET_CROSSINGS.set(quiet);
      FieldConfig.VISUAL_QUALITY.save();
    }
    parent.returnTo(advance?ControlTab.APPEARANCE:ControlTab.OVERVIEW);
  }

  @Override public void onClose() { parent.returnTo(ControlTab.OVERVIEW); }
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
    g.fill(0,0,width,height,0xB5080F19);
    g.fill(left,top,left+W,top+H,0xFF111D2C);
    g.fill(left,top,left+W,top+2,0xff000000|FieldVisuals.tint(s,color));
    g.fill(left+285,top+65,left+286,top+327,0xFF2E4255);
    String value=preview.hardware?pair("finish",text("finish"+s.finish))
        :UiText.text("screen.fieldemitters.control.pattern",pattern());
    label(g,tab==4?text("local"):value,13,14,207,0xFFF1FAFF);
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
    if(tab==3 || tab==1) {
      String hint=text(tab==3?"libraryHint":"inventoryHint");
      int y=tab==3?286:304;
      for(var line:font.split(Component.literal(hint),PANEL)){
        g.drawString(font,line,left+R,top+y,0xFFA7C5D3,false); y+=10;
        if(y>320)break;
      }
    }
    label(g,notice.isEmpty()?text(preview.hardware?"rotate":"gesture"):notice,12,339,VIEW,0xFF9DBACB);
    super.render(g,mx,my,partial);
    endFit(g);
  }
}

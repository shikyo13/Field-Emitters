package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.client.FittedScreen;
import com.zeromods.core.filter.CrossingSense;
import com.zerotheabsolute.fieldemitters.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import static com.zerotheabsolute.fieldemitters.client.RuleDraft.*;

/** Simulate a crossing against a local draft, then submit its changes in one operation. */
final class SetupScreen extends FittedScreen {
  static final int PRESETS=5, LIBRARY=6;
  private static final int W=590,H=380,R=296,P=282;
  private static final ControlTab[] SECTIONS={ControlTab.BLOCKING,ControlTab.SENSOR,ControlTab.DAMAGE,
      ControlTab.SOUNDS,ControlTab.APPEARANCE};
  private static final String[] GROUPS={"hostile","passive","players","drops","nonliving","projectiles"};
  private static final String[] STYLES={"soft_sizzle","crystal","electric","conduit"};
  private static final String[] MODES={"off","pulse_on_crossing","on_while_touching"};
  private final ControlScreen parent;
  private final EmitterEntity emitter;
  private final RuleDraft draft;
  private final ControlSettings s;
  private final BlockPos target;
  private final RuleProbe probe;
  private final RuleShelf shelf=new RuleShelf();
  private final boolean floorAvailable;
  private final Direction inward;
  private AppearancePreview preview;
  private RuleProbe.Result result;
  private Direction move;
  private int left,top,page,actor,slot,sections=RULE_MASK;
  private long start,lastSample;
  private SimpleSoundInstance sample;
  private static boolean compact;
  private boolean struck,paused;
  private CrossingScene scene;
  private FieldEditBox focusNumber;
  private long held;
  private String name="",notice="",explanation="",summary="",travel="",confirm="";
  private Runnable confirmed;
  private String[] outcomes;
  private String selectedPreset="";
  private Direction presetMove;
  private int currentTab;
  private String value="";
  private int numeric=-1;
  private int pulseTicks;


  SetupScreen(ControlScreen parent,EmitterEntity emitter,ControlSettings settings,int tint,int link,
      int page,boolean floorAvailable) {
    super(Component.literal(text("title")));
    this.parent=parent;
    this.emitter=emitter;
    this.floorAvailable=floorAvailable;
    this.page=page;
    currentTab=page<SOUND+1?page:BLOCK;
    draft=new RuleDraft(settings,tint,link>=0);
    s=draft.s;
    probe=new RuleProbe(emitter,s);
    target=link<0?null:emitter.links.get(link).target();
    var span=emitter.links.isEmpty()?null:emitter.links.get(Math.max(0,link));
    inward=span==null?null:span.inward();
    move=inward!=null?inward:span==null?Direction.SOUTH:span.movement(span.normal()!=Direction.Axis.Y);
    selectSlot(0);
    refreshPreview();
    if(page<SOUND)example();
  }

  static String text(String key,Object... args) { return UiText.text("screen.fieldemitters.setup."+key,args); }
  static String common(String key,Object... args) { return UiText.text("screen.fieldemitters.control."+key,args); }
  private static String studio(String key) { return AppearanceScreen.text(key); }
  private static String title(int i) { return UiText.text(SECTIONS[i].translationKey()); }
  private static String on(boolean value) { return common(value?"on":"off"); }
  private static String hp(float n) { return (n==(int)n?Integer.toString((int)n):Float.toString(n))+" HP"; }
  private String direction(Direction d) {
    if(inward!=null)return UiText.crossing(d==inward?CrossingSense.INWARD:CrossingSense.OUTWARD);
    return UiText.direction(d.getOpposite())+" → "+UiText.direction(d);
  }

  private void example() {
    var f=effective();
    if(f.groups!=0)actor=probe.find(Integer.lowestOneBit(f.groups));
    if(!f.direction(move,inward)&&f.direction(move.getOpposite(),inward))move=move.getOpposite();
  }

  private EntityFilter effective() {
    var f=draft.filter(page);
    return f.relative(inward)?f:draft.directions(page).resolve(move,f);
  }

  private void refreshPreview() {
    preview=new AppearancePreview(emitter,s,emitter.isRail()&&RailGeometry.normal(s,
        emitter.getBlockState(),emitter.getBlockState().getValue(RailBlock.FACING))==Direction.Axis.Y);
    preview.yaw=preview.horizontal()?26:emitter.isTower()?65:136;
  }

  private void replay() {
    start=System.nanoTime();
    struck=false;
    held=0;
    scene=null;
    preview.clearImpact();
  }
  private void refresh() { clearWidgets();init(); }
  private void change(Runnable action) {
    int plane=s.railNormal;
    boolean centered=s.railCentered;
    var previous=draft.current();
    draft.change(action);
    if(previous!=draft.current())selectedPreset="";
    if(plane!=s.railNormal||centered!=s.railCentered)refreshPreview();
    replay();refresh();
  }

  private void history(boolean back) {
    draft.history(back);
    selectedPreset="";
    refreshPreview();replay();refresh();
  }

  private void panel(int next) {
    page=next;
    if(next<=SOUND)currentTab=next;
    stopSample();
    refresh();
  }

  private void ask(String prompt,Runnable action) {
    confirm=prompt;
    confirmed=action;
    refresh();
  }

  private FieldButton button(int x,int y,int w,int h,String label,boolean selected,Runnable action) {
    return addRenderableWidget(new FieldButton(left+x,top+y,w,h,Component.literal(label),
        b->{notice="";action.run();},selected));
  }

  private FieldButton set(int y,String label,boolean active,Runnable action) {
    return button(R,y,P,20,label,active,()->change(action)).setting();
  }

  private String groupLabel(EntityFilter filter) {
    if(Integer.bitCount(filter.groups)==1)return common(GROUPS[Integer.numberOfTrailingZeros(filter.groups)]);
    return filter.groups==0&&filter.included.isEmpty()?common("off"):common("custom");
  }

  private void readout() {
    var network=draft.link?emitter.controls:s;
    result=probe.evaluate(s,network,probe.actor(actor),move,inward);
    pulseTicks=network.pulseTicks;
    String detection=result.pulse()?text("pulse"):result.contact()?text("touch"):
        result.matched()&&network.sensorMode==1?text("nopulse"):common("off");
    outcomes=compact?new String[]{groupLabel(s.barrier),network.sensorMode==0?common("off"):
        text(network.sensorMode==1?"pulse":"touch"),s.damageEnabled?hp(s.damageAmount):common("off"),on(s.sounds)}:
        new String[]{text(result.blocked()?"blocked":"passes"),detection,
            result.hit()?hp(s.damageAmount):common("off"),on(s.sounds)};
    explanation=result.held()?text("held"):result.checkpoint()?text("checked"):
        result.uncertain()?text("estimate"):result.card()?text("cardhelp"):
        network.sensorMode==1&&result.matched()&&result.blocked()?text("pulsehelp"):
        result.hit()?text("hithelp",hp(s.damageAmount),UiText.seconds(s.damageInterval)):
        result.contact()?text("touchhelp"):
        result.pulse()?common("pulse_length",UiText.seconds(network.pulseTicks))+" · "+common("output_side",UiText.direction(network.outputFace)):
        text("simulate");
    if(draft.hasDetails()||!draft.link&&!emitter.overrides.isEmpty())explanation=text("details")+" "+explanation;
    travel=direction(move);
    var changed=new StringJoiner("  /  ");
    for(int i=0;i<5;i++)if((draft.modified&(1<<i))!=0)changed.add(title(i));
    summary=draft.modified==0?text("simulate"):text("pending")+"  "+changed;
  }

  @Override protected void init() {
    int widthNeeded=compact?P+24:W;
    fit(widthNeeded,compact?H+30:H);
    left=(width-widthNeeded)/2-(compact?R-12:0);
    top=(height-H+(compact?30:0))/2;
    focusNumber=null;
    if(start==0)replay();
    readout();
    if(!compact&&scene==null)scene=new CrossingScene(probe.actor(actor),result,move,preview.horizontal(),pulseTicks);
    if(numeric>=0){numberInput();return;}
    if(confirmed!=null) {
      button(R,219,137,23,studio("cancel"),false,()->{confirmed=null;refresh();});
      button(R+143,219,139,23,text("confirm"),true,()->{
        var action=confirmed;confirmed=null;action.run();
      });
      return;
    }
    button(R,9,92,22,studio("library"),page==PRESETS,()->panel(PRESETS))
        .withTooltip(draft.link?common("this_setting_belongs_to_the_emitter_in_connections"):text("presetHelp")).active=!draft.link;
    button(R+96,9,95,22,text("mine"),page==LIBRARY,()->panel(LIBRARY)).withTooltip(text("libraryHelp"));
    button(R+195,9,87,22,text("resetAll"),false,()->ask(text(draft.link?"resetLink":"resetHelp"),
        ()->change(()->draft.reset(-1))));
    if(compact) {
      button(R,-23,137,21,text("show"),false,()->{compact=false;replay();refresh();});
      button(R+143,-23,68,21,text("undo"),false,()->history(true)).active=!draft.undo.isEmpty();
      button(R+215,-23,67,21,text("redo"),false,()->history(false)).active=!draft.redo.isEmpty();
    } else {
      button(12,9,126,22,text("hide"),false,()->{compact=true;scene=null;refresh();});
      button(142,9,138,22,UiText.text("screen.fieldemitters.guide.open"),false,()->
          com.zerotheabsolute.fieldemitters.client.tutorial.FieldTutorial.open(this,"quick"));
      button(12,217,178,21,text("as",probe.actor(actor).name()),false,()->{
        actor=Math.floorMod(actor+(Screen.hasShiftDown()?-1:1),probe.size());replay();refresh();
      }).withTooltip(text("ashelp"));
      button(194,217,86,21,studio("replay"),false,()->{paused=false;replay();refresh();});
      button(12,242,178,21,travel,false,()->{
        if(draft.link||inward!=null||emitter.links.size()==1&&!emitter.isTower())move=move.getOpposite();
        else move=switch(move) {
          case NORTH -> Direction.EAST; case EAST -> Direction.SOUTH; case SOUTH -> Direction.WEST;
          case WEST -> Direction.DOWN; case DOWN -> Direction.UP; case UP -> Direction.NORTH;
        };
        replay();refresh();
      }).withTooltip(text("directionHelp"));
      button(194,242,86,21,text("reverse"),false,()->{move=move.getOpposite();replay();refresh();});
    }
    for(int i=0;i<4;i++) {
      int id=i;
      var btn=button(R+i*71,42,69,32,title(i),page==i,()->panel(id)).detail(outcomes[i]);
      if(i==SOUND)btn.withTooltip(common(STYLES[s.soundStyle]));
      if(i==SOUND&&draft.link)btn.withTooltip(common("this_setting_belongs_to_the_emitter_in_connections")).active=false;
    }
    if(page==PRESETS)presets();
    else if(page==LIBRARY)library();
    else if(page==SOUND)sounds();
    else rules();
    if(page<=SOUND) {
      button(R,316,137,21,text("resetSection"),false,()->{
        if(page<SOUND&&draft.hasDetails())ask(text("resetHelpRule"),()->change(()->draft.reset(page)));
        else change(()->draft.reset(page));
      });
      button(R+143,316,139,21,text("advanced"),false,()->{
        if(draft.modified!=0)ask(text("applyFirst"),()->apply(true));
        else parent.returnTo(SECTIONS[page]);
      }).withTooltip(text("advancedHelp"));
    }
    if(!compact) {
      button(12,348,78,23,text("undo"),false,()->history(true)).active=!draft.undo.isEmpty();
      button(94,348,78,23,text("redo"),false,()->history(false)).active=!draft.redo.isEmpty();
      button(176,348,104,23,text(paused?"resume":"pause"),paused,()->{
        if(paused)start=System.nanoTime()-held;
        else held=System.nanoTime()-start;
        paused=!paused;refresh();
      });
    }
    button(R,348,99,23,studio("cancel"),false,this::onClose);
    var apply=button(R+104,348,178,23,studio("apply"),true,()->apply(false));
    apply.active=draft.modified!=0&&!emitter.presetLocked;
    apply.withTooltip(emitter.presetLocked?common("locked_preset",emitter.presetId):summary);
  }

  private void presets() {
    var ids=new ArrayList<>(List.of("guard","private","alarm","counter","items","open"));
    if(inward!=null)ids.addAll(List.of("entry","exit","pets","contain"));
    ids.add("gate");
    if(floorAvailable)ids.add("bridge");
    if(emitter.isTower()||floorAvailable&&s.railNormal==1)ids.add("shelter");
    for(int i=0;i<ids.size();i++) {
      var id=ids.get(i);
      String detail=switch(id) {
        case "alarm" -> common("on_while_touching");
        case "counter","items" -> common("pulse_on_crossing");
        case "gate" -> direction(inward!=null?inward:selectedPreset.equals(id)?presetMove:move)+" · 2 HP";
        case "shelter" -> studio("shelter");
        case "bridge" -> direction(Direction.DOWN);
        case "pets","contain" -> UiText.crossing(CrossingSense.OUTWARD)+" · "+text("blocked");
        case "entry","exit" -> UiText.crossing(id.equals("entry")?CrossingSense.INWARD:CrossingSense.OUTWARD);
        case "open" -> text("passes");
        default -> common(id.equals("guard")?"hostile":"players")+" · "+text("blocked");
      };
      button(R+143*(i%2),83+33*(i/2),139,30,text(id),selectedPreset.equals(id),()->{
        if(inward!=null)move=switch(id) {case "pets","contain","exit" -> inward.getOpposite(); default -> inward;};
        if(id.equals("bridge"))move=Direction.DOWN;
        actor=probe.find(switch(id) {
          case "private","counter","entry","exit","bridge" -> 4;
          case "items" -> 8;case "pets" -> 2;default -> 1;
        });
        selectedPreset=id;
        presetMove=move;
        int previous=s.railNormal;
        boolean centered=s.railCentered;
        draft.change(()->draft.preset(id,move,inward));
        if(previous!=s.railNormal||centered!=s.railCentered)refreshPreview();
        replay();refresh();
      }).detail(detail).withTooltip(text(id)+" · "+detail+"\n"+text("presetHelp"));
    }
  }

  private void rules() {
    var f=effective();
    var shared=draft.filter(page);
    var dirs=draft.directions(page);
    boolean custom=f!=shared;
    var scope=button(R,84,P,19,custom?direction(move)+" · "+common("custom"):common("all_directions"),
        custom,()->change(()->{
          if(custom)dirs.inherit(move);else dirs.set(move,EntityFilter.load(shared.save()));
        }));
    scope.withTooltip(text("scopeHelp")).active=!shared.relative(inward);
    String[] picks=page==BLOCK?new String[]{"guard","private","open"}:
        page==SENSOR?new String[]{"alarm","counter","items"}:new String[]{"off","gentle","strong"};
    for(int i=0;i<3;i++) {
      int n=i;
      var btn=button(R+95*i,108,92,20,picks[i].equals("off")?common("off"):text(picks[i]),false,()->change(()->{
        if(page==DAMAGE) {
          s.damageEnabled=n>0;
          if(n>0){s.damageAmount=n==1?1:4;s.damageInterval=20;f.groups=1;f.exemptOwner=true;}
        } else if(page==SENSOR) {
          f.groups=n==0?1:n==1?4:8;f.exemptOwner=false;
          s.sensorMode=n==0?2:1;s.countItems=n==2;
        } else { f.groups=n==0?1:n==1?4:0;f.exemptOwner=true; }
        if(!custom)travel(f,move,inward,0);
        else f.directions|=1<<move.ordinal();
        if(n!=0||page!=DAMAGE)actor=probe.find(Integer.lowestOneBit(f.groups));
      }));
      if(page==SENSOR&&draft.link)btn.withTooltip(common("this_setting_belongs_to_the_emitter_in_connections")).active=false;
    }
    for(int i=0;i<6;i++) {
      int bit=1<<i;
      button(R+95*(i%3),135+23*(i/3),92,20,common(GROUPS[i]),(f.groups&bit)!=0,
          ()->change(()->f.groups^=bit));
    }
    boolean relative=inward!=null&&!custom;
    String dir=custom?direction(move)+" · "+on(f.direction(move)):f.relative(inward)?
        f.crossings==3?text("both"):f.crossings==0?common("off"):direction(f.crossings==1?inward:inward.getOpposite()):
        f.directions==63?text("both"):f.directions==0?common("off"):Integer.bitCount(f.directions)>1?
        common("custom"):direction(Direction.values()[Integer.numberOfTrailingZeros(f.directions)]);
    set(184,text("travel")+"    "+dir,custom,()->{
      if(custom)f.directions^=1<<move.ordinal();
      else {
        boolean all=f.relative(inward)?f.crossings==3:f.directions==63;
        boolean forward=f.relative(inward)?f.crossings==1:f.directions==(1<<move.ordinal());
        travel(f,move,relative?inward:null,all?1:forward?2:0);
      }
    }).withTooltip(text("travelHelp"));
    set(208,common("skip_owner",common(f.exemptOwner?"yes":"no")),f.exemptOwner,
        ()->f.exemptOwner=!f.exemptOwner);
    if(page==SENSOR) {
      var network=draft.link?emitter.controls:s;
      set(232,common("signal",common(MODES[network.sensorMode])),network.sensorMode>0,
          ()->s.sensorMode=(s.sensorMode+1)%3).active=!draft.link;
      button(R,256,139,20,common("output_side",UiText.direction(network.outputFace)),false,
          ()->change(()->{
            do {s.outputFace=Direction.values()[(s.outputFace.ordinal()+1)%6];}while(s.outputFace==s.inputFace);
          })).active=!draft.link;
      button(R+143,256,139,20,common(network.countItems?"count_each_item":"count_each_stack"),network.countItems,
          ()->change(()->s.countItems=!s.countItems)).active=!draft.link;
      if(network.sensorMode==1&&!draft.link)step(280,common("pulse_length",UiText.seconds(s.pulseTicks)),
          delta->s.pulseTicks=Math.max(2,Math.min(40,s.pulseTicks+delta)));
    }
    if(page==DAMAGE) {
      set(232,common("damage",on(s.damageEnabled)),s.damageEnabled,()->s.damageEnabled=!s.damageEnabled);
      step(256,hp(s.damageAmount)+"   /   "+(s.damageAmount/2f)+" ♥",
          delta->s.damageAmount=Math.max(0,Math.min(ControlSettings.MAX_DAMAGE,s.damageAmount+delta)));
      step(280,common("hit_interval",UiText.seconds(s.damageInterval)),delta->s.damageInterval=
          Math.max(ControlSettings.MIN_DAMAGE_INTERVAL,Math.min(ControlSettings.MAX_DAMAGE_INTERVAL,s.damageInterval+delta)));
    }
  }

  private void step(int y,String label,java.util.function.IntConsumer step) {
    for(int sign:new int[]{-1,1})button(R+(sign==1?250:0),y,32,20,sign>0?"+":"−",false,
        ()->change(()->step.accept(sign*(Screen.hasShiftDown()?10:1)))).withTooltip(text("step"));
    button(R+35,y,212,20,label,false,()->{
      numeric=page==SENSOR?0:y==256?1:2;
      value=numeric==0?Integer.toString(s.pulseTicks):numeric==1?Float.toString(s.damageAmount):Integer.toString(s.damageInterval);
      refresh();
    }).withTooltip(text("exact"));
  }

  private String limits() {
    return switch(numeric) {
      case 0 -> common("pulse_length","2 – 40 "+text("ticks"));
      case 1 -> common("damage","0 – 1000 HP");
      default -> common("hit_interval","10 – 200 "+text("ticks"));
    };
  }

  private void numberInput() {
    var box=addRenderableWidget(new FieldEditBox(font,left+R+2,top+155,P-4,22,Component.literal(limits())));
    box.setMaxLength(10);box.setValue(value);box.setResponder(input->value=input);
    focusNumber=box;
    button(R,190,137,23,studio("cancel"),false,()->{numeric=-1;refresh();});
    button(R+143,190,139,23,text("confirm"),true,this::setNumber);
  }

  private void setNumber() {
    try {
      float n=Float.parseFloat(value.trim().replace(',','.'));
      if(!Float.isFinite(n)||n<0||n>1000||numeric!=1&&n!=(int)n
          ||numeric==0&&(n<2||n>40)||numeric==2&&(n<10||n>200))throw new NumberFormatException();
      change(()->{
        if(numeric==0)s.pulseTicks=(int)n;
        if(numeric==1)s.damageAmount=n;
        if(numeric==2)s.damageInterval=(int)n;
        numeric=-1;
      });
    } catch(NumberFormatException ex){notice=limits();}
  }

  @Override public boolean keyPressed(int key,int code,int modifiers) {
    if(numeric>=0&&(key==257||key==335)){setNumber();return true;}
    if(numeric<0&&confirmed==null&&!(getFocused() instanceof FieldEditBox)&&Screen.hasControlDown()) {
      if(key==90){history(!Screen.hasShiftDown());return true;}
      if(key==89){history(false);return true;}
    }
    return super.keyPressed(key,code,modifiers);
  }

  private void sounds() {
    for(int i=0;i<4;i++) {
      int id=i;
      button(R+143*(i%2),83+24*(i/2),139,21,text("audio"+i),false,
          ()->{stopSample();change(()->draft.sound(id));});
    }
    set(135,common("all_field_sounds",on(s.sounds)),s.sounds,()->{stopSample();s.sounds=!s.sounds;});
    set(159,common("sound_palette",common(STYLES[s.soundStyle])),false,()->{
      stopSample();s.soundStyle=(s.soundStyle+1)%FieldSounds.PALETTES;
    });
    set(183,common("power_on_off_sounds",on(s.powerSounds)),s.powerSounds,()->s.powerSounds=!s.powerSounds);
    set(207,common("impact_sounds",on(s.impactSounds)),s.impactSounds,()->s.impactSounds=!s.impactSounds);
    set(231,common("damage_sounds",on(s.damageSounds)),s.damageSounds,()->s.damageSounds=!s.damageSounds);
    set(255,studio("passageSound")+"  ·  "+on(s.passageSound),s.passageSound,()->s.passageSound=!s.passageSound);
    for(int i=0;i<4;i++) {
      int id=i;
      String label=switch(i){ case 0 -> common("on");case 1 -> common("off");case 2 -> studio("impact");default -> title(DAMAGE);};
      button(R+71*i,282,68,22,"▶ "+label,false,()->listen(id)).withTooltip(text("listen"))
          .active=s.sounds&&(i<2?s.powerSounds:i==2?s.impactSounds:s.damageSounds);
    }
  }

  private void listen(int event) {
    long now=System.nanoTime();
    if(now-lastSample<120_000_000L||minecraft.player==null)return;
    lastSample=now;
    stopSample();
    var voice=FieldSounds.voice(s.soundStyle,event);
    var p=minecraft.player;
    sample=new SimpleSoundInstance(voice.sound(),net.minecraft.sounds.SoundSource.BLOCKS,voice.volume(),
        voice.pitch(),net.minecraft.util.RandomSource.create(),p.getX(),p.getEyeY(),p.getZ());
    minecraft.getSoundManager().play(sample);
    if(event==2){paused=false;replay();start-=(long)(CrossingScene.CONTACT*1e9);struck=true;preview.hitExample();refresh();}
    if(event==0){paused=false;replay();preview.formExample();refresh();}
  }
  private void stopSample() {
    if(sample!=null)minecraft.getSoundManager().stop(sample);
    sample=null;
  }

  private void selectSlot(int i) {
    slot=i;
    name=shelf.name(slot);
    sections=shelf.sections(i)==0?RULE_MASK:shelf.sections(i)&(draft.link?RULE_MASK:FULL_MASK);
  }
  private void library() {
    for(int i=0;i<RuleShelf.COUNT;i++) {
      int id=i;
      String label=shelf.sections(i)!=0?shelf.name(i):shelf.exists(i)?"!":"—";
      button(R+143*(i%2),82+23*(i/2),139,20,(i+1)+"   "+label,slot==i,
          ()->{selectSlot(id);refresh();});
    }
    var box=addRenderableWidget(new FieldEditBox(font,left+R+2,top+178,P-4,18,Component.literal(studio("name"))));
    box.setMaxLength(28);box.setValue(name);box.setHint(Component.literal(studio("name")));
    box.setResponder(value->name=value);
    for(int i=0;i<5;i++) {
      int bit=1<<i;
      button(R+95*(i%3),201+(i/3)*23,92,20,((sections&bit)!=0?"✔ ":"+ ")+title(i),(sections&bit)!=0,()->{sections^=bit;refresh();})
          .withTooltip(text("libraryHelp")).active=!draft.link||i<3;
    }
    button(R+190,224,92,20,studio("load"),true,()->{
      page=currentTab;change(()->shelf.load(slot,sections,draft));
    }).withTooltip(text("loadHelp")).active=(shelf.sections(slot)&sections)!=0;
    button(R,249,92,20,studio("save"),false,()->{
      if(shelf.exists(slot))ask(studio("replace")+"  "+shelf.name(slot)+"?",()->write(0));
      else write(0);
    }).active=sections!=0&&!draft.link;
    button(R+95,249,92,20,text("rename"),false,()->write(1)).active=shelf.sections(slot)!=0;
    button(R+190,249,92,20,text("delete"),false,()->ask(text("delete")+"  "+
        (slot+1)+"  "+shelf.name(slot)+"?",()->write(2))).active=shelf.exists(slot);
  }
  private void write(int action) {
    try {
      if(action!=2&&name.isBlank()){notice=studio("name");refresh();return;}
      if(action==0)shelf.save(slot,name.strip(),sections,draft);
      if(action==1)shelf.rename(slot,name.strip());
      if(action==2)shelf.remove(slot);
      selectSlot(slot);
      notice=action==2?text("removed"):studio("saved");
    } catch(java.io.IOException ex) {notice=studio("error");}
    refresh();
  }

  private void apply(boolean advanced) {
    var problem=parent.acceptSetup(draft,target);
    if(!problem.isEmpty()){notice=problem;refresh();return;}
    parent.returnTo(advanced?SECTIONS[currentTab]:ControlTab.OVERVIEW);
  }

  @Override public void onClose() {
    if(numeric>=0){numeric=-1;notice="";refresh();return;}
    if(confirmed!=null){confirmed=null;refresh();return;}
    parent.returnTo(ControlTab.OVERVIEW);
  }

  @Override public void removed() { stopSample();super.removed(); }
  @Override public boolean isPauseScreen() { return false; }
  @Override public void tick() {
    if(!parent.canConfigure()){minecraft.setScreen(null);return;}
    if(focusNumber!=null) {
      setFocused(focusNumber);
      focusNumber.setFocused(true);
      focusNumber.setHighlightPos(0);
      focusNumber=null;
    }
  }
  @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial) {}

  private void label(GuiGraphics g,String value,int x,int y,int width,int tint) {
    g.drawString(font,font.plainSubstrByWidth(value,width),left+x,top+y,tint,false);
  }
  private void paragraph(GuiGraphics g,String value,int x,int y,int width,int lines,int tint) {
    for(var line:font.split(Component.literal(value),width)) {
      if(lines--<=0)break;
      g.drawString(font,line,left+x,top+y,tint,false);y+=11;
    }
  }
  @Override public void render(GuiGraphics g,int mx,int my,float partial) {
    beginFit(g);
    mx=fitMouse(mx);my=fitMouse(my);
    g.fill(0,0,width,height,0xB5080F19);
    int x=left+(compact?R-12:0),y=top-(compact?30:0);
    g.fill(x,y,left+W,top+H,0xFF111D2C);
    g.fill(x,y,left+W,y+2,0xFF000000|FieldVisuals.tint(s,draft.color));
    if(!compact) {
      g.fill(left+287,top+39,left+288,top+339,0xFF33485C);
      fitScissor(g,left+12,top+42,left+280,top+211);
      try {
        double t=(paused?held:System.nanoTime()-start)*1e-9;
        boolean contact=!struck&&t>=CrossingScene.CONTACT&&(result.blocked()||result.hit());
        if(contact)struck=true;
        preview.crossing(g,left+12,top+42,268,169,draft.color,scene,t,contact);
      } finally {g.disableScissor();}
      g.fill(left+12,top+270,left+280,top+336,0xFF172D40);
      int tone=result.blocked()?0xFFFFBC85:0xFF77E8B8;
      g.fill(left+12,top+270,left+15,top+336,tone);
      label(g,outcomes[0]+"   /   "+outcomes[1]+"   /   "+outcomes[2],21,277,251,tone);
      paragraph(g,explanation,21,291,252,3,0xFFCBDEEB);
    }
    if(numeric>=0)paragraph(g,limits(),R,116,P,3,0xFFCBF6FF);
    else if(confirmed!=null)paragraph(g,confirm,R,116,P,8,0xFFFFD6A0);
    else {
      if(page==BLOCK)paragraph(g,text("scopeHelp"),R,246,P,5,0xFFB3CCDC);
      if(page==PRESETS) {
        int next=inward!=null?288:emitter.isRail()?255:225;
        paragraph(g,text("presetHelp"),R,next,P,4,0xFFB3CCDC);
        if(next<282)paragraph(g,summary,R,294,P,3,0xFF9DE8E4);
      }
      if(page==LIBRARY)paragraph(g,text("libraryHelp"),R,277,P,6,0xFFB3CCDC);
      if(page==SENSOR&&draft.link)paragraph(g,common("this_setting_belongs_to_the_emitter_in_connections"),R,281,P,3,0xFFB3CCDC);
    }
    if(!compact&&notice.isEmpty()) {
      label(g,target==null?common("default_rules_for_this_emitter"):target.toShortString(),21,325,250,0xFF8DAFC8);
    }
    if(!notice.isEmpty()) {
      if(compact) {
        g.fill(left+R,top+276,left+R+P,top+342,0xFF27384B);
        paragraph(g,notice,R+5,282,P-10,4,0xFFFFD5A6);
      } else {
        g.fill(left+12,top+270,left+280,top+336,0xFF27384B);
        paragraph(g,notice,21,282,248,4,0xFFFFD5A6);
      }
    }
    super.render(g,mx,my,partial);
    endFit(g);
  }
}

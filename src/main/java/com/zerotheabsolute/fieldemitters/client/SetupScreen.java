package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.client.FittedScreen;
import com.zeromods.core.filter.CrossingSense;
import com.zerotheabsolute.fieldemitters.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import static com.zerotheabsolute.fieldemitters.client.RuleDraft.*;

/** Simulate a crossing against a local draft, then submit its changes in one operation. */
final class SetupScreen extends FittedScreen {
  static final int PRESETS=5, LIBRARY=6, LOOKS=7, RECENT=8;
  private static final Deque<String> recent=new ArrayDeque<>();
  private AppearanceLibrary looks;
  private RuleShelf shelf;
  private Direction ruleSide;
  private boolean shared=true;
  private int playing=-1;
  private boolean playContact;
  private long playingUntil;
  private TunerFrame frame;
  private int presetBottom;
  private boolean tutorial;

  SetupScreen lesson(String name,int phase) {
    tutorial=true;
    compact=false;
    if(name.equals("directions")) {
      shared=false;
      ruleSide=Direction.SOUTH;
      if(phase>=2)draft.directions(BLOCK).set(ruleSide,EntityFilter.load(s.barrier.save()));
    } else if(name.equals("rails") && phase>=2)selectedPreset="bridge";
    return this;
  }

  net.minecraft.client.gui.components.AbstractWidget focus(String lesson,int phase) {
    int x=R,y=switch(lesson) {
      case "sound-master" -> 96;
      case "sound-style" -> 120;
      case "sound-power" -> 144;
      case "sound-impact" -> 168;
      case "directions" -> 43;
      case "damage", "sensor" -> MAIN_SWITCH;
      case "items", "age" -> 316;
      default -> 135;
    };
    if(lesson.equals("directions")||lesson.equals("items")||lesson.equals("age"))x+=143;
    for(var child:children())if(child instanceof FieldButton b && (lesson.equals("rails")?
        b.getMessage().getString().equals(text("bridge")):b.getX()==left+x&&b.getY()==top+y))return b;
    return null;
  }
  private static final int W=TunerFrame.BODY,R=296,P=282;
  /** Rows of the Blocking, Sensor and Damage pages, measured from the top of the page. */
  /** Room for the first line of the example's result. */
  private static final int RESULT_WIDTH=249;
  private static final int MAIN_SWITCH=43,TARGET_HEADING=121,PULSE_ROW=256,DAMAGE_ROW=256,NOTE_ROW=246;
  /** Where the reset button starts on the preset pages, beside the heading. */
  private static final int RESET_ALL=143;
  private static final ControlTab[] SECTIONS={ControlTab.BLOCKING,ControlTab.SENSOR,ControlTab.DAMAGE,
      ControlTab.SOUNDS,ControlTab.APPEARANCE};
  static final String[] GROUPS={"hostile","passive","players","drops","nonliving","projectiles"};
  static final String[] STYLES={"soft_sizzle","crystal","electric","conduit"};
  static final String[] MODES={"off","pulse_on_crossing","on_while_touching"};
  private final ControlScreen parent;
  private final EmitterEntity emitter;
  private final RuleDraft draft;
  private final ControlSettings s;
  private final RuleProbe probe;

  private final boolean floorAvailable;
  private final Direction inward;
  private AppearancePreview preview;
  private RuleProbe.Result result;
  private Direction move;
  private int left,top,page,actor,slot,sections=RULE_MASK;
  private long start,lastSample;
  private SimpleSoundInstance sample;
  private boolean compact;
  private boolean struck,paused;
  private CrossingScene scene;
  private FieldEditBox focusNumber;
  private long held;
  private String name="",notice="",explanation="",summary="",travel="",confirm="";
  private Runnable confirmed;
  private String[] outcomes;
  private String[] columnLabels;
  private String selectedPreset="";

  private String value="";
  private int numeric=-1;
  private int pulseTicks;

  /** Every field at this emitter is crossed along one axis, so a test only has two directions. */
  private final boolean oneAxis;

  SetupScreen(ControlScreen parent,EmitterEntity emitter,int link,
      int page,boolean floorAvailable) {
    super(Component.literal(text("title")));
    this.parent=parent;
    compact=parent.compact;
    this.emitter=emitter;
    this.floorAvailable=floorAvailable;
    this.page=page;
    draft=parent.revision;
    s=draft.s;
    probe=new RuleProbe(emitter,s);
    var connections=FieldConnection.of(emitter);
    oneAxis=FieldConnection.shareAxis(connections);
    var span=connections.isEmpty()?null:connections.get(Math.max(0,link)).link();
    inward=span==null?null:span.inward();
    move=inward!=null?inward:span==null?Direction.SOUTH:span.movement(span.normal()!=Direction.Axis.Y);
    if(parent.guardDirection==null) {
      var b=s.barrier;
      parent.guardDirection=b.relative(inward)?(b.crossings==2?inward.getOpposite():inward):
          Integer.bitCount(b.directions)==1?Direction.values()[Integer.numberOfTrailingZeros(b.directions)]:move;
    }
    ruleSide=parent.guardDirection;
    if(page<SOUND&&parent.editSides[page]!=null&&!draft.filter(page).relative(inward)) {
      ruleSide=parent.editSides[page];
      shared=false;
    }
    if(parent.testDirection!=null)move=parent.testDirection;
    actor=Math.max(0,Math.min(probe.size()-1,parent.testActor));
    if(page>=PRESETS)selectSlot(0);
    refreshPreview();
  }

  private void rememberTest() {
    parent.testDirection=move;
    parent.testActor=actor;
  }

  private Direction next(Direction side) {
    if(draft.link||inward!=null||oneAxis&&!emitter.isTower())return side.getOpposite();
    return switch(side) {
      case NORTH -> Direction.EAST; case EAST -> Direction.SOUTH; case SOUTH -> Direction.WEST;
      case WEST -> Direction.DOWN; case DOWN -> Direction.UP; case UP -> Direction.NORTH;
    };
  }

  static String text(String key,Object... args) { return UiText.text("screen.fieldemitters.setup."+key,args); }
  static String common(String key,Object... args) { return UiText.text("screen.fieldemitters.control."+key,args); }
  private static String studio(String key) { return AppearanceScreen.text(key); }
  private static String title(int i) { return UiText.text(SECTIONS[i].translationKey()); }
  private static String on(boolean value) { return common(value?"on":"off"); }
  private static String number(float n) {return n==(int)n?Integer.toString((int)n):Float.toString(n);}
  private static String hp(float n) {return number(n)+" HP";}
  private static String hearts(float n) {
    String label=text(n==2?"heart":"hearts");
    return number(n/2)+" "+label;
  }
  private String direction(Direction d) {
    if(inward!=null)return UiText.crossing(d==inward?CrossingSense.INWARD:CrossingSense.OUTWARD);
    return worldDirection(d);
  }
  private static String worldDirection(Direction d) {
    return UiText.direction(d.getOpposite())+" → "+UiText.direction(d);
  }

  private EntityFilter effective() {
    var f=draft.filter(page);
    return shared||f.relative(inward)?f:draft.directions(page).resolve(ruleSide,f);
  }

  private void refreshPreview() {
    preview=new AppearancePreview(emitter,s,emitter.isRail()&&RailGeometry.normal(s,
        emitter.getBlockState(),emitter.getBlockState().getValue(RailBlock.FACING))==Direction.Axis.Y);
    preview.yaw=preview.horizontal()?26:emitter.isTower()?65:136;
  }

  private void replay() {
    playContact=false;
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
    if(previous!=draft.current()) {
      selectedPreset="";
      parent.edited();
      stopSample();
    }
    if(plane!=s.railNormal||centered!=s.railCentered)refreshPreview();
    replay();refresh();
  }

  private void history(boolean back) {
    parent.edited();
    stopSample();
    draft.history(back);
    var barrier=s.barrier;
    if(barrier.relative(inward) && (barrier.crossings==1||barrier.crossings==2))
      parent.guardDirection=barrier.crossings==1?inward:inward.getOpposite();
    else if(Integer.bitCount(barrier.directions)==1)
      parent.guardDirection=Direction.values()[Integer.numberOfTrailingZeros(barrier.directions)];
    if(page<SOUND&&draft.filter(page).relative(inward))shared=true;
    selectedPreset="";
    refreshPreview();replay();refresh();
  }

  private void panel(int next) {
    page=next;
    selectSlot(0);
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

  /** What a filter covers, in a word or two. */
  static String groupLabel(EntityFilter filter) {
    if(filter.inverted||!filter.included.isEmpty()||!filter.excluded.isEmpty())return common("custom");
    int count=Integer.bitCount(filter.groups);
    return count==0?common("off"):count==1?common(GROUPS[Integer.numberOfTrailingZeros(filter.groups)]):
        count==GROUPS.length?text("everything"):text("categoryCount",count);
  }

  private boolean blockingOnlyFromOtherSide() {
    if(s.barrierCovers(move,inward))return false;
    var opposite=move.getOpposite();
    var rule=s.barrierRule(opposite,inward);
    return rule.groups!=0&&rule.direction(opposite,inward);
  }

  private void readout() {
    var network=draft.link?emitter.controls:s;
    result=probe.evaluate(s,network,probe.actor(actor),move,inward);
    pulseTicks=network.pulseTicks;
    String detection=result.pulse()?text("pulse"):result.contact()?text("touch"):
        result.matched()&&network.sensorMode==1?text("nopulse"):network.sensorMode==0?common("off"):text("notTriggered");
    columnLabels=new String[]{title(BLOCK),title(SENSOR),title(DAMAGE)};
    outcomes=new String[]{text(result.blocked()?"blocked":"passes"),detection,
        result.hit()?hp(s.damageAmount):s.damageEnabled?text("miss"):common("off")};
    explanation=result.held()?text("held"):result.checkpoint()?text("checked"):
        result.uncertain()?text("estimate"):result.card()?text("cardhelp"):
        network.sensorMode==1&&result.matched()&&result.blocked()?text("pulsehelp"):
        result.hit()?text("hithelp",hp(s.damageAmount),UiText.seconds(s.damageInterval)):
        result.contact()?text("touchhelp"):
        result.pulse()?common("pulse_length",UiText.seconds(network.pulseTicks))+" · "+common("output_side",UiText.direction(network.outputFace)):
        !result.blocked()&&blockingOnlyFromOtherSide()?
            text("unguarded"):text("simulate");
    if(draft.hasDetails()||!draft.link&&!emitter.overrides.isEmpty())explanation=text("details")+" "+explanation;
    travel=direction(move);
  }

  @Override protected void init() {
    int body=compact?P+24:W;
    fit(body+TunerFrame.NAV,TunerFrame.HEIGHT);
    int x=(width-body-TunerFrame.NAV)/2,y=(height-TunerFrame.HEIGHT)/2;
    top=y+36;
    left=x+TunerFrame.NAV-(compact?R-12:0);
    frame=new TunerFrame(parent,x,y,body,page>=PRESETS?ControlTab.PRESETS:SECTIONS[page],
        b->addRenderableWidget(b),this::history);
    focusNumber=null;
    if(start==0)replay();
    readout();
    if(!compact&&!tutorial&&scene==null)scene=new CrossingScene(probe.actor(actor),result,move,preview.horizontal(),pulseTicks);
    if(numeric>=0||confirmed!=null) {
      for(var widget:children())if(widget instanceof net.minecraft.client.gui.components.AbstractWidget b)b.active=false;
      if(numeric>=0){numberInput();return;}
      button(R,219,137,23,studio("cancel"),false,()->{confirmed=null;refresh();});
      button(R+143,219,139,23,text("confirm"),true,()->{
        var action=confirmed;confirmed=null;action.run();
      });
      return;
    }
    if(compact)button(R,9,137,21,text("show"),false,()->{parent.compact=compact=false;replay();refresh();});
    else {
      button(12,9,126,22,text("hide"),false,()->{parent.compact=compact=true;scene=null;refresh();});
      button(142,9,138,22,text("testAudio",on(parent.testAudio)),parent.testAudio,()->{
        parent.testAudio=!parent.testAudio;stopSample();paused=false;replay();playContact=parent.testAudio;refresh();
      }).quiet().withTooltip(text("testHelp"));
      button(12,217,178,21,text("as",probe.actor(actor).name()),false,()->{
        actor=Math.floorMod(actor+(Screen.hasShiftDown()?-1:1),probe.size());rememberTest();replay();playContact=true;refresh();
      }).withTooltip(text("ashelp"));
      button(194,217,86,21,studio("replay"),false,()->{paused=false;replay();playContact=true;refresh();}).quiet();
      button(12,242,178,21,text("test")+": "+travel,false,()->{
        move=next(move);rememberTest();replay();playContact=true;refresh();
      }).withTooltip(text("directionHelp"));
      button(194,242,86,21,text(paused?"resume":"pause"),paused,()->{
        if(paused)start=System.nanoTime()-held;else held=System.nanoTime()-start;
        paused=!paused;refresh();
      });
    }
    if(page>=PRESETS) {
      button(R+RESET_ALL,9,P-RESET_ALL,21,text("resetAll"),false,()->ask(text(draft.link?"resetLink":"resetHelp"),
          ()->change(()->draft.reset(-1))));
      String[] names={text("builtin"),text("mine"),text("looks"),text("recent")};
      for(int i=0;i<4;i++) {
        int next=i+PRESETS;
        button(R+i*71,42,69,28,names[i],page==next,()->panel(next)).active=!draft.link||next==LIBRARY;
      }
      if(page==PRESETS||page==RECENT)presets();
      else library();
      return;
    }
    if(page==SOUND)sounds();
    else rules();
    button(R,316,page==SOUND?P:137,21,text("resetSection"),false,()->{
      if(page<SOUND&&draft.hasDetails())ask(text("resetHelpRule",title(page)),()->change(()->draft.reset(page)));
      else change(()->draft.reset(page));
    });
    if(page<SOUND)button(R+143,316,139,21,text("exceptions"),false,()->{
      parent.advanced(SECTIONS[page],effective()==draft.filter(page)?null:ruleSide,false);
    }).withTooltip(pageText("advancedHelp")).active=shared||effective()!=draft.filter(page);
  }

  private void presets() {
    var ids=new ArrayList<>(List.of("guard","private","alarm","counter","items","open"));
    if(inward!=null)ids.addAll(List.of("entry","exit","pets","contain"));
    ids.add("gate");
    if(floorAvailable)ids.add("bridge");
    if(emitter.isTower()||floorAvailable&&s.railNormal==1)ids.add("shelter");
    if(page==RECENT) {
      var available=ids;
      ids=new ArrayList<>(recent.stream().filter(available::contains).toList());
    }
    presetBottom=79+((ids.size()+1)/2)*30;
    for(int i=0;i<ids.size();i++) {
      var id=ids.get(i);
      String detail=id.equals("gate")?text("about.gate",direction(parent.guardDirection)):text("about."+id);
      String effect=switch(id) {
        case "bridge" -> text("bridgeHelp");
        case "shelter" -> studio("shelterHint");
        case "alarm","counter","items","gate","private","entry","exit" -> text("effect."+id);
        default -> text("effect");
      };
      button(R+143*(i%2),77+30*(i/2),139,28,text(id),selectedPreset.equals(id),
          ()->selectPreset(id)).detail(detail).withTooltip(text(id)+" · "+detail+"\n"+effect+"\n"+text("presetHelp"));
    }
    if(ids.contains("gate")) {
      button(R,presetBottom,P,20,text("guardSide")+": "+direction(parent.guardDirection),false,()->{
        parent.guardDirection=next(parent.guardDirection);
        if(selectedPreset.equals("gate"))selectPreset("gate");
        else refresh();
      }).setting().withTooltip(text("guardHelp"));
      presetBottom+=25;
    }
    summary=ids.isEmpty()?text("noneRecent"):selectedPreset.equals("bridge")?text("bridgeHelp"):
        selectedPreset.equals("shelter")?studio("shelterHint"):text("presetHelp");
    if(draft.hasDetails()||!emitter.overrides.isEmpty())summary=text("details")+" "+summary;
  }

  private void selectPreset(String id) {
    parent.edited();
    selectedPreset=id;
    recent.remove(id);
    recent.addFirst(id);
    if(recent.size()>6)recent.removeLast();
    int previous=s.railNormal;
    boolean centered=s.railCentered;
    draft.change(()->draft.preset(id,parent.guardDirection,inward));
    if(previous!=s.railNormal||centered!=s.railCentered)refreshPreview();
    if(parent.testActor<0)actor=probe.find(switch(id) {
      case "private","counter","entry","exit","bridge" -> 4;
      case "items" -> 8;case "pets" -> 2;default -> 1;
    });
    if(parent.testDirection==null) {
      if(id.equals("gate"))move=parent.guardDirection;
      if(id.equals("bridge"))move=Direction.DOWN;
      if(inward!=null)move=switch(id) {
        case "pets","contain","exit" -> inward.getOpposite();
        case "gate" -> parent.guardDirection;
        default -> inward;
      };
    }
    replay();refresh();
  }

  private void rules() {
    var f=effective();
    var baseFilter=draft.filter(page);
    var dirs=draft.directions(page);
    boolean custom=f!=baseFilter;
    if(page==SENSOR) {
      var network=draft.link?emitter.controls:s;
      set(MAIN_SWITCH,common("signal",common(MODES[network.sensorMode])),network.sensorMode>0,
          ()->s.sensorMode=(s.sensorMode+1)%3).withTooltip(help(Control.SIGNAL)).active=!draft.link;
    }
    if(page==DAMAGE)set(MAIN_SWITCH,common("damage",on(s.damageEnabled)),s.damageEnabled,
        ()->s.damageEnabled=!s.damageEnabled).withTooltip(help(Control.DAMAGE));
    int side=directionRow();
    button(R,side,this.shared?P:139,23,this.shared?common("rules_for",text("baseRule"))+"    ▸":worldDirection(ruleSide),!this.shared,()->{
      if(this.shared){this.shared=false;ruleSide=Direction.DOWN;}
      else if(ruleSide==Direction.EAST)this.shared=true;
      else ruleSide=Direction.values()[ruleSide.ordinal()+1];
      parent.editSides[page]=this.shared?null:ruleSide;
      refresh();
    }).withTooltip(pageText("scopeHelp")).active=!baseFilter.relative(inward);
    if(!this.shared)button(R+143,side,139,23,text(custom?"inheritFilter":"createFilter"),custom,()->{
      if(custom)ask(pageText("inheritSide"),()->change(()->dirs.inherit(ruleSide)));
      else change(()->dirs.set(ruleSide,EntityFilter.load(baseFilter.save())));
    }).withTooltip(pageText("scopeHelp")).active=!this.shared&&!baseFilter.relative(inward);
    boolean editable=this.shared||custom;
    for(int i=0;i<6;i++) {
      int bit=1<<i;
      button(R+95*(i%3),135+23*(i/3),92,20,common(GROUPS[i]),(f.groups&bit)!=0,
          ()->change(()->f.groups^=bit)).withTooltip(FilterListPanel.text("category."+GROUPS[i]))
          .active=editable&&!(i<2&&f.mobMode!=0||i==2&&f.playerMode!=0||i==3&&f.itemMode!=0);
    }
    String dir=custom?worldDirection(ruleSide)+" · "+on(f.direction(ruleSide)):f.relative(inward)?
        f.crossings==3?text("both"):f.crossings==0?common("off"):direction(f.crossings==1?inward:inward.getOpposite()):
        f.directions==63?text("both"):f.directions==0?common("off"):Integer.bitCount(f.directions)>1?
        text("directionCount",Integer.bitCount(f.directions),Direction.values().length):worldDirection(Direction.values()[Integer.numberOfTrailingZeros(f.directions)]);
    button(R,184,P,20,text("travel")+": "+dir,custom,
        ()->parent.advanced(SECTIONS[page],custom?ruleSide:null,true)).setting().withTooltip(pageText("travelHelp")).active=editable;
    set(208,common("skip_owner",common(f.exemptOwner?"yes":"no")),f.exemptOwner,
        ()->f.exemptOwner=!f.exemptOwner).withTooltip(ownerHelp()).active=editable;
    if(page==SENSOR) {
      var network=draft.link?emitter.controls:s;
      button(R,232,139,20,common("output_side",UiText.direction(network.outputFace)),false,
          ()->change(()->{
            do {s.outputFace=Direction.values()[(s.outputFace.ordinal()+1)%6];}while(s.outputFace==s.inputFace);
          })).withTooltip(help(Control.OUTPUT_SIDE)).active=!draft.link;
      button(R+143,232,139,20,common(network.countItems?"count_each_item":"count_each_stack"),network.countItems,
          ()->change(()->s.countItems=!s.countItems)).withTooltip(help(Control.ITEMS)).active=!draft.link;
      if(network.sensorMode==1&&!draft.link)step(PULSE_ROW,common("pulse_length",UiText.seconds(s.pulseTicks)),
          delta->s.pulseTicks=Math.max(2,Math.min(40,s.pulseTicks+delta)));
    }
    if(page==DAMAGE) {
      for(int i=0;i<3;i++) {
        int amount=1<<i;
        button(R+95*i,232,92,20,hp(amount),s.damageAmount==amount,
            ()->change(()->s.damageAmount=amount)).withTooltip(text("amountHelp"));
      }
      step(DAMAGE_ROW,hp(s.damageAmount)+"   /   "+hearts(s.damageAmount),
          delta->s.damageAmount=Math.max(0,Math.min(ControlSettings.MAX_DAMAGE,s.damageAmount+delta)));
      step(280,common("hit_interval",UiText.seconds(s.damageInterval)),delta->s.damageInterval=
          Math.max(ControlSettings.MIN_DAMAGE_INTERVAL,Math.min(ControlSettings.MAX_DAMAGE_INTERVAL,s.damageInterval+delta)));
    }
  }

  /** Sensor and Damage put their on/off switch above everything it controls. */
  private int directionRow() { return page==BLOCK?MAIN_SWITCH:MAIN_SWITCH+24; }

  private String help(Control control) { return ControlHelp.button(control,"",SECTIONS[page]); }

  private String ownerHelp() {
    return page==SENSOR?help(Control.SKIP_OWNER):FilterListPanel.text("skip_owner."+(page==BLOCK?"blocking":"damage"));
  }

  /** The Blocking, Sensor or Damage wording of a line that all three pages show. */
  private String pageText(String key,Object... args) {
    return text(SECTIONS[page].wordingKey(key),args);
  }

  /** What the page sets for the direction it shows, and how to set another. */
  private String scopeNote() {
    var base=draft.filter(page);
    if(base.relative(inward))return pageText("enclosed");
    if(shared)return pageText("allDirections");
    return effective()==base?pageText("sameAsAll"):pageText("oneDirection",worldDirection(ruleSide));
  }

  private String targetHeading() {
    String key=page==BLOCK?"block":page==SENSOR?"detect":"damage";
    return text("targets."+key+(effective().inverted?".inverted":""));
  }

  private void step(int y,String label,java.util.function.IntConsumer step) {
    for(int sign:new int[]{-1,1})button(R+(sign==1?250:0),y,32,20,sign>0?"+":"−",false,
        ()->change(()->step.accept(sign*(Screen.hasShiftDown()?10:1)))).withTooltip(text("step"));
    button(R+35,y,212,20,label,false,()->{
      numeric=page==SENSOR?0:y==DAMAGE_ROW?1:2;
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
      button(R+143*(i%2),43+24*(i/2),139,21,text("audio"+i),false,
          ()->{stopSample();change(()->draft.sound(id));});
    }
    set(96,common("all_field_sounds",on(s.sounds)),s.sounds,()->{stopSample();s.sounds=!s.sounds;});
    set(120,common("sound_palette",common(STYLES[s.soundStyle])),false,()->{
      stopSample();s.soundStyle=(s.soundStyle+1)%FieldSounds.PALETTES;
    }).active=s.sounds;
    set(144,common("power_on_off_sounds",on(s.powerSounds)),s.powerSounds,()->s.powerSounds=!s.powerSounds).active=s.sounds;
    set(168,common("impact_sounds",on(s.impactSounds)),s.impactSounds,()->s.impactSounds=!s.impactSounds).active=s.sounds;
    set(192,common("damage_sounds",on(s.damageSounds)),s.damageSounds,()->s.damageSounds=!s.damageSounds).active=s.sounds;
    set(216,studio("passageSound")+": "+on(s.passageSound),s.passageSound,()->s.passageSound=!s.passageSound)
        .withTooltip(text("passageHelp")).active=s.sounds&&s.passage;
    for(int i=0;i<4;i++) {
      int id=i;
      button(R+143*(i%2),248+25*(i/2),139,22,text("hear"+i),false,()->listen(id,true))
          .playing(()->playing==id&&sample!=null&&(System.nanoTime()<playingUntil||minecraft.getSoundManager().isActive(sample)))
          .withTooltip(text("listen")).active=s.sounds&&(i<2?s.powerSounds:i==2?s.impactSounds:s.damageSounds);
    }
  }

  private void listen(int event,boolean manual) {
    long now=System.nanoTime();
    if(now-lastSample<120_000_000L||minecraft.player==null)return;
    lastSample=now;
    stopSample();
    var voice=FieldSounds.voice(s.soundStyle,event);
    var p=minecraft.player;
    float gain=s.soundStyle==1&&event==2?.8f:1f;
    sample=new SimpleSoundInstance(voice.sound(),net.minecraft.sounds.SoundSource.BLOCKS,voice.volume()*gain,
        voice.pitch(),net.minecraft.util.RandomSource.create(),p.getX(),p.getEyeY(),p.getZ());
    minecraft.getSoundManager().play(sample);
    playing=manual?event:-1;
    playingUntil=now+450_000_000L;
    if(!manual)return;
    if(event>=2){paused=false;replay();start-=(long)(CrossingScene.CONTACT*1e9);struck=true;preview.hitExample();refresh();}
    if(event==0){paused=false;replay();preview.formExample();refresh();}
  }
  private void stopSample() {
    if(sample!=null&&minecraft.getSoundManager().isActive(sample))minecraft.getSoundManager().stop(sample);
    sample=null;playing=-1;
  }

  private void selectSlot(int i) {
    slot=i;
    if(page==LOOKS) {
      if(looks==null)looks=new AppearanceLibrary();
      name=looks.name(slot);
      return;
    }
    if(page!=LIBRARY)return;
    if(shelf==null)shelf=new RuleShelf();
    name=shelf.name(slot);
    sections=shelf.sections(i)==0?RULE_MASK:shelf.sections(i)&(draft.link?RULE_MASK:FULL_MASK);
  }
  private void library() {
    boolean visual=page==LOOKS;
    for(int i=0;i<(visual?6:RuleShelf.COUNT);i++) {
      int id=i;
      String label=visual?(looks.available(i)?looks.name(i):looks.used(i)?"!":"—"):shelf.sections(i)!=0?shelf.name(i):shelf.exists(i)?"!":"—";
      button(R+143*(i%2),82+23*(i/2),139,20,(i+1)+"   "+label,slot==i,
          ()->{selectSlot(id);refresh();});
    }
    var box=addRenderableWidget(new FieldEditBox(font,left+R+2,top+178,P-4,18,Component.literal(studio("name"))));
    box.setMaxLength(28);box.setValue(name);box.setHint(Component.literal(studio("name")));
    box.setResponder(value->name=value);
    if(!visual)for(int i=0;i<5;i++) {
      int bit=1<<i;
      button(R+95*(i%3),201+(i/3)*23,92,20,((sections&bit)!=0?"✔ ":"+ ")+title(i),(sections&bit)!=0,()->{sections^=bit;refresh();})
          .withTooltip(text("libraryHelp")).active=!draft.link||i<3;
    }
    boolean exists=visual?looks.used(slot):shelf.exists(slot);
    boolean readable=visual?looks.available(slot):shelf.sections(slot)!=0;
    String old=visual?looks.name(slot):shelf.name(slot);
    button(R,252,53,21,studio("load"),true,()->{
      change(()->{
        if(visual)draft.color=looks.restore(slot,s);
        else shelf.load(slot,sections,draft);
      });
    }).withTooltip(text("loadHelp")).active=visual?readable:(shelf.sections(slot)&sections)!=0;
    button(R+56,252,102,21,text("savePreset"),false,()->{
      if(exists)ask(studio("replace")+"  "+old+"?",()->write(0));
      else write(0);
    }).withTooltip(text("localSave")).active=(visual||sections!=0)&&!draft.link;
    button(R+161,252,60,21,text("rename"),false,()->write(1)).active=readable;
    button(R+224,252,58,21,text("delete"),false,()->ask(text("delete")+"  "+
        (slot+1)+"  "+old+"?",()->write(2))).active=exists;
  }

  private void write(int action) {
    try {
      if(action!=2&&name.isBlank()){notice=studio("name");refresh();return;}
      if(page==LOOKS) {
        if(action==0)looks.save(slot,name.strip(),draft.color,s);
        if(action==1)looks.rename(slot,name.strip());
        if(action==2)looks.remove(slot);
      } else {
        if(action==0)shelf.save(slot,name.strip(),sections,draft);
        if(action==1)shelf.rename(slot,name.strip());
        if(action==2)shelf.remove(slot);
      }
      selectSlot(slot);
      notice=action==2?text("removed"):studio("saved");
    } catch(java.io.IOException ex) {notice=studio("error");}
    refresh();
  }

  @Override public void onClose() {
    if(numeric>=0){numeric=-1;notice="";refresh();return;}
    if(confirmed!=null){confirmed=null;refresh();return;}
    parent.onClose();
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
    frame.draw(g,width,height);
    if(!compact&&!tutorial) {
      g.fill(left+287,top+39,left+288,top+339,0xFF33485C);
      fitScissor(g,left+12,top+42,left+280,top+211);
      try {
        double t=(paused?held:System.nanoTime()-start)*1e-9;
        boolean contact=!struck&&t>=CrossingScene.CONTACT&&(result.blocked()||result.hit());
        if(contact) {
          struck=true;
          if(playContact && parent.testAudio && s.sounds && !paused) {
            if(result.hit()&&s.damageSounds)listen(3,false);
            else if(result.blocked()&&s.impactSounds)listen(2,false);
          }
        }
        preview.crossing(g,left+12,top+42,268,169,draft.color,scene,t,contact);
      } finally {g.disableScissor();}
      g.fill(left+12,top+270,left+280,top+350,0xFF172D40);
      String tested=probe.actor(actor).name()+"   ·   "+travel,heading=text("result")+"   ·   "+tested;
      label(g,font.width(heading)>RESULT_WIDTH?tested:heading,21,274,RESULT_WIDTH,0xFF9BE3F0);
      int tone=result.blocked()?0xFFFFBC85:0xFF77E8B8;
      g.fill(left+12,top+270,left+15,top+350,tone);
      for(int i=0;i<3;i++) {
        int x=21+85*i;
        label(g,columnLabels[i],x,285,82,0xFF9BB6C8);
        label(g,outcomes[i],x,295,82,i==0?tone:0xFFE3F7FE);
      }
      paragraph(g,explanation,21,307,251,4,0xFFCBDEEB);
    }
    if(numeric>=0)paragraph(g,limits(),R,116,P,3,0xFFCBF6FF);
    else if(confirmed!=null)paragraph(g,confirm,R,116,P,8,0xFFFFD6A0);
    else {
      if(!compact)label(g,page>=PRESETS?Component.translatable(ControlTab.PRESETS.translationKey()).getString():
          title(page)+"   /   "+(page==BLOCK?groupLabel(effective()):page==SENSOR?
              common(MODES[(draft.link?emitter.controls:s).sensorMode]):page==DAMAGE?
              (s.damageEnabled?hp(s.damageAmount):common("off")):common(STYLES[s.soundStyle])),R,16,page>=PRESETS?P-RESET_ALL:P,0xFFB6F2FA);
      if(page<SOUND) {
        paragraph(g,scopeNote(),R,directionRow()+28,P,page==BLOCK?4:2,0xFFA8C9DA);
        label(g,targetHeading(),R,TARGET_HEADING,P,0xFFB6F2FA);
      }
      if(page==BLOCK)paragraph(g,pageText("advancedHelp"),R,NOTE_ROW,P,5,0xFFB3CCDC);
      if(page==PRESETS||page==RECENT)paragraph(g,summary,R,presetBottom,P,(347-presetBottom)/11,0xFFB3CCDC);
      if(page==LIBRARY||page==LOOKS)paragraph(g,page==LOOKS?studio("libraryHint"):text("libraryHelp"),R,281,P,5,0xFFB3CCDC);
      if(page==SENSOR&&draft.link)paragraph(g,common("this_setting_belongs_to_the_emitter_in_connections"),R,281,P,3,0xFFB3CCDC);
    }
    if(!notice.isEmpty()) {
      if(compact) {
        g.fill(left+R,top+276,left+R+P,top+342,0xFF27384B);
        paragraph(g,notice,R+5,282,P-10,4,0xFFFFD5A6);
      } else {
        g.fill(left+12,top+270,left+280,top+350,0xFF27384B);
        paragraph(g,notice,21,282,248,4,0xFFFFD5A6);
      }
    }
    super.render(g,mx,my,partial);
    endFit(g);
  }
}

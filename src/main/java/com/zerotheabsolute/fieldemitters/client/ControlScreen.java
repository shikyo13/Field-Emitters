package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.client.FittedScreen;
import com.zeromods.core.filter.CrossingSense;
import com.zeromods.core.filter.DirectionFrame;
import com.zerotheabsolute.fieldemitters.*;
import com.zerotheabsolute.fieldemitters.network.ForgePacketDistributor;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/** One edit session for network settings or a single connection. */
public final class ControlScreen extends FittedScreen
    implements com.zeromods.core.client.browser.StackDropScreen {
  private final EmitterEntity emitter;
  /** The emitter the player opened. Fields are numbered and located from here, whichever end stores them. */
  private EmitterEntity opened;
  private final net.minecraft.world.item.ItemStack device;
  final net.minecraft.world.item.ItemStack tuner = FieldEmitters.TUNER.get().getDefaultInstance();
  private boolean tutorialPreview;
  private final Map<Control, AbstractWidget> tutorialControls = new EnumMap<>(Control.class);

  static ControlScreen tutorialPreview(EmitterEntity emitter) {
    var screen = new ControlScreen(emitter);
    screen.tutorialPreview = true;
    return screen;
  }

  void tutorialTab(ControlTab selected) {
    if (!tutorialPreview) throw new IllegalStateException("Not a tutorial preview");
    if (tab != selected) {
      tab = selected;
      detailPage = DetailPage.MAIN;
      rebuildWidgets();
    }
  }

  AbstractWidget tutorialControl(Control control) {return tutorialControls.get(control);}

  net.minecraft.client.gui.screens.Screen lessonPanel(String lesson,int phase) {
    int section=switch(tab) {
      case PRESETS -> SetupScreen.PRESETS;
      case BLOCKING -> RuleDraft.BLOCK;
      case SENSOR -> RuleDraft.SENSOR;
      case DAMAGE -> RuleDraft.DAMAGE;
      case SOUNDS -> RuleDraft.SOUND;
      default -> -1;
    };
    if(phase==0 || phase>=2&&(lesson.equals("items")||lesson.equals("age")))return this;
    if(section>=0)return new SetupScreen(this,emitter,-1,section,true).lesson(lesson,phase);
    if(tab==ControlTab.APPEARANCE)return new AppearanceScreen(this,emitter).lesson();
    return this;
  }

  private String tutorialExample;
  private int tutorialPhase = -1;

  void tutorialExample(String lesson, int phase) {
    if (!tutorialPreview) throw new IllegalStateException("Not a tutorial preview");
    if (lesson.equals(tutorialExample) && phase == tutorialPhase) return;
    tutorialExample = lesson;
    tutorialPhase = phase;
    draft = ControlSettings.load(emitter.controls.save());
    draft.barrier.useCategoryLists();
    draft.sensor.useCategoryLists();
    draft.damage.useCategoryLists();
    detailPage = DetailPage.MAIN;
    filterDirection = null;
    boolean configured = phase >= 2;
    switch (lesson) {
      case "setup" -> {
        enabled = configured;
        emitter.enabled = configured;
        emitter.powered = configured;
        emitter.operationStatus = configured ? "field_running" : "field_switched_off";
      }
      case "rails" -> {
        draft.railNormal = (configured ? Direction.Axis.Y : Direction.Axis.X).ordinal();
        draft.railCentered = !configured;
      }
      case "towers" -> draft.dome = configured;
      case "appearance" -> draft.pattern = configured ? 3 : 0;
      case "formations" -> draft.formation = configured ? 4 : 0;
      case "sound-master" -> draft.sounds = !configured;
      case "sound-power" -> draft.powerSounds = !configured;
      case "sound-impact" -> draft.impactSounds = !configured;
      case "sound-style" -> draft.soundStyle = configured ? 1 : 0;
      case "blocking" -> draft.barrier.groups = configured ? 1 : 0;
      case "age" -> { draft.barrier.groups = 2; draft.barrier.age = configured
          ? com.zeromods.core.filter.EntitySelection.Age.ADULT.ordinal()
          : com.zeromods.core.filter.EntitySelection.Age.ANY.ordinal(); }
      case "items" -> {
        draft.barrier.categoryLists = true;
        draft.barrier.groups = 0;
        if (configured) draft.barrier.addTarget(new com.zeromods.core.filter.FilterTarget(
            com.zeromods.core.filter.FilterTarget.ITEM, "minecraft:gunpowder", ""), false);
      }
      case "sensor" -> { draft.sensor.groups = 1; draft.sensorMode = configured ? 1 : 0; }
      case "damage" -> { draft.damage.groups = 1; draft.damageEnabled = configured; }
      default -> { }
    }
    startDraft();
    // Use the real pending-change controls on the preview's private copy only.
    if (lesson.equals("cards-apply") || lesson.equals("checkpoint-apply")) {
      revision.change(() -> {
        if (lesson.equals("cards-apply")) {
          draft.cards.enabled = true;
          draft.cards.groups.add("builders");
        } else {
          draft.checkpoint.enabled = true;
          draft.checkpoint.players.exemptOwner = false;
          draft.checkpoint.items.itemList.add("minecraft:tnt");
          draft.checkpoint.deny = true;
        }
      });
    }
    rebuildWidgets();
  }

  AbstractWidget tutorialApply() { return frame.applyButton(); }

  AbstractWidget tutorialItemAdd() {
    int x = targetPanel.columnX(false), right = x + targetPanel.columnWidth();
    return children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
        .filter(widget -> widget.getMessage().getString().equals("+")
            && widget.getX() >= x && widget.getX() < right).findFirst().orElseThrow();
  }

  int[] tutorialItemListBounds() {
    if (targetPanel == null) throw new IllegalStateException("Tutorial item list is missing");
    return new int[] {targetPanel.columnX(false), targetPanel.top(), targetPanel.columnWidth(),
        com.zeromods.core.client.filter.ExceptionListPanel.HEIGHT};
  }

  int[] tutorialBounds() {
    return new int[] {left - NAV_WIDTH, top, CONTENT_WIDTH + NAV_WIDTH, PANEL_HEIGHT};
  }

  private ControlSettings draft;
  private int color, left, top, row;
  private ControlTab tab = ControlTab.OVERVIEW;
  private int selectedLink = -1;
  private Direction filterDirection;
  private boolean filterEditable = true;
  private boolean enabled;
  RuleDraft revision;
  private TunerFrame frame;
  private net.minecraft.core.BlockPos selectedTarget;
  Direction testDirection, guardDirection;
  final Direction[] editSides=new Direction[3];
  int testActor=-1;
  boolean testAudio, compact;
  private boolean showGuides = FieldConfig.SHOW_GUIDES.get();
  private String notice = "";
  private com.zeromods.core.client.filter.ExceptionListPanel targetPanel;
  private EntityFilter targetFilter;
  private final int[] targetPages = {0, 0};
  private long textDue;
  private final ControlEditSession edits;
  private boolean inheritPending;
  private int syncTicks;
  private static final int SYNC_INTERVAL_TICKS = 20;
  /** Room above a text box, so its border clears letters that reach below the line. */
  private static final int FIELD_LABEL_HEIGHT = 11;
  private static final int CONTENT_WIDTH=TunerFrame.BODY, NAV_WIDTH=TunerFrame.NAV;
  private static final int PANEL_HEIGHT=TunerFrame.HEIGHT;

  public ControlScreen(EmitterEntity e) {
    super(
        Component.literal(
            UiText.text(
                "screen.fieldemitters.control.field_emitter",
                e.getBlockPos().toShortString(),
                FieldEmitters.version())));
    emitter = opened = e;
    device = e.getBlockState().getBlock().asItem().getDefaultInstance();
    draft = ControlSettings.load(e.controls.save());
    color = e.color;
    enabled = e.enabled;
    edits = new ControlEditSession(e, ForgePacketDistributor::sendToServer, this::receiveEdit);
    selectEditScope();
  }

  @Override
  public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

  public boolean isPauseScreen() {
    return false;
  }

  private void redraw() {
    applyChanges();
    rebuildWidgets();
  }

  protected void init() {
    targetPanel = null;
    targetFilter = null;
    tutorialControls.clear();
    fit(CONTENT_WIDTH + NAV_WIDTH, PANEL_HEIGHT);
    labels.clear();
    syncFields();
    left = (width - CONTENT_WIDTH - NAV_WIDTH) / 2 + NAV_WIDTH;
    top = (height - PANEL_HEIGHT) / 2;
    row = top + 44;
    filterEditable = true;
    frame=new TunerFrame(this,left-NAV_WIDTH,top,CONTENT_WIDTH,tab,b->addRenderableWidget(b),this::history);
    if (tab == ControlTab.OVERVIEW) overviewControls();
    if (tab.hasFilter()) filterControls();
    if (tab == ControlTab.APPEARANCE) appearanceControls();
    if (tab == ControlTab.FIELD) fieldControls();
    if (tab == ControlTab.CONNECTIONS) connectionsControls();
    if (tab == ControlTab.ACCESS) accessControls();
    summarize();
    if (sending()) for (var child:children()) if(child instanceof AbstractWidget widget)widget.active=false;
  }

  private void syncFields() {
    draft=revision.s;
    color=revision.color;
    enabled=revision.enabled;
    showGuides=revision.device.getBoolean("Guides");
  }

  void lessons() {
    applyPending();
    minecraft.setScreen(new LessonIndex(minecraft.screen));
  }

  void guide() {
    applyPending();
    com.zerotheabsolute.fieldemitters.client.tutorial.FieldTutorial.open(minecraft.screen,guideChapter());
  }

  private String guideChapter() {
    if (detailPage == DetailPage.DIRECTIONS) return "directions";
    return switch (tab) {
      case OVERVIEW -> emitter.isTower() ? "towers" : emitter.isRail() ? railChapter() : "setup";
      case PRESETS -> "quick";
      case FIELD -> emitter.isTower() ? "towers" : emitter.isRail() ? railChapter() : "setup";
      case BLOCKING -> "blocking";
      case SENSOR -> "sensor";
      case DAMAGE -> "damage";
      case APPEARANCE -> "studio";
      case SOUNDS -> "sounds";
      case CONNECTIONS -> "networks";
      case ACCESS -> "cards";
    };
  }

  private String railChapter() {
    return emitter.getBlockState().getBlock() instanceof CornerRailBlock ? "corners" : "rails";
  }

  private String patternLabel() {
    String key = ControlSettings.PATTERNS.get(draft.pattern);
    return UiText.text("screen.fieldemitters.control.pattern", UiText.text("screen.fieldemitters.control." + key));
  }

  /** The redstone side row is taller than the space above the shortcuts, so they move down. */
  private int overviewTop() {
    return top + (draft.inputMode == 0 ? 0 : ScreenMetrics.REDSTONE_ROW_CLEARANCE);
  }

  private void drawDevice(GuiGraphics g) {
    int x = left + 12, y = overviewTop() + 174;
    int accent = 0xFF000000 | FieldVisuals.tint(draft,color);
    g.fill(x, y, x + 380, y + 115, 0xFF182B3C);
    g.fill(x, y, x + 115, y + 115, 0xFF203547);
    for (int i = 7; i < 115; i += 12) {
      g.fill(x + i, y, x + i + 1, y + 115, 0xFF263F52);
      g.fill(x, y + i, x + 115, y + i + 1, 0xFF263F52);
    }
    for (int dx : new int[] {0, 113}) for (int dy : new int[] {0, 113}) {
      int u = x + dx, v = y + dy;
      g.fill(u - (dx == 0 ? 0 : 8), v, u + (dx == 0 ? 10 : 2), v + 2, 0xFF9FBBC8);
      g.fill(u, v - (dy == 0 ? 0 : 8), u + 2, v + (dy == 0 ? 10 : 2), 0xFF9FBBC8);
    }
    g.pose().pushPose();
    g.pose().translate(x + 9, y + 9, 0);
    // Enlarge the portrait in screen space without distorting its lighting or GUI depth.
    g.pose().last().pose().scale(6, 6, 1);
    g.renderItem(device, 0, 0);
    g.pose().popPose();

    int label = x + 147;
    g.drawString(font, font.plainSubstrByWidth(device.getHoverName().getString(), 218),
        label, y + 13, 0xE7F9FF, false);
    g.fill(label, y + 29, x + 367, y + 30, 0xFF345264);
    g.fill(label, y + 37, label + 10, y + 47, accent);
    String hex = Integer.toHexString(0x1000000 | color & 0xFFFFFF).substring(1).toUpperCase(Locale.ROOT);
    String shownColor=draft.pattern==FieldVisuals.AURORA&&draft.palette!=5?
        AppearanceScreen.text("palette"+draft.palette):UiText.text("message.fieldemitters.tuneritem.field_color",hex);
    g.drawString(font, font.plainSubstrByWidth(shownColor,202),
        label + 16, y + 38, 0xCEE2EB, false);
    String formation = emitter.isTower()
        ? UiText.text("screen.fieldemitters.control.projection", UiText.formation(draft.projection))
        : UiText.text("screen.fieldemitters.control.formation", UiText.formation(draft.formation));
    g.drawString(font, font.plainSubstrByWidth(formation, 220), label, y + 54, 0xCEE2EB, false);
    String extent = emitter.isTower()
        ? UiText.text("screen.fieldemitters.control.radius_blocks", draft.sphereRadius)
        : emitter.isRail() ? UiText.text("screen.fieldemitters.control.field_shape", planeName())
        : patternLabel();
    g.drawString(font, font.plainSubstrByWidth(extent, 220), label, y + 70, 0xCEE2EB, false);
    g.fill(label, y + 86, x + 367, y + 87, 0xFF345264);
    String values = UiText.number(emitter.networkEnergy) + " / " + UiText.number(emitter.networkCapacity);
    String energy = UiText.text("screen.fieldemitters.control.stored_fe", values);
    if (font.width(energy) > 220) energy = values + " FE";
    g.drawString(font, font.plainSubstrByWidth(energy, 220), label, y + 93, 0xFFBDD7DF, false);
    int filled = (int) (220 * Math.max(0, Math.min(1,
        (double) emitter.networkEnergy / Math.max(1, emitter.networkCapacity))));
    g.fill(label, y + 106, label + 220, y + 109, 0xFF345264);
    g.fill(label, y + 106, label + filled, y + 109, 0xFF6BE0C1);
  }

  void open(ControlTab destination) {
    applyPending();
    edits.cancelPoll();
    if (sending() || tutorialPreview) return;
    if (!targetValid()) { notice=SetupScreen.common("field_disconnected_reopen_settings");return; }
    tab=destination;
    detailPage=DetailPage.MAIN;
    filterDirection=null;
    syncFields();
    if (tab==ControlTab.APPEARANCE&&!revision.link) {
      minecraft.setScreen(new AppearanceScreen(this,emitter));
    } else if (tab.hasFilter() || tab==ControlTab.SOUNDS || tab==ControlTab.PRESETS) {
      int section=switch(tab) {
        case SENSOR -> RuleDraft.SENSOR;
        case DAMAGE -> RuleDraft.DAMAGE;
        case SOUNDS -> RuleDraft.SOUND;
        case PRESETS -> revision.link?SetupScreen.LIBRARY:SetupScreen.PRESETS;
        default -> RuleDraft.BLOCK;
      };
      openSetup(section);
    } else returnTo(destination);
  }

  private void openSetup(int section) {
    edits.cancelPoll();
    if(!targetValid()) {notice=SetupScreen.common("field_disconnected_reopen_settings");return;}
    minecraft.setScreen(new SetupScreen(this,emitter,selectedLink,section,
        emitter.isRail() && (availablePlanes() & (1 << Direction.Axis.Y.ordinal())) != 0));
  }

  void returnTo(ControlTab destination) {
    advanced(destination,null,false);
  }

  void advanced(ControlTab destination,Direction side,boolean travel) {
    tab=destination;
    detailPage=travel?DetailPage.DIRECTIONS:DetailPage.MAIN;
    filterDirection=side;
    labels.clear();
    if (minecraft.screen==this) rebuildWidgets();
    else minecraft.setScreen(this);
  }

  private void history(boolean back) {
    applyPending();
    revision.history(back);
    syncFields();
    notice="";
    rebuildWidgets();
  }

  private boolean targetValid() {
    return selectedLink<0 || selectedLink<emitter.links.size() &&
        selectedTarget.equals(emitter.links.get(selectedLink).target());
  }

  int linkNumber() {
    var connections=FieldConnection.of(opened);
    for(int i=0;i<connections.size();i++)
      if(connections.get(i).stores(emitter,selectedTarget))return i+1;
    return selectedLink+1;
  }

  /** The far end of the selected field, seen from the emitter the player opened. */
  private net.minecraft.core.BlockPos linkEnd() {return opened==emitter?selectedTarget:emitter.getBlockPos();}

  String scopeName() {
    String target=selectedLink<0?SetupScreen.text("network")+"   /   "+emitter.getBlockPos().toShortString():
        SetupScreen.text("link")+" "+linkNumber()+"   /   "+linkEnd().toShortString();
    return target+"    ·    "+Component.translatable(tab.translationKey()).getString();
  }

  boolean sending() {return edits.busy()&&!edits.polling();}
  boolean permitted() {return !revision.worldChanged()||!emitter.presetLocked;}
  String status() {
    if (!targetValid()) return SetupScreen.common("field_disconnected_reopen_settings");
    if (sending()) return SetupScreen.text("busy");
    if (!permitted()) return SetupScreen.common("locked_preset",emitter.presetId);
    return notice;
  }

  private void confirm(String question,Runnable yes) {
    var previous=minecraft.screen;
    minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(ok->{
      if (ok) yes.run();
      else minecraft.setScreen(previous);
    },Component.literal(question),Component.literal(scopeName())));
  }

  private void leave(Runnable next) {
    applyPending();
    edits.cancelPoll();
    if(sending())return;
    if(revision.dirty())confirm(SetupScreen.text("discardCheck"),next);
    else next.run();
  }

  void discard() {
    leave(()->{
      loadTarget(targetValid()?selectedLink:-1);
      returnTo(ControlTab.OVERVIEW);
    });
  }

  private void loadTarget(int index) {
    selectedLink=index;
    if (index>=0) {
      FieldGuide.source=emitter.getBlockPos();
      FieldGuide.target=emitter.links.get(index).target();
      FieldGuide.until=emitter.getLevel().getGameTime()+200;
    }
    Arrays.fill(editSides,null);
    testDirection=guardDirection=null;
    testActor=-1;
    draft=ControlSettings.load((index<0?emitter.controls:emitter.settings(emitter.links.get(index))).save());
    enabled=emitter.enabled;
    color=emitter.color;
    notice="";
    selectEditScope();
  }

  private void map() {
    applyPending();
    edits.cancelPoll();
    if(connected())minecraft.setScreen(new LinkMap(this,opened,selectedLink<0?0:linkNumber()-1));
  }

  private boolean connected() {return !FieldConnection.of(opened).isEmpty();}

  /** Opens one field's settings on the emitter that stores them. */
  void inspect(FieldConnection connection) {
    if(connection.owner()==emitter){inspectLink(connection.link().target());return;}
    if(!FieldControls.editable(connection.owner(),minecraft.player)){
      notice=UiText.text("screen.fieldemitters.fieldclient.this_field_is_private_ask_its_owner_for");
      returnTo(ControlTab.CONNECTIONS);
      return;
    }
    leave(()->{
      var owner=new ControlScreen(connection.owner());
      owner.opened=opened;
      minecraft.setScreen(owner);
      owner.inspectLink(connection.link().target());
    });
  }

  /** Returns to the rules every field of the opened emitter shares. */
  void inspectNetwork() {
    if(opened==emitter){inspectLink(null);return;}
    leave(()->{
      var home=new ControlScreen(opened);
      minecraft.setScreen(home);
      home.open(ControlTab.BLOCKING);
    });
  }

  private void overviewShortcuts() {
    int y = overviewTop() + 149;
    addRenderableWidget(new FieldButton(left+12,y,132,21,Component.literal(SetupScreen.text("choosePreset")),
        b -> open(ControlTab.PRESETS),true)).withTooltip(SetupScreen.text("presetHelp"));
    addRenderableWidget(new FieldButton(left+148,y,114,21,Component.literal(SetupScreen.common("fields")),
        b -> leave(RemoteScreen::openManager),false));
    addRenderableWidget(new FieldButton(left+266,y,126,21,Component.literal(SetupScreen.text("map")),
        b -> map(),false)).active=connected();
  }

  void inspectLink(net.minecraft.core.BlockPos target) {
    if (Objects.equals(selectedTarget,target)) {open(ControlTab.BLOCKING);return;}
    leave(()->{
      int index=-1;
      if(target!=null) {
        for (int i=0;i<emitter.links.size();i++)
          if(emitter.links.get(i).target().equals(target)){index=i;break;}
        if(index<0){returnTo(ControlTab.OVERVIEW);return;}
      }
      loadTarget(index);
      open(ControlTab.BLOCKING);
    });
  }

  private void overviewControls() {
    overviewShortcuts();
    row += 42;
    button(
        Control.FIELD,
        UiText.text(
            "screen.fieldemitters.control.field",
            (enabled
                ? UiText.text("screen.fieldemitters.control.on")
                : UiText.text("screen.fieldemitters.control.off"))),
        () -> {
          enabled = !enabled;
          redraw();
        });
    button(
        Control.TURN_ON,
        UiText.text(
            "screen.fieldemitters.control.turn_on",
            new String[] {
                  UiText.text("screen.fieldemitters.control.whenever_energy_is_available"),
                  UiText.text("screen.fieldemitters.control.when_redstone_is_on"),
                  UiText.text("screen.fieldemitters.control.when_redstone_is_off")
                }
                [draft.inputMode]),
        () -> {
          draft.inputMode = (draft.inputMode + 1) % 3;
          redraw();
        });
    if (draft.inputMode != 0)
      button(
          Control.READ_REDSTONE_FROM,
          UiText.text(
              "screen.fieldemitters.control.read_redstone_from",
              draft.inputAny
                  ? UiText.text("screen.fieldemitters.control.any_side")
                  : sideName(draft.inputFace)),
          () -> {
            if (draft.inputAny) {
              draft.inputAny = false;
              draft.inputFace = Direction.DOWN == draft.outputFace ? Direction.UP : Direction.DOWN;
            } else {
              var next = nextFace(draft.inputFace, draft.outputFace);
              if (next.ordinal() <= draft.inputFace.ordinal()) draft.inputAny = true;
              else draft.inputFace = next;
            }
            redraw();
          });
  }

  private enum DetailPage {
    MAIN,
    DIRECTIONS
  }

  private DetailPage detailPage = DetailPage.MAIN;

  private EntityFilter sharedFilter() {
    return tab == ControlTab.BLOCKING
        ? draft.barrier
        : tab == ControlTab.SENSOR ? draft.sensor : draft.damage;
  }

  private com.zeromods.core.filter.DirectionalRules<Direction, EntityFilter> filterRules() {
    return tab == ControlTab.BLOCKING
        ? draft.barrierDirections
        : tab == ControlTab.SENSOR ? draft.sensorDirections : draft.damageDirections;
  }

  private void filterControls() {
    var shared = sharedFilter();
    var rules = filterRules();
    boolean relative = emitter.enclosed && shared.frame == DirectionFrame.RELATIVE;
    if (relative) filterDirection = null;
    filterEditable = relative || filterDirection == null || rules.has(filterDirection);
    var filter = filterDirection == null ? shared : rules.resolve(filterDirection, shared);
    if (detailPage == DetailPage.DIRECTIONS) {
      detailHeader(pageText("directions"));
      note(pageText("directions_note"));
      directionControls(shared,filter,emitter.enclosed,relative);
      return;
    }
    detailHeader(SetupScreen.text("exceptionsFor",ruleSummary()));
    filterTargets(filter);
    if(targetPanel==null)ageControl(filter);
    row+=8;
    if (selectedLink<0 && tab==ControlTab.SENSOR)
      button(Control.RESET_CROSSING,SetupScreen.text("clearCounter")+"   ·   "+SetupScreen.common(revision.clearCounter?"yes":"no"),
          ()->{revision.clearCounter=!revision.clearCounter;redraw();});
    if (selectedLink<0 && tab==ControlTab.DAMAGE)
      button(Control.FIZZLE_PARTICLES,SetupScreen.common("fizzle_particles",SetupScreen.common(draft.fizzleEffects?"on":"off")),
          ()->{draft.fizzleEffects=!draft.fizzleEffects;redraw();});
  }

  private void filterTargets(EntityFilter f) {
    if (f.useCategoryLists()) {
      categoryListControls(f);
      return;
    }
    legacyFilterTargets(f);
  }

  private void categoryListControls(EntityFilter f) {
    note(FilterListPanel.text("category_help",
        FilterListPanel.text(tab.purpose().name().toLowerCase(java.util.Locale.ROOT)+".exclude")));
    targetFilter = f;
    targetPanel = FilterListPanel.create(f, tab.purpose(), left+12, row, ScreenMetrics.CONTENT_WIDTH,
        targetPages, exclude -> {
          applyPending();
          minecraft.setScreen(new TargetEntryScreen(this,f,exclude,emitter.getBlockPos(),this::applyChanges,targetPanel.heading(exclude)));
        }, this::redraw);
    targetPanel.widgets(button -> { button.active = filterEditable && !emitter.presetLocked; addRenderableWidget(button); });
    row += com.zeromods.core.client.filter.ExceptionListPanel.HEIGHT + 6;
    var age=small(Control.AGE, UiText.text("screen.fieldemitters.control.age",UiText.text("screen.fieldemitters.control."+
        new String[]{"any_age","babies_only","adults_only"}[f.age])),left+12,row,124,()->{f.age=(f.age+1)%3;redraw();});
    age.setTooltip(Tooltip.create(Component.literal(FilterListPanel.text("age_help"))));
    small(Control.ADVANCED_FILTERS,UiText.text("screen.fieldemitters.pages.entity_rules"),left+268,row,124,()-> {
      applyPending();minecraft.setScreen(new EntityMatchScreen(this,f,this::applyChanges,null));
    }).setTooltip(Tooltip.create(Component.literal(FilterListPanel.text("details_help"))));
    row += 23;
  }

  private void legacyFilterTargets(EntityFilter f) {
    small(
        tab == ControlTab.BLOCKING
            ? (f.inverted ? Control.ALLOW_SELECTED : Control.BLOCK_SELECTED)
            : tab == ControlTab.SENSOR
                ? (f.inverted ? Control.DETECT_UNSELECTED : Control.DETECT_SELECTED)
                : Control.DAMAGE_SELECTED,
        (tab == ControlTab.BLOCKING
            ? (f.inverted
                ? UiText.text("screen.fieldemitters.control.allow_selected_only")
                : UiText.text("screen.fieldemitters.control.block_selected"))
            : tab == ControlTab.SENSOR
                ? (f.inverted
                    ? UiText.text("screen.fieldemitters.control.detect_unselected")
                    : UiText.text("screen.fieldemitters.control.detect_selected"))
                : (f.inverted
                    ? UiText.text("screen.fieldemitters.control.damage_unselected")
                    : UiText.text("screen.fieldemitters.control.damage_selected"))),
        left + 12,
        row,
        ScreenMetrics.HALF_CONTENT_WIDTH,
        () -> {
          f.inverted = !f.inverted;
          redraw();
        });
    row += ScreenMetrics.ROW_HEIGHT;
    var controls = new Control[] {Control.MOB_LIST, Control.ITEM_LIST, Control.PLAYER_LIST};
    var keys = new String[] {"mob_list", "item_list", "player_list"};
    int[] modes = {f.mobMode, f.itemMode, f.playerMode};
    int[] counts = {
      f.mobList.size(), f.itemList.size(), f.playerList.size() + f.accessGroups.size()
    };
    for (int i = 0; i < controls.length; i++) {
      final int list = i;
      var button =
          small(
              controls[i],
              UiText.text("screen.fieldemitters.control." + keys[i]),
              left + ScreenMetrics.CONTENT_INSET + i * ScreenMetrics.THIRD_COLUMN_STEP,
              row,
              ScreenMetrics.THIRD_CONTENT_WIDTH,
              ScreenMetrics.MENU_HEIGHT,
              () -> {
                applyPending();
                minecraft.setScreen(
                    list == 2
                        ? new PlayerListScreen(
                            this, emitter.getBlockPos(), f, tab.purpose(), this::applyChanges)
                        : new TypeListScreen(this, f, list == 1, tab.purpose(), this::applyChanges)
                            .withEntityDetails(
                                individual -> {
                                  sample(f, individual);
                                  return notice;
                                }));
              },
              false);
      String summary = listSummary(modes[i], counts[i]);
      button.detail(summary);
      if (filterEditable)
        button.setTooltip(
            Tooltip.create(
                Component.literal(
                    button.getMessage().getString()
                        + " — "
                        + summary
                        + "\n\n"
                        + ControlHelp.button(controls[i], "", tab))));
    }
    row += ScreenMetrics.MENU_STEP;
  }

  private String listSummary(int mode, int count) {
    if (mode == 0) return pageText("categories");
    String action =
        tab == ControlTab.BLOCKING
            ? (mode == 1 ? "block" : "allow")
            : tab == ControlTab.SENSOR ? "detect" : "damage";
    return pageText(
        "list_" + action + (mode == 1 || tab == ControlTab.BLOCKING ? "" : "_except"), count);
  }

  private void ageControl(EntityFilter f) {
    small(
        Control.AGE,
        UiText.text(
            "screen.fieldemitters.control.age",
            new String[] {
                  UiText.text("screen.fieldemitters.control.any_age"),
                  UiText.text("screen.fieldemitters.control.babies_only"),
                  UiText.text("screen.fieldemitters.control.adults_only")
                }
                [f.age]),
        left + 12,
        row,
        ScreenMetrics.CONTENT_WIDTH,
        () -> {
          f.age = (f.age + 1) % 3;
          redraw();
        });
    row += ScreenMetrics.COMPACT_ROW_HEIGHT;
  }

  private String ruleSummary() {
    return filterDirection == null ? SetupScreen.text("baseRule") : travelName(filterDirection);
  }

  private static String pageText(String key, Object... args) {
    return UiText.text("screen.fieldemitters.pages." + key, args);
  }

  private void detailHeader(String title) {
    addRenderableWidget(
        new FieldButton(
            left + ScreenMetrics.CONTENT_INSET,
            row,
            ScreenMetrics.BACK_WIDTH,
            ScreenMetrics.BUTTON_HEIGHT,
            Component.translatable("screen.fieldemitters.access.back"),
            b -> {
              open(tab);
            },
            false));
    labels.add(
        new Label(
            title,
            left
                + ScreenMetrics.CONTENT_INSET
                + ScreenMetrics.BACK_WIDTH
                + ScreenMetrics.COLUMN_GAP,
            row + 5,
            ScreenMetrics.CONTENT_WIDTH - ScreenMetrics.BACK_WIDTH - ScreenMetrics.COLUMN_GAP));
    row += ScreenMetrics.DETAIL_HEADER_HEIGHT;
  }

  /** Explains the page above its controls. */
  private void note(String text) {
    for (var line : font.getSplitter().splitLines(text, ScreenMetrics.CONTENT_WIDTH, net.minecraft.network.chat.Style.EMPTY)) {
      labels.add(new Label(line.getString(), left + ScreenMetrics.CONTENT_INSET, row));
      row += font.lineHeight + 2;
    }
    row += ScreenMetrics.COLUMN_GAP;
  }

  private void appearanceControls() {
    detailHeader(Component.translatable(tab.translationKey()).getString());
    colorControls();
    displayControls();
  }

  private void colorControls() {
    field(
        Control.CUSTOM_COLOR_6_DIGIT_HEX_CODE,
        UiText.text("screen.fieldemitters.control.custom_color_6_digit_hex_code"),
        String.format("%06X", color),
        v -> {
          try {
            if (!v.matches("#?[0-9a-fA-F]{6}")) throw new NumberFormatException();
            color = Integer.parseInt(v.replace("#", ""), 16) & 0xffffff;
          } catch (NumberFormatException ex) {
            notice =
                UiText.text("screen.fieldemitters.control.invalid_color_previous_color_retained");
          }
        },
        left + 12,
        row,
        ScreenMetrics.CONTENT_WIDTH);
    row += FIELD_LABEL_HEIGHT + 20;
    button(
        Control.EFFECT_COLOR,
        UiText.text(
            "screen.fieldemitters.control.effect_color",
            (draft.customAccent
                ? UiText.text("screen.fieldemitters.control.custom_accent")
                : UiText.text("screen.fieldemitters.control.matches_field"))),
        () -> {
          draft.customAccent = !draft.customAccent;
          redraw();
        });
    if (draft.customAccent) {
      colorPresets(
          UiText.text("screen.fieldemitters.control.effect_color_presets"),
          draft.particleColor,
          c -> draft.particleColor = c);
      field(
          Control.EFFECT_COLOR_6_DIGIT_HEX,
          UiText.text("screen.fieldemitters.control.effect_color_6_digit_hex"),
          String.format("%06X", draft.particleColor),
          v -> {
            if (v.matches("#?[0-9a-fA-F]{6}"))
              draft.particleColor = Integer.parseInt(v.replace("#", ""), 16);
            else
              notice =
                  UiText.text(
                      "screen.fieldemitters.control.invalid_effect_color_previous_color_retained");
          },
          left + 12,
          row,
          ScreenMetrics.CONTENT_WIDTH);
      row += FIELD_LABEL_HEIGHT + 20;
    }
  }

  private void displayControls() {
    button(
        Control.LIGHT_NEARBY_BLOCKS,
        UiText.text(
            "screen.fieldemitters.control.light_nearby_blocks",
            (draft.light
                ? UiText.text("screen.fieldemitters.control.yes")
                : UiText.text("screen.fieldemitters.control.no_for_dark_mob_farms"))),
        () -> {
          draft.light = !draft.light;
          redraw();
        });
    button(
        Control.SHOW_FORCEFIELD,
        UiText.text(
            "screen.fieldemitters.control.show_forcefield",
            (draft.visible
                ? UiText.text("screen.fieldemitters.control.yes")
                : UiText.text("screen.fieldemitters.control.no_still_works"))),
        () -> {
          draft.visible = !draft.visible;
          redraw();
        });
    button(
        Control.DIRECTION_GUIDES,
        UiText.text(
            "screen.fieldemitters.control.direction_guides",
            (showGuides
                ? UiText.text("screen.fieldemitters.control.show_with_tuner")
                : UiText.text("screen.fieldemitters.control.hidden"))),
        () -> {
          showGuides = !showGuides;
          revision.device.putBoolean("Guides",showGuides);
          redraw();
        });
  }

  private void fieldControls() {
    if (emitter.isTower()) {
      button(
          Control.SHAPE,
          UiText.text(
              "screen.fieldemitters.control.shape",
              (draft.dome
                  ? UiText.text("screen.fieldemitters.control.dome")
                  : UiText.text("screen.fieldemitters.control.full_sphere"))),
          () -> {
            draft.dome = !draft.dome;
            redraw();
          });
      small(Control.RADIUS,"−",left+12,row,38,()->{
        draft.sphereRadius = Math.max(SphereField.MIN_RADIUS, draft.sphereRadius - 2);redraw();
      }).active=draft.sphereRadius>SphereField.MIN_RADIUS;
      small(Control.RADIUS,SetupScreen.common("radius_blocks",draft.sphereRadius),left+54,row,296,()->{
        draft.sphereRadius=SphereField.DEFAULT_RADIUS;redraw();
      }).withTooltip(SetupScreen.text("resetRadius"));
      small(Control.RADIUS,"+",left+354,row,38,()->{
        draft.sphereRadius = Math.min(SphereField.MAX_RADIUS, draft.sphereRadius + 2);redraw();
      }).active=draft.sphereRadius<SphereField.MAX_RADIUS;
      row+=24;
    }
    if (emitter.isRail() && Integer.bitCount(availablePlanes()) < 2) {
      labels.add(new Label(UiText.text("screen.fieldemitters.control.field_shape", planeName()), left + 12, row));
      row += ScreenMetrics.ROW_HEIGHT;
      labels.add(new Label(UiText.text("screen.fieldemitters.control.orientation_from_mounts"), left + 12, row));
      row += ScreenMetrics.ROW_HEIGHT;
      if (effectivePlane() == Direction.Axis.Y && !draft.railCentered)
        button(Control.FIELD_SHAPE, UiText.text("screen.fieldemitters.control.centered_pane"), () -> {
          draft.railCentered = true;
          redraw();
        });
    } else if (emitter.isRail())
      button(
          Control.FIELD_SHAPE,
          UiText.text("screen.fieldemitters.control.field_shape", planeName()),
          () -> {
            cyclePlane();
            redraw();
          });
    if(emitter.isTower()||emitter.isRail()) {
      addRenderableWidget(new FieldButton(left+12,row,380,20,Component.literal(AppearanceScreen.text("shelter")+
          ": "+SetupScreen.common(draft.shelter?"on":"off")),b->{draft.shelter=!draft.shelter;redraw();},
          draft.shelter)).setting().withTooltip(AppearanceScreen.text("shelterHint"));
      row+=28;
    } else {
      labels.add(new Label(SetupScreen.text("postShape"),left+12,row));
      row+=28;
    }
    addRenderableWidget(new FieldButton(left+12,row,380,22,Component.translatable(ControlTab.CONNECTIONS.translationKey()),
        b->open(ControlTab.CONNECTIONS),false));
  }

  private void connectionsControls() {
    if(selectedLink>=0)note(SetupScreen.text("link")+" "+linkNumber()+"   ·   "+linkEnd().toShortString()+"   ·   "+
        SetupScreen.text(emitter.overrides.containsKey(selectedTarget)?"linkOwn":"linkSame"));
    else if(connected())note(SetupScreen.text("linkHelp"));
    addRenderableWidget(new FieldButton(left+12,row,380,22,Component.literal(SetupScreen.text("map")),
        b->map(),true)).active=connected();
    row+=26;
    if(selectedLink>=0) {
      button(Control.EDITING,SetupScreen.text("editNetwork"),this::inspectNetwork);
      if(emitter.overrides.containsKey(selectedTarget))
        button(Control.USE_GROUP_RULES,SetupScreen.common("use_group_rules"),()->{
          applyPending();
          if(revision.dirty()){notice=SetupScreen.text("resolve");return;}
          confirm(SetupScreen.text("inheritCheck"),()->{
            returnTo(ControlTab.CONNECTIONS);
            inheritPending=true;
            apply();
          });
        });
    }
    row+=12;
  }

  private void accessControls() {
    labels.add(
        new Label(
            UiText.text(
                "screen.fieldemitters.cards.management_summary",
                emitter.managementPublic
                    ? UiText.text("screen.fieldemitters.cards.public")
                    : UiText.text("screen.fieldemitters.cards.private"),
                emitter.managerIds.size()),
            left + 12,
            row));
    row += 18;
    button(
        Control.MANAGERS_AND_PUBLIC_ACCESS,
        UiText.text("screen.fieldemitters.cards.management"),
        () -> {
          applyPending();
          minecraft.setScreen(new ManagementScreen(this, emitter.getBlockPos()));
        });
    row += 24;
    labels.add(
        new Label(
            UiText.text(
                "screen.fieldemitters.cards.summary",
                UiText.text(
                    "screen.fieldemitters.cards." + (draft.cards.enabled ? "enabled" : "disabled")),
                cardGroupSummary()),
            left + 12,
            row));
    row += 18;
    button(
        Control.ISSUE_AND_REVOKE_BADGES,
        UiText.text("screen.fieldemitters.cards.title"),
        () -> {
          applyPending();
          minecraft.setScreen(
              new CardScreen(
                  this, emitter.getBlockPos(), emitter.owner, draft.cards, this::applyChanges));
        });
    row += 24;
    labels.add(
        new Label(
            UiText.text(
                "screen.fieldemitters.cards.checkpoint_summary",
                UiText.text(
                    "screen.fieldemitters.cards."
                        + (draft.checkpoint.enabled ? "enabled" : "disabled"))),
            left + 12,
            row));
    row += 18;
    button(
        Control.INVENTORY_CHECKPOINT,
        UiText.text("screen.fieldemitters.control.inventory_checkpoint"),
        () -> {
          applyPending();
          minecraft.setScreen(
              new CheckpointScreen(
                  this, emitter.getBlockPos(), draft.checkpoint, this::applyChanges));
        });
  }

  @Override
  public void tick() {
    if(tutorialPreview)return;
    if(!canConfigure()){textDue=0;minecraft.setScreen(null);return;}
    if(edits.timedOut()&&!notice.equals(UiText.text("message.fieldemitters.edit.timeout"))) {
      inheritPending=false;
      notice=UiText.text("message.fieldemitters.edit.timeout");
      rebuildWidgets();
    }
    if(textDue!=0&&System.currentTimeMillis()>=textDue)applyPending();
    if(++syncTicks>=SYNC_INTERVAL_TICKS && !revision.dirty() && textDue==0 &&
        !edits.busy() && targetValid() && !(getFocused() instanceof EditBox)) {
      syncTicks=0;
      edits.submit(snapshot(),false,false,true);
    }
  }

  private void applyPending() {
    edits.cancelPoll();
    if(textDue!=0)applyChanges();
  }

  @Override public void onClose() {leave(()->minecraft.setScreen(null));}

  boolean canConfigure() {
    return minecraft.player!=null && !emitter.isRemoved() && FieldControls.editable(emitter,minecraft.player);
  }

  private void applyChanges() {
    if(tutorialPreview)return;
    edits.cancelPoll();
    textDue=0;
    edited();
    revision.enabled=enabled;
    revision.color=color;
    revision.record();
    if(frame!=null)frame.sync();
  }

  void edited() {
    if(notice.equals(SetupScreen.text("applied")))notice="";
  }

  void apply() {
    applyPending();
    edits.cancelPoll();
    if(!canConfigure()||!targetValid()||!permitted()||sending())return;
    syncFields();
    if(!revision.worldChanged()&&!inheritPending) {
      if(revision.localChanged())saveDevice();
      loadTarget(selectedLink);
      returnTo(ControlTab.OVERVIEW);
      return;
    }
    Component error=FieldControls.validate(draft);
    if(error!=null){notice=error.getString();return;}
    if(!edits.supported()){notice=UiText.text("message.fieldemitters.edit.update_required");return;}
    if(edits.timedOut()){notice=UiText.text("message.fieldemitters.edit.timeout");return;}
    if(edits.submit(snapshot(),revision.clearCounter,inheritPending,false)){
      notice="";
      syncTicks=0;
      returnTo(ControlTab.OVERVIEW);
    } else notice=UiText.text("message.fieldemitters.edit.invalid");
  }

  private void saveDevice() {
    if(revision.localChanged())LocalPreferences.save(revision.base.getCompound("Device"),revision.device);
  }

  private net.minecraft.nbt.CompoundTag snapshot() {
    return SettingsPatch.snapshot(draft,color,enabled);
  }

  private void selectEditScope() {
    selectedTarget=selectedLink<0?null:emitter.links.get(selectedLink).target();
    edits.select(selectedLink<0?emitter.getBlockPos():selectedTarget,selectedLink>=0,snapshot());
    startDraft();
  }

  private void startDraft() {
    guardDirection=null;
    revision=new RuleDraft(draft,color,selectedLink>=0);
    revision.begin(enabled);
    syncFields();
    inheritPending=false;
    textDue=0;
  }

  private void receiveEdit(FieldControls.RemoteData reply) {
    var before=snapshot();
    var result=edits.acknowledge(reply,before);
    if(result.poll() && !result.conflict() && before.equals(result.draft())) {
      if(notice.equals(UiText.text("message.fieldemitters.edit.timeout")))notice="";
      return;
    }
    if(result.refresh()) {
      if(!result.poll()&&!result.conflict())saveDevice();
      var settings=result.draft();
      draft=ControlSettings.load(settings.getCompound("Controls"));
      color=settings.getInt("Color");
      enabled=settings.getBoolean("Enabled");
      startDraft();
    }
    if(result.conflict())
      notice=reply.data().getString("Status").equals("applied") ?
          UiText.text("message.fieldemitters.edit.conflict"):reply.message().getString();
    else if(!result.poll())notice=SetupScreen.text("applied");
    if(minecraft.screen==this)rebuildWidgets();
  }

  public void acknowledge(Component message) {
    notice = message.getString();
  }

  private static String sideName(Direction d) {
    return UiText.direction(d);
  }

  static String travelName(Direction direction) {
    return switch (direction) {
      case NORTH -> UiText.text("screen.fieldemitters.control.south_north");
      case SOUTH -> UiText.text("screen.fieldemitters.control.north_south");
      case EAST -> UiText.text("screen.fieldemitters.control.west_east");
      case WEST -> UiText.text("screen.fieldemitters.control.east_west");
      case UP -> UiText.text("screen.fieldemitters.control.below_above");
      case DOWN -> UiText.text("screen.fieldemitters.control.above_below");
    };
  }

  private static String movementName(Direction d) {
    return d == Direction.UP
        ? UiText.text("screen.fieldemitters.control.upward")
        : d == Direction.DOWN
            ? UiText.text("screen.fieldemitters.control.downward")
            : UiText.text("screen.fieldemitters.control.to", sideName(d));
  }

  private Direction.Axis effectivePlane() {
    return RailGeometry.normal(draft, emitter.getBlockState(), emitter.getBlockState().getValue(RailBlock.FACING));
  }

  private int availablePlanes() {
    int local = RailGeometry.planeMask(emitter.getBlockState());
    return emitter.editScope.contains("RailPlanes") ? local & emitter.editScope.getInt("RailPlanes") : local;
  }

  private String planeName() {
    return switch (effectivePlane()) {
      case X -> UiText.text("screen.fieldemitters.control.wall_facing_east_west");
      case Z -> UiText.text("screen.fieldemitters.control.wall_facing_north_south");
      case Y -> UiText.text("screen.fieldemitters.control.horizontal_floor_ceiling");
    };
  }

  private void cyclePlane() {
    var current = effectivePlane();
    for (var axis : Direction.Axis.values())
      if ((availablePlanes() & (1 << axis.ordinal())) != 0 && axis != current) {
        draft.railNormal = axis.ordinal();
        draft.railCentered = true;
        break;
      }
  }

  private Direction nextFace(Direction from, Direction excluded) {
    var d = Direction.values()[(from.ordinal() + 1) % 6];
    return d == excluded ? Direction.values()[(d.ordinal() + 1) % 6] : d;
  }

  private void colorPresets(String label, int selected, java.util.function.IntConsumer choose) {
    labels.add(new Label(label, left + 12, row));
    int[] colors = {0x00FFFF, 0x00CED1, 0x4169E1, 0x9B59B6, 0xFF69B4, 0xFF4444, 0xFF8C00, 0xFFFFFF};
    String[] names = {
      UiText.text("screen.fieldemitters.control.cyan"),
      UiText.text("screen.fieldemitters.control.aqua"),
      UiText.text("screen.fieldemitters.control.blue"),
      UiText.text("screen.fieldemitters.control.purple"),
      UiText.text("screen.fieldemitters.control.pink"),
      UiText.text("screen.fieldemitters.control.red"),
      UiText.text("screen.fieldemitters.control.orange"),
      UiText.text("screen.fieldemitters.control.white")
    };
    for (int i = 0; i < colors.length; i++) {
      final int value = colors[i];
      var button =
          new FieldButton(
              left + 12 + i * 48,
              row + 9,
              44,
              18,
              Component.literal(names[i]),
              b -> {
                choose.accept(value);
                redraw();
              },
              selected == value,
              value);
      button.active = selectedLink < 0;
      button.setTooltip(
          Tooltip.create(
              Component.literal(
                  selectedLink >= 0
                      ? UiText.text(
                          "screen.fieldemitters.control.select_emitter_defaults_on_links_to_change_colors")
                      : UiText.text(
                          "screen.fieldemitters.control.applies_immediately_keeps_your_other_visual_settings",
                          names[i],
                          label))));
      addRenderableWidget(button);
    }
    row += 28;
  }

  private void button(Control control, String text, Runnable action) {
    boolean spacious = tab == ControlTab.OVERVIEW || tab == ControlTab.SOUNDS;
    small(control, text, left + 12, row, ScreenMetrics.CONTENT_WIDTH,
        spacious ? 20 : ScreenMetrics.BUTTON_HEIGHT, action, false).setting();
    row += spacious ? 23 : ScreenMetrics.ROW_HEIGHT;
  }

  private static boolean sensorSetting(Control control) {
    return control == Control.SIGNAL
        || control == Control.ITEMS
        || control == Control.OUTPUT_SIDE
        || control == Control.PULSE_LENGTH
        || control == Control.RESET_CROSSING;
  }

  private void directionControls(
      EntityFilter shared, EntityFilter f, boolean enclosed, boolean relative) {
    if (enclosed) {
      small(
          Control.DIRECTION_FRAME,
          UiText.text(
              "screen.fieldemitters.control.direction_frame",
              relative
                  ? UiText.text("screen.fieldemitters.control.relative_to_the_enclosure")
                  : UiText.text("screen.fieldemitters.control.world_directions")),
          left + ScreenMetrics.CONTENT_INSET,
          row,
          ScreenMetrics.CONTENT_WIDTH,
          () -> {
            applyPending();
            shared.frame = relative ? DirectionFrame.WORLD : DirectionFrame.RELATIVE;
            if (shared.frame == DirectionFrame.RELATIVE) {
              filterDirection = null;
              Arrays.fill(editSides,null);
            }
            redraw();
          });
      row += ScreenMetrics.COMPACT_ROW_HEIGHT;
    }
    if (relative) {
      crossingControls(f);
      return;
    }
    if (filterDirection != null) {
      worldDirectionControl(
          f, filterDirection, left + ScreenMetrics.CONTENT_INSET, ScreenMetrics.CONTENT_WIDTH);
      return;
    }
    var directions = Direction.values();
    for (int i = 0; i < directions.length; i++)
      worldDirectionControl(
          f,
          directions[i],
          left + ScreenMetrics.CONTENT_INSET + i * ScreenMetrics.DIRECTION_COLUMN_STEP,
          ScreenMetrics.DIRECTION_BUTTON_WIDTH);
  }

  private void worldDirectionControl(EntityFilter f, Direction direction, int x, int width) {
    small(
        Control.MOVEMENT,
        movementName(direction),
        x,
        row,
        width,
        () -> {
          f.directions ^= 1 << direction.ordinal();
          redraw();
        },
        f.direction(direction));
  }

  private void crossingControls(EntityFilter f) {
    var senses = CrossingSense.values();
    for (int i = 0; i < senses.length; i++) {
      final var sense = senses[i];
      small(
          Control.CROSSING,
          UiText.crossing(sense),
          left
              + ScreenMetrics.CONTENT_INSET
              + i * (ScreenMetrics.HALF_CONTENT_WIDTH + ScreenMetrics.COLUMN_GAP),
          row,
          ScreenMetrics.HALF_CONTENT_WIDTH,
          () -> {
            f.crossings = sense.toggle(f.crossings);
            redraw();
          },
          sense.selected(f.crossings));
    }
  }

  private FieldButton small(Control control, String text, int x, int y, int w, Runnable action) {
    return small(control, text, x, y, w, action, false);
  }

  private FieldButton small(
      Control control, String text, int x, int y, int w, Runnable action, boolean selected) {
    return small(control, text, x, y, w, ScreenMetrics.BUTTON_HEIGHT, action, selected);
  }

  private FieldButton small(
      Control control, String text, int x, int y, int w, int h, Runnable action, boolean selected) {
    var button = new FieldButton(x, y, w, h, Component.literal(text), b -> action.run(), selected);
    String extra = ControlHelp.button(control, text, tab);
    String help = extra.equals(text) ? null : text + "\n\n" + extra;
    boolean fieldOnly =
        selectedLink >= 0
            && control != Control.EDITING
            && control != Control.USE_GROUP_RULES
            && control != Control.DIRECTION_GUIDES
            && (tab == ControlTab.OVERVIEW
                || tab == ControlTab.APPEARANCE
                || tab == ControlTab.SOUNDS
                || tab == ControlTab.CONNECTIONS
                || tab == ControlTab.DAMAGE && control == Control.FIZZLE_PARTICLES
                || tab == ControlTab.ACCESS && control == Control.INVENTORY_CHECKPOINT
                || tab == ControlTab.SENSOR && sensorSetting(control));
    boolean inherited =
        !filterEditable
            && (tab.hasFilter())
            && control != Control.RULES_FOR
            && control != Control.RULE_SOURCE
            && control != Control.DIRECTION_FRAME
            && !sensorSetting(control)
            && control != Control.DAMAGE
            && control != Control.HIT_INTERVAL
            && control != Control.FIZZLE_PARTICLES;
    button.active =
        !fieldOnly && !inherited && !(control == Control.RULE_SOURCE && filterDirection == null);
    String tip =
        inherited
            ? UiText.text(
                "screen.fieldemitters.control.this_direction_uses_the_shared_filter_choose_rule")
            : fieldOnly
                ? UiText.text(
                    "screen.fieldemitters.control.this_setting_belongs_to_the_emitter_in_connections")
                : help;
    button.setTooltip(tip == null ? null : Tooltip.create(Component.literal(tip)));
    addRenderableWidget(button);
    if (tutorialPreview) tutorialControls.put(control, button);
    return button;
  }

  private final List<Label> labels = new ArrayList<>();

  private record Label(String text, int x, int y, int width) {
    Label(String text, int x, int y) {
      this(text, x, y, ScreenMetrics.CONTENT_WIDTH);
    }
  }

  private void field(
      Control control,
      String label,
      String value,
      java.util.function.Consumer<String> save,
      int x,
      int y,
      int w) {
    labels.add(new Label(label, x, y, w));
    var box = new FieldEditBox(font, x, y + FIELD_LABEL_HEIGHT, w, 16, Component.literal(label));
    box.setMaxLength(EntityFilter.MAX_TYPE_LENGTH);
    box.setValue(value);
    box.setTooltip(Tooltip.create(Component.literal(ControlHelp.field(control))));
    if (!filterEditable && (tab.hasFilter()) && control != Control.DAMAGE_PER_HIT_HP_2_1_HEART) {
      box.setEditable(false);
      box.setTooltip(
          Tooltip.create(
              Component.literal(
                  UiText.text(
                      "screen.fieldemitters.control.choose_rule_source_custom_to_edit_this_direction"))));
    }
    if (selectedLink >= 0 && tab == ControlTab.APPEARANCE) {
      box.setEditable(false);
      box.setTooltip(
          Tooltip.create(
              Component.literal(
                  UiText.text(
                      "screen.fieldemitters.control.appearance_belongs_to_the_emitter_select_default_rules"))));
    }
    addRenderableWidget(box);
    box.setResponder(
        v -> {
          notice = "";
          save.accept(v.trim());
          edits.cancelPoll();
          textDue = System.currentTimeMillis() + ScreenMetrics.TEXT_DEBOUNCE_MILLIS;
        });
  }

  @Override
  public void rebuildWidgets() {
    labels.clear();
    super.rebuildWidgets();
  }

  private void sample(EntityFilter f, boolean individual) {
    for (var stack : minecraft.player.getInventory().items) {
      if (!stack.is(FieldEmitters.TUNER.get())) continue;
      var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
      if (data == null) continue;
      var t = data.copyTag();
      if (!t.contains("SampleUUID")) continue;
      if (f.mobMode != 0 && !t.getString("SampleType").equals("minecraft:player")) {
        if (individual) {
          f.identity = t.getString("SampleUUID");
          notice =
              UiText.text(
                  "screen.fieldemitters.control.sample_uuid_now_narrows_the_mob_list_selection");
        } else if (f.mobList.contains(t.getString("SampleType"))
            || f.mobList.size() < EntityFilter.MAX_TYPES) {
          f.mobList.add(t.getString("SampleType"));
          notice = UiText.text("screen.fieldemitters.control.sample_type_added_to_mob_list");
        } else notice = UiText.text("screen.fieldemitters.control.mob_list_is_full_64_entries");
        return;
      }
      f.groups = com.zeromods.core.filter.EntityCategories.ALL;
      f.exemptOwner = false;
      f.age = 0;
      f.itemType = "";
      f.entityTag = "";
      f.inverted = false;
      if (individual) {
        f.identity = t.getString("SampleUUID");
        f.entityType = "";
      } else {
        f.entityType = t.getString("SampleType");
        f.identity = "";
      }
      notice = UiText.text("screen.fieldemitters.control.sample_selected");
      return;
    }
    notice = UiText.text("screen.fieldemitters.control.first_sneak_use_a_mob_or_air_for");
  }

  private String fitLabel(Label label) {
    if (font.width(label.text) <= label.width) return label.text;
    String ellipsis = "…";
    return font.plainSubstrByWidth(label.text, Math.max(0, label.width - font.width(ellipsis)))
        + ellipsis;
  }

  private boolean renderOverflowTooltip(GuiGraphics g, List<Label> entries, int mx, int my) {
    for (var label : entries) {
      if (font.width(label.text) > label.width
          && mx >= label.x
          && mx < label.x + label.width
          && my >= label.y
          && my < label.y + font.lineHeight) {
        g.renderTooltip(font, Component.literal(label.text), mx, my);
        return true;
      }
    }
    return false;
  }

  public void render(GuiGraphics g, int mx, int my, float partial) {
    beginFit(g);
    mx = fitMouse(mx);
    my = fitMouse(my);
    frame.draw(g,width,height);
    drawSummary(g);
    if (tab == ControlTab.OVERVIEW) {
      drawDevice(g);
      String status =
          UiText.text(
              "screen.fieldemitters.control." + emitter.operationStatus, emitter.networkDemand);
      if (emitter.isTower() && emitter.enabled) {
        if (!SphereField.fitsHeight(emitter))
          status =
              UiText.text(
                  "screen.fieldemitters.control.outside_world_height_move_tower_or_reduce_radius");
        else if (emitter.powered && !SphereField.formed(emitter))
          status = UiText.text("screen.fieldemitters.control.projecting_field");
      }
      int stateColor = emitter.powered ? 0xFF77E2B6 : 0xFFFFCE8A;
      g.fill(left + 12, top + 45, left + 392, top + 79, 0xFF172C3B);
      g.fill(left + 12, top + 45, left + 15, top + 79, stateColor);
      boolean hasDemand = "not_enough_energy_needs_fe_t".equals(emitter.operationStatus);
      g.drawString(font, font.plainSubstrByWidth(status, 360), left + 23, top + (hasDemand ? 58 : 51), stateColor, false);
      if (!hasDemand) {
        String usage = UiText.text("screen.fieldemitters.control.demand_fe_t", UiText.number(emitter.networkDemand));
        if (!emitter.gaps.isEmpty()) usage += "   /   " + UiText.text("screen.fieldemitters.studio.occupied", emitter.gaps.size());
        g.drawString(font, font.plainSubstrByWidth(usage, 360), left + 23, top + 65, 0xFFBDD7DF, false);
      }
      EmitterEntity detector = emitter;
      if (!tutorialPreview && emitter.isRail()
          && emitter.getLevel().getBlockEntity(emitter.root) instanceof EmitterEntity source)
        detector = source;
      g.drawString(
          font,
          UiText.text(
              "screen.fieldemitters.control.crossings_count",
              (emitter.isRail() ? UiText.text("screen.fieldemitters.control.rail_chain") : ""),
              detector.crossings),
          left + 12,
          overviewTop() + 297,
          0xCAD6E5,
          false);
      g.drawString(
          font,
          font.plainSubstrByWidth(
              UiText.text("screen.fieldemitters.control.last_detected", detector.lastDetection),
              ScreenMetrics.CONTENT_WIDTH),
          left + 12,
          overviewTop() + 311,
          0xCAD6E5,
          false);
    }
    if (tab == ControlTab.CONNECTIONS) {
      int y = row;
      if (emitter.isRail()) {
        g.drawString(
            font,
            UiText.text(
                "screen.fieldemitters.control.connect_redstone_at", emitter.root.toShortString()),
            left + 12,
            y,
            0x77FFBD,
            false);
        y += 14;
      }
      for (var connection : FieldConnection.of(opened)) {
        g.drawString(
            font,
            UiText.text(
                "screen.fieldemitters.control.field_to_blocks",
                connection.endpoint().toShortString(),
                connection.link().length()),
            left + 12,
            y,
            0xCAD6E5,
            false);
        y += 14;
        if (y > top + 192) break;
      }
    }
    for (var l : labels) g.drawString(font, fitLabel(l), l.x, l.y, 0x92A9BE, false);

    if (targetPanel != null) targetPanel.render(g,mx,my);
    super.render(g, mx, my, partial);
    if (targetPanel != null) targetPanel.tooltip(g,mx,my);
    renderOverflowTooltip(g,labels,mx,my);
    endFit(g);
  }

  private final List<Label> summaryHeadings=new ArrayList<>(),summaryValues=new ArrayList<>();
  private List<net.minecraft.util.FormattedCharSequence> summaryHelp=List.of();

  private void summarize() {
    summaryHeadings.clear();
    summaryValues.clear();
    int x=left+406,y=top+46;
    var net=revision.link?emitter.controls:draft;
    String blocking=draft.barrierDirections.overrides().isEmpty()?SetupScreen.groupLabel(draft.barrier):
        SetupScreen.common("custom");
    String[] states={blocking,SetupScreen.common(SetupScreen.MODES[net.sensorMode]),
        draft.damageEnabled?draft.damageAmount+" HP":SetupScreen.common("off"),
        SetupScreen.common(net.sounds?SetupScreen.STYLES[net.soundStyle]:"off"),SetupScreen.common(ControlSettings.PATTERNS.get(net.pattern))};
    var tabs=new ControlTab[]{ControlTab.BLOCKING,ControlTab.SENSOR,ControlTab.DAMAGE,ControlTab.SOUNDS,ControlTab.APPEARANCE};
    for(int i=0;i<states.length;i++) {
      summaryHeadings.add(new Label(font.plainSubstrByWidth(Component.translatable(tabs[i].translationKey()).getString(),150),
          x+6,y+6));
      summaryValues.add(new Label(font.plainSubstrByWidth(states[i],150),x+6,y+19));
      y+=39;
    }
    String hint=tab==ControlTab.FIELD&&(emitter.isTower()||emitter.isRail())?AppearanceScreen.text("shelterHint"):
        tab==ControlTab.ACCESS?SetupScreen.common("badge_access_does_not_grant_management_access"):
        revision.link?SetupScreen.common("editing_one_field_block_detect_damage"):SetupScreen.text("draftHelp");
    if(revision.hasDetails()||!emitter.overrides.isEmpty())hint=SetupScreen.text("details")+" "+hint;
    summaryHelp=font.split(Component.literal(hint),150);
  }

  private void drawSummary(GuiGraphics g) {
    int x=left+406,y=top+46+39*5;
    g.fill(x-5,top+41,left+CONTENT_WIDTH-10,top+380,0xFF152738);
    for(var l:summaryHeadings)g.drawString(font,l.text,l.x,l.y,0xFF8CACC1,false);
    for(var l:summaryValues)g.drawString(font,l.text,l.x,l.y,0xFFE1F7FC,false);
    for(var line:summaryHelp){
      if(y>=top+362)break;
      g.drawString(font,line,x+6,y+6,0xFFA3C6D4,false);
      y+=11;
    }
  }

  public net.minecraft.client.renderer.Rect2i panelArea() {
    return screenRect(left-NAV_WIDTH,top,CONTENT_WIDTH+NAV_WIDTH,PANEL_HEIGHT);
  }
  public net.minecraft.client.renderer.Rect2i targetArea(boolean exclude) {
    if(targetPanel==null)return new net.minecraft.client.renderer.Rect2i(0,0,0,0);
    // The panel starts immediately after the category row.
    int y = targetListTop();
    return screenRect(targetPanel.columnX(exclude),y+20,targetPanel.columnWidth(),com.zeromods.core.client.filter.ExceptionListPanel.HEIGHT-20);
  }
  private int targetListTop() { return targetPanel.top(); }

  @Override
  public java.util.List<com.zeromods.core.client.browser.StackDropTarget> dropTargets(net.minecraft.world.item.ItemStack stack) {
    if (!canAcceptTarget(stack)) return java.util.List.of();
    var targets = new java.util.ArrayList<com.zeromods.core.client.browser.StackDropTarget>();
    for (boolean exclude : new boolean[] {false, true}) {
      // Drag highlights use the same red and green as the lists they drop into.
      int highlight = targetPanel.denies(exclude) ? 0x44D57070 : 0x4470D590;
      targets.add(new com.zeromods.core.client.browser.StackDropTarget(targetArea(exclude), highlight, s -> acceptTarget(s, exclude)));
    }
    return targets;
  }

  @Override
  public net.minecraft.client.renderer.Rect2i browserExclusion() { return panelArea(); }

  @Override
  public boolean showsBrowser() { return targetPanel != null; }
  public boolean canAcceptTarget(net.minecraft.world.item.ItemStack stack) {
    return targetPanel!=null && filterEditable && !emitter.presetLocked && !stack.isEmpty();
  }
  public void acceptTarget(net.minecraft.world.item.ItemStack stack,boolean exclude) {
    if(!canAcceptTarget(stack))return;
    var target=FilterListPanel.fromStack(stack);
    var entries=exclude?targetFilter.excluded:targetFilter.included;
    if(entries.size()>=EntityFilter.MAX_TYPES && !entries.contains(target)){notice=FilterListPanel.text("full");return;}
    var error=FieldTargets.validate(target);if(error!=null){notice=error.getString();return;}
    targetFilter.addTarget(target,exclude);redraw();
  }

  @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
    if(targetPanel!=null && targetPanel.scroll(fitMouse((int)x),fitMouse((int)y),dy))return true;
    return super.mouseScrolled(x,y,dx,dy);
  }


  /** Up to three group names, so a long list cannot run off the summary line. */
  private String cardGroupSummary() {
    var groups = new java.util.ArrayList<>(draft.cards.groups);
    if (groups.isEmpty()) return UiText.text("screen.fieldemitters.cards.no_groups");
    String shown = String.join(", ", groups.subList(0, Math.min(3, groups.size())));
    return groups.size() > 3
        ? shown + UiText.text("screen.fieldemitters.cards.more_groups", groups.size() - 3)
        : shown;
  }
}

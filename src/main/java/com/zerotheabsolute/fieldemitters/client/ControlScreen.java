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

/** Changes are sent immediately; text is validated after a short typing pause. */
public final class ControlScreen extends FittedScreen
    implements com.zeromods.core.client.browser.StackDropScreen {
  private final EmitterEntity emitter;
  private final net.minecraft.world.item.ItemStack device;
  private final net.minecraft.world.item.ItemStack tuner = FieldEmitters.TUNER.get().getDefaultInstance();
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

  AbstractWidget tutorialControl(Control control) {
    if (!tutorialControls.containsKey(control)) {
      detailPage =
          switch (control) {
            case RULES_FOR, RULE_SOURCE, MOVEMENT, CROSSING, DIRECTION_FRAME ->
                DetailPage.DIRECTIONS;
            case OUTPUT_SIDE,
                    PULSE_LENGTH,
                    ITEMS,
                    RESET_CROSSING,
                    HIT_INTERVAL,
                    DAMAGE_PER_HIT_HP_2_1_HEART,
                    FIZZLE_PARTICLES ->
                DetailPage.OUTPUT;
            case EFFECT_COLOR, EFFECT_COLOR_6_DIGIT_HEX, CUSTOM_COLOR_6_DIGIT_HEX_CODE ->
                DetailPage.COLORS;
            default -> detailPage;
          };
      rebuildWidgets();
    }
    return tutorialControls.get(control);
  }

  private String tutorialExample;
  private int tutorialPhase = -1;
  private final Map<DetailPage, AbstractWidget> tutorialNavigation = new EnumMap<>(DetailPage.class);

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
    rebuildWidgets();
  }

  AbstractWidget tutorialMenu(boolean damage) {
    return tutorialNavigation.get(damage ? DetailPage.OUTPUT : DetailPage.DIRECTIONS);
  }

  AbstractWidget tutorialItemAdd() {
    int x = targetPanel.columnX(false), right = x + targetPanel.columnWidth();
    return children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
        .filter(widget -> widget.getMessage().getString().equals("+")
            && widget.getX() >= x && widget.getX() < right).findFirst().orElseThrow();
  }

  float tutorialFilterCenterY() {
    return (top + 44 + targetPanel.top()
        + com.zeromods.core.client.filter.ExceptionListPanel.HEIGHT + ScreenMetrics.ROW_HEIGHT) / 2f;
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
  private boolean enabled, reset = false;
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
  private static final int CONTENT_WIDTH = 404, NAV_WIDTH = 123;
  // Reserve the largest filter layout so navigation never moves or rescales the frame.
  private static final int PANEL_HEIGHT =
      ScreenMetrics.PANEL_HEIGHT + ScreenMetrics.MENU_STEP + ScreenMetrics.COMPACT_ROW_HEIGHT;

  public ControlScreen(EmitterEntity e) {
    super(
        Component.literal(
            UiText.text(
                "screen.fieldemitters.control.field_emitter",
                e.getBlockPos().toShortString(),
                FieldEmitters.version())));
    emitter = e;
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
    tutorialNavigation.clear();
    fit(CONTENT_WIDTH + NAV_WIDTH, PANEL_HEIGHT);
    if (selectedLink >= emitter.links.size()) selectedLink = -1;
    left = (width - CONTENT_WIDTH - NAV_WIDTH) / 2 + NAV_WIDTH;
    top = (height - PANEL_HEIGHT) / 2;
    row = top + 44;
    filterEditable = true;
    for (int i = 0; i < ControlTab.values().length; i++) {
      final int index = i;
      addRenderableWidget(
          new FieldButton(
              left - NAV_WIDTH + 8,
              top + 44 + i * 26 + (i >= 4 ? 6 : 0),
              NAV_WIDTH - 16,
              23,
              Component.translatable(ControlTab.values()[i].translationKey()),
              b -> {
                applyPending();
                tab = ControlTab.values()[index];
                detailPage = DetailPage.MAIN;
                filterDirection = null;
                rebuildWidgets();
                openDefault();
              },
              tab.ordinal() == index).navigation(ControlTab.values()[i]));
    }
    addRenderableWidget(new FieldButton(
        left - NAV_WIDTH + 8, top + PANEL_HEIGHT - 46, NAV_WIDTH - 16, 18,
        com.zerotheabsolute.fieldemitters.client.tutorial.FieldTutorial.text("all"),
        b -> {
          applyPending();
          minecraft.setScreen(new LessonIndex(this));
        }, false));
    addRenderableWidget(
            new FieldButton(
                left - NAV_WIDTH + 8,
                top + PANEL_HEIGHT - 23,
                NAV_WIDTH - 16,
                18,
                com.zerotheabsolute.fieldemitters.client.tutorial.FieldTutorial.text("open"),
                b -> {
                  applyPending();
                  com.zerotheabsolute.fieldemitters.client.tutorial.FieldTutorial.open(
                      this,
                      guideChapter());
                },
                false))
        .setTooltip(
            Tooltip.create(
                com.zerotheabsolute.fieldemitters.client.tutorial.FieldTutorial.text("open_help")));
    if (tab == ControlTab.OVERVIEW) overviewControls();
    if (tab.hasFilter()) filterControls();
    if (tab == ControlTab.APPEARANCE) appearanceControls();
    if (tab == ControlTab.SOUNDS) soundsControls();
    if (tab == ControlTab.CONNECTIONS) connectionsControls();
    if (tab == ControlTab.ACCESS) accessControls();
    addRenderableWidget(
            new FieldButton(
                left + 242,
                top + PANEL_HEIGHT - 23,
                72,
                18,
                Component.literal(UiText.text("screen.fieldemitters.control.fields")),
                b -> {
                  applyPending();
                  RemoteScreen.openManager();
                },
                false))
        .setTooltip(
            Tooltip.create(
                Component.literal(
                    UiText.text(
                        "screen.fieldemitters.control.manage_loaded_emitters_remotely_hold_a_field_tuner"))));
    addRenderableWidget(
            new FieldButton(
                left + 320,
                top + PANEL_HEIGHT - 23,
                72,
                18,
                Component.literal(UiText.text("screen.fieldemitters.control.close")),
                b -> onClose(),
                false))
        .setTooltip(
            Tooltip.create(
                Component.literal(
                    UiText.text(
                        "screen.fieldemitters.control.close_this_menu_valid_changes_have_already_been"))));
  }

  private String guideChapter() {
    if (detailPage == DetailPage.DIRECTIONS) return "directions";
    return switch (tab) {
      case OVERVIEW -> emitter.isTower() ? "towers" : emitter.isRail() ? railChapter() : "setup";
      case BLOCKING -> "blocking";
      case SENSOR -> "sensor";
      case DAMAGE -> "damage";
      case APPEARANCE -> "studio";
      case SOUNDS -> "sounds";
      case CONNECTIONS -> emitter.isTower() ? "towers" : emitter.isRail() ? railChapter() : "networks";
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

  private void drawDevice(GuiGraphics g) {
    int x = left + 12, y = top + 174;
    int accent = 0xFF000000 | color;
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
    g.drawString(font, font.plainSubstrByWidth(UiText.text("message.fieldemitters.tuneritem.field_color", hex), 202),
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

  private void openDefault() {
    if (tutorialPreview) return;
    if (tab == ControlTab.APPEARANCE && selectedLink < 0) {
      minecraft.setScreen(new AppearanceScreen(this, emitter, draft, color));
    } else if (tab.hasFilter() || tab == ControlTab.SOUNDS && selectedLink < 0) {
      openSetup(switch (tab) {
        case SENSOR -> RuleDraft.SENSOR;
        case DAMAGE -> RuleDraft.DAMAGE;
        case SOUNDS -> RuleDraft.SOUND;
        default -> RuleDraft.BLOCK;
      });
    }
  }

  private void openSetup(int page) {
    applyPending();
    if (selectedLink >= emitter.links.size()) {
      notice = SetupScreen.common("field_disconnected_reopen_settings");
      return;
    }
    minecraft.setScreen(new SetupScreen(this, emitter, draft, color, selectedLink, page,
        emitter.isRail() && (availablePlanes() & (1 << Direction.Axis.Y.ordinal())) != 0));
  }

  void returnTo(ControlTab destination) {
    tab = destination;
    detailPage = DetailPage.MAIN;
    filterDirection = null;
    labels.clear();
    minecraft.setScreen(this);
  }

  String acceptSetup(RuleDraft revision, net.minecraft.core.BlockPos target) {
    if (!canConfigure() || selectedLink >= emitter.links.size()
        || !Objects.equals(target, selectedLink < 0 ? null : emitter.links.get(selectedLink).target()))
      return SetupScreen.common("field_disconnected_reopen_settings");
    if (emitter.presetLocked) return SetupScreen.common("locked_preset", emitter.presetId);
    if (!edits.supported()) return UiText.text("message.fieldemitters.edit.update_required");
    if (edits.busy()) return SetupScreen.text("busy");
    if (edits.timedOut()) return UiText.text("message.fieldemitters.edit.timeout");
    try {
      var changes = SettingsPatch.between(revision.base, revision.current());
      var merged = SettingsPatch.apply(snapshot(), changes, true);
      if (merged.conflict()) return UiText.text("message.fieldemitters.edit.conflict");
      var settings = ControlSettings.load(merged.settings().getCompound("Controls"));
      Component error = FieldControls.validate(settings);
      if (error != null) return error.getString();
      draft.copyFrom(settings);
      color = merged.settings().getInt("Color");
      applyChanges();
      return "";
    } catch (IllegalArgumentException ex) {
      return UiText.text("message.fieldemitters.edit.invalid");
    }
  }

  private void chooseLink(int index) {
    applyPending();
    if (edits.busy() || index >= emitter.links.size()) return;
    selectedLink = index;
    if (index >= 0) {
      FieldGuide.source = emitter.getBlockPos();
      FieldGuide.target = emitter.links.get(index).target();
      FieldGuide.until = emitter.getLevel().getGameTime() + 200;
    }
    draft = ControlSettings.load((index < 0 ? emitter.controls :
        emitter.settings(emitter.links.get(index))).save());
    selectEditScope();
    rebuildWidgets();
  }

  private void overviewShortcuts() {
    int y = top + 149;
    addRenderableWidget(new FieldButton(left+12, y, 132, 21, Component.literal(SetupScreen.text("title")),
        b -> openSetup(selectedLink < 0 ? SetupScreen.PRESETS : RuleDraft.BLOCK), true))
        .withTooltip(SetupScreen.text("presetHelp"));
    addRenderableWidget(new FieldButton(left+148, y, 114, 21, Component.literal(SetupScreen.text("mine")),
        b -> openSetup(SetupScreen.LIBRARY), false)).withTooltip(SetupScreen.text("libraryHelp"));
    addRenderableWidget(new FieldButton(left+266, y, 126, 21, Component.literal(SetupScreen.text("map")),
        b -> {
          applyPending();
          minecraft.setScreen(new LinkMap(this, emitter, selectedLink));
        }, false)).active = !emitter.links.isEmpty();
  }

  void inspectLink(net.minecraft.core.BlockPos target) {
    if (edits.busy()) return;
    int index = -1;
    if (target != null) {
      for (int i=0;i<emitter.links.size();i++)
        if (emitter.links.get(i).target().equals(target)) { index=i; break; }
      if (index < 0) { returnTo(ControlTab.OVERVIEW);return; }
    }
    returnTo(ControlTab.CONNECTIONS);
    chooseLink(index);
    openSetup(RuleDraft.BLOCK);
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
    DIRECTIONS,
    OUTPUT,
    COLORS,
    DISPLAY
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
      if (!relative) ruleScopeControls(shared, rules);
      directionControls(shared, filter, emitter.enclosed, relative);
      row += ScreenMetrics.COMPACT_ROW_HEIGHT;
      navigation(pageText("edit_targets"), ruleSummary(), DetailPage.MAIN, pageText("edit_targets_help"));
      return;
    }
    if (detailPage == DetailPage.OUTPUT) {
      detailHeader(pageText(tab == ControlTab.SENSOR ? "output" : "damage"));
      if (tab == ControlTab.SENSOR) sensorOutputControls();
      else damageControls();
      return;
    }
    if (tab == ControlTab.SENSOR) signalControl();
    if (tab == ControlTab.DAMAGE) damageToggle();
    if (filterDirection != null) ruleScopeControls(shared, rules);
    filterTargets(filter);
    row += ScreenMetrics.COLUMN_GAP;
    navigation(pageText("directions"), directionSummary(filter, relative), DetailPage.DIRECTIONS,
        pageText("directions_help"));
    if (targetPanel == null) ageControl(filter);
    if (tab == ControlTab.SENSOR)
      navigation(
          pageText("output"),
          UiText.text("screen.fieldemitters.control.output_side", sideName(draft.outputFace)),
          DetailPage.OUTPUT,
          pageText("output_help"));
    if (tab == ControlTab.DAMAGE)
      navigation(
          pageText("damage"),
          pageText("damage_summary", draft.damageAmount, UiText.seconds(draft.damageInterval)),
          DetailPage.OUTPUT,
          pageText("damage_help"));
  }

  private void signalControl() {
    small(
        Control.SIGNAL,
        UiText.text(
            "screen.fieldemitters.control.signal",
            new String[] {
                  UiText.text("screen.fieldemitters.control.off"),
                  UiText.text("screen.fieldemitters.control.pulse_on_crossing"),
                  UiText.text("screen.fieldemitters.control.on_while_touching")
                }
                [draft.sensorMode]),
        left + 12,
        row,
        ScreenMetrics.CONTENT_WIDTH,
        () -> {
          draft.sensorMode = (draft.sensorMode + 1) % 3;
          redraw();
        });
    row += ScreenMetrics.ROW_HEIGHT;
  }

  private void damageToggle() {
    small(
        Control.DAMAGE,
        UiText.text(
            "screen.fieldemitters.control.damage",
            (draft.damageEnabled
                ? UiText.text("screen.fieldemitters.control.on")
                : UiText.text("screen.fieldemitters.control.off"))),
        left + 12,
        row,
        ScreenMetrics.CONTENT_WIDTH,
        () -> {
          draft.damageEnabled = !draft.damageEnabled;
          redraw();
        });
    row += ScreenMetrics.ROW_HEIGHT;
  }

  private void damageControls() {
    damageToggle();
    small(
        Control.HIT_INTERVAL,
        UiText.text(
            "screen.fieldemitters.control.hit_interval", UiText.seconds(draft.damageInterval)),
        left + 12,
        row,
        ScreenMetrics.CONTENT_WIDTH,
        () -> {
          draft.damageInterval =
              draft.damageInterval >= ScreenMetrics.DAMAGE_INTERVAL_CYCLE_MAX
                  ? ControlSettings.MIN_DAMAGE_INTERVAL
                  : draft.damageInterval + ScreenMetrics.DAMAGE_INTERVAL_STEP;
          redraw();
        });
    row += ScreenMetrics.ROW_HEIGHT;
    field(
        Control.DAMAGE_PER_HIT_HP_2_1_HEART,
        UiText.text("screen.fieldemitters.control.damage_per_hit_hp_2_1_heart"),
        Float.toString(draft.damageAmount),
        v -> {
          try {
            draft.damageAmount = Float.parseFloat(v);
          } catch (NumberFormatException ex) {
            draft.damageAmount = Float.NaN;
          }
        },
        left + 12,
        row,
        185);
    small(
        Control.FIZZLE_PARTICLES,
        UiText.text(
            "screen.fieldemitters.control.fizzle_particles",
            (draft.fizzleEffects
                ? UiText.text("screen.fieldemitters.control.on")
                : UiText.text("screen.fieldemitters.control.off"))),
        left + 207,
        row + 8,
        185,
        () -> {
          draft.fizzleEffects = !draft.fizzleEffects;
          redraw();
        });
    row += 29;
  }

  /** Category toggles in bit order, laid out three to a row. */
  private static final Control[] CATEGORY_CONTROLS = {
    Control.HOSTILE, Control.PASSIVE, Control.PLAYERS, Control.DROPS, Control.NONLIVING,
    Control.PROJECTILES
  };
  private static final String[] CATEGORY_NAMES = {
    "hostile", "passive", "players", "drops", "nonliving", "projectiles"
  };

  private int categoryX(int index) { return left + 12 + index % 3 * 128; }

  private int categoryY(int index) { return row + index / 3 * 23; }

  private void filterTargets(EntityFilter f) {
    if (f.useCategoryLists()) {
      categoryListControls(f);
      return;
    }
    legacyFilterTargets(f);
  }

  private void categoryListControls(EntityFilter f) {
    targetFilter = f;
    for (int i=0;i<CATEGORY_CONTROLS.length;i++) {
      int bit=1<<i;
      var button=small(CATEGORY_CONTROLS[i], ((f.groups&bit)!=0?"✓ ":"○ ")+UiText.text("screen.fieldemitters.control."+CATEGORY_NAMES[i]),
          categoryX(i),categoryY(i),124,()->{f.groups^=bit;redraw();},(f.groups&bit)!=0);
      button.setTooltip(Tooltip.create(Component.literal(button.getMessage().getString() + "\n\n"
          + FilterListPanel.text("category." + CATEGORY_NAMES[i]) + "\n\n" + FilterListPanel.text("category_help"))));
    }
    row += 2 * 23;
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
    var skipOwner=small(Control.SKIP_OWNER,UiText.text("screen.fieldemitters.control.skip_owner",UiText.text("screen.fieldemitters.control."+(f.exemptOwner?"yes":"no"))),
        left+140,row,124,()->{f.exemptOwner=!f.exemptOwner;redraw();});
    // The list editor has no Allow selected or inverted mode for these explanations to refer to.
    if (tab == ControlTab.BLOCKING || tab == ControlTab.DAMAGE)
      skipOwner.setTooltip(Tooltip.create(Component.literal(skipOwner.getMessage().getString() + "\n\n"
          + FilterListPanel.text("skip_owner." + (tab == ControlTab.BLOCKING ? "blocking" : "damage")))));
    small(Control.ADVANCED_FILTERS,UiText.text("screen.fieldemitters.pages.entity_details"),left+268,row,124,()-> {
      applyPending();minecraft.setScreen(new EntityMatchScreen(this,f,this::applyChanges,null));
    }).setTooltip(Tooltip.create(Component.literal(FilterListPanel.text("details_help"))));
    row += 23;
  }

  private void legacyFilterTargets(EntityFilter f) {
    for (int i = 0; i < CATEGORY_CONTROLS.length; i++) {
      final int bit = 1 << i;
      var category =
          small(
              CATEGORY_CONTROLS[i],
              ((f.groups & bit) != 0 ? "✓ " : "○ ")
                  + UiText.text("screen.fieldemitters.control." + CATEGORY_NAMES[i]),
              categoryX(i),
              categoryY(i),
              124,
              () -> {
                f.groups ^= bit;
                redraw();
              },
              (f.groups & bit) != 0);
      if (i < 2 && f.mobMode != 0 || i == 2 && f.playerMode != 0 || i == 3 && f.itemMode != 0)
        category.active = false;
    }
    row += 23 + ScreenMetrics.ROW_HEIGHT;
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
    small(
        Control.SKIP_OWNER,
        UiText.text(
            "screen.fieldemitters.control.skip_owner",
            (f.exemptOwner
                ? UiText.text("screen.fieldemitters.control.yes")
                : UiText.text("screen.fieldemitters.control.no"))),
        left + 205,
        row,
        ScreenMetrics.HALF_CONTENT_WIDTH,
        () -> {
          f.exemptOwner = !f.exemptOwner;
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

  private void sensorOutputControls() {
    signalControl();
    small(
        Control.OUTPUT_SIDE,
        UiText.text("screen.fieldemitters.control.output_side", sideName(draft.outputFace)),
        left + 12,
        row,
        185,
        () -> {
          draft.outputFace = nextFace(draft.outputFace, draft.inputFace);
          redraw();
        });
    if (draft.sensorMode == 1)
      small(
          Control.PULSE_LENGTH,
          UiText.text(
              "screen.fieldemitters.control.pulse_length", UiText.seconds(draft.pulseTicks)),
          left + 207,
          row,
          185,
          () -> {
            draft.pulseTicks = draft.pulseTicks >= 20 ? 2 : draft.pulseTicks + 2;
            redraw();
          });
    row += ScreenMetrics.COMPACT_ROW_HEIGHT;
    small(
        Control.ITEMS,
        UiText.text(
            "screen.fieldemitters.control.items",
            (draft.countItems
                ? UiText.text("screen.fieldemitters.control.count_each_item")
                : UiText.text("screen.fieldemitters.control.count_each_stack"))),
        left + 12,
        row,
        ScreenMetrics.CONTENT_WIDTH,
        () -> {
          draft.countItems = !draft.countItems;
          redraw();
        });
    row += ScreenMetrics.ROW_HEIGHT;

    button(
        Control.RESET_CROSSING,
        UiText.text("screen.fieldemitters.control.reset_crossing_count_now"),
        () -> {
          reset = true;
          applyChanges();
        });
  }

  private String ruleSummary() {
    return UiText.text(
        "screen.fieldemitters.control.rules_for",
        filterDirection == null
            ? UiText.text("screen.fieldemitters.control.all_directions")
            : travelName(filterDirection));
  }

  private String directionSummary(EntityFilter filter, boolean relative) {
    if (relative) {
      var selected =
          Arrays.stream(CrossingSense.values())
              .filter(sense -> sense.selected(filter.crossings))
              .map(UiText::crossing)
              .toList();
      return selected.isEmpty()
          ? UiText.text("message.fieldemitters.detection.none")
          : String.join(" / ", selected);
    }
    long directions = Arrays.stream(Direction.values()).filter(filter::direction).count();
    return pageText("direction_summary", directions, filterRules().overrides().size());
  }

  private static String pageText(String key, Object... args) {
    return UiText.text("screen.fieldemitters.pages." + key, args);
  }

  private void navigation(String title, String summary, DetailPage destination, String help) {
    var button =
        new FieldButton(
                left + ScreenMetrics.CONTENT_INSET,
                row,
                ScreenMetrics.CONTENT_WIDTH,
                ScreenMetrics.MENU_HEIGHT,
                Component.literal(title),
                b -> {
                  applyPending();
                  detailPage = destination;
                  rebuildWidgets();
                },
                false)
            .detail(summary);
    button.setTooltip(Tooltip.create(Component.literal(help)));
    if (tutorialPreview) tutorialNavigation.put(destination, button);
    addRenderableWidget(button);
    row += ScreenMetrics.MENU_STEP;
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
              applyPending();
              detailPage = DetailPage.MAIN;
              rebuildWidgets();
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

  private void appearanceControls() {
    if (detailPage == DetailPage.COLORS) {
      detailHeader(pageText("colors"));
      colorControls();
      return;
    }
    if (detailPage == DetailPage.DISPLAY) {
      detailHeader(pageText("display"));
      displayControls();
      return;
    }
    var previewButton = addRenderableWidget(new FieldButton(left+12,row,ScreenMetrics.CONTENT_WIDTH,
        ScreenMetrics.MENU_HEIGHT, Component.literal(AppearanceScreen.text("title")), b -> {
          applyPending();
          minecraft.setScreen(new AppearanceScreen(this,emitter,draft,color));
        }, false).detail(AppearanceScreen.text("help")));
    previewButton.active=selectedLink<0;
    row+=ScreenMetrics.MENU_STEP;
    colorPresets(
        UiText.text("screen.fieldemitters.control.field_color_presets"), color, c -> color = c);
    row += ScreenMetrics.COLUMN_GAP;
    button(
        Control.PATTERN,
        patternLabel(),
        () -> {
          draft.pattern = (draft.pattern + 1) % ControlSettings.PATTERNS.size();
          redraw();
        });
    if (emitter.isTower())
      button(
          Control.PROJECTION,
          UiText.text(
              "screen.fieldemitters.control.projection", UiText.formation(draft.projection)),
          () -> {
            draft.projection = draft.projection.next();
            redraw();
          });
    else
      button(
          Control.FORMATION,
          UiText.text("screen.fieldemitters.control.formation", UiText.formation(draft.formation)),
          () -> {
            draft.formation =
                (draft.formation + 1) % com.zeromods.core.animation.PlanarProjection.PRESET_COUNT;
            redraw();
          });
    row += ScreenMetrics.COLUMN_GAP;
    navigation(
        pageText("colors"),
        UiText.text(
            "screen.fieldemitters.control.effect_color",
            UiText.text(
                "screen.fieldemitters.control."
                    + (draft.customAccent ? "custom_accent" : "matches_field"))),
        DetailPage.COLORS,
        pageText("colors_help"));
    navigation(
        pageText("display"),
        UiText.text(
            "screen.fieldemitters.control.show_forcefield",
            UiText.text(
                "screen.fieldemitters.control." + (draft.visible ? "yes" : "no_still_works"))),
        DetailPage.DISPLAY,
        pageText("display_help"));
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
    row += 29;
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
      row += 29;
    }
    button(
        Control.PRESET_PURPLE_FIELD_MAGENTA_EFFECTS,
        UiText.text("screen.fieldemitters.control.preset_purple_field_magenta_effects"),
        () -> {
          color = 0x9933FF;
          draft.particleColor = 0xFF33CC;
          draft.customAccent = true;
          draft.pattern = 2;
          redraw();
        });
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
        Control.ANIMATE_FIELD_PATTERN,
        UiText.text(
            "screen.fieldemitters.control.animate_field_pattern",
            (draft.animation
                ? UiText.text("screen.fieldemitters.control.yes")
                : UiText.text("screen.fieldemitters.control.no"))),
        () -> {
          draft.animation = !draft.animation;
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
          FieldConfig.SHOW_GUIDES.set(showGuides);
          FieldConfig.SHOW_GUIDES.save();
          rebuildWidgets();
        });
  }

  private void soundsControls() {
    button(
        Control.ALL_FIELD_SOUNDS,
        UiText.text(
            "screen.fieldemitters.control.all_field_sounds",
            (draft.sounds
                ? UiText.text("screen.fieldemitters.control.on")
                : UiText.text("screen.fieldemitters.control.off"))),
        () -> {
          draft.sounds = !draft.sounds;
          redraw();
        });
    row += ScreenMetrics.COLUMN_GAP;
    button(
        Control.POWER_ON_OFF_SOUNDS,
        UiText.text(
            "screen.fieldemitters.control.power_on_off_sounds",
            (draft.powerSounds
                ? UiText.text("screen.fieldemitters.control.on")
                : UiText.text("screen.fieldemitters.control.off"))),
        () -> {
          draft.powerSounds = !draft.powerSounds;
          redraw();
        });
    button(
        Control.IMPACT_SOUNDS,
        UiText.text(
            "screen.fieldemitters.control.impact_sounds",
            (draft.impactSounds
                ? UiText.text("screen.fieldemitters.control.on")
                : UiText.text("screen.fieldemitters.control.off"))),
        () -> {
          draft.impactSounds = !draft.impactSounds;
          redraw();
        });
    button(
        Control.DAMAGE_SOUNDS,
        UiText.text(
            "screen.fieldemitters.control.damage_sounds",
            (draft.damageSounds
                ? UiText.text("screen.fieldemitters.control.on")
                : UiText.text("screen.fieldemitters.control.off"))),
        () -> {
          draft.damageSounds = !draft.damageSounds;
          redraw();
        });
    button(
        Control.SOUND_PALETTE,
        UiText.text(
            "screen.fieldemitters.control.sound_palette",
            new String[] {
                  UiText.text("screen.fieldemitters.control.soft_sizzle"),
                  UiText.text("screen.fieldemitters.control.crystal"),
                  UiText.text("screen.fieldemitters.control.electric"),
                  UiText.text("screen.fieldemitters.control.conduit")
                }
                [draft.soundStyle]),
        () -> {
          draft.soundStyle = (draft.soundStyle + 1) % FieldSounds.PALETTES;
          redraw();
        });
  }

  private void connectionsControls() {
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
      button(
          Control.RADIUS,
          UiText.text("screen.fieldemitters.control.radius_blocks", draft.sphereRadius),
          () -> {
            draft.sphereRadius =
                draft.sphereRadius >= SphereField.MAX_RADIUS
                    ? SphereField.MIN_RADIUS
                    : draft.sphereRadius + 2;
            redraw();
          });
    }
    button(
        Control.EDITING,
        UiText.text(
            "screen.fieldemitters.control.editing",
            (selectedLink < 0
                ? UiText.text("screen.fieldemitters.control.default_rules_for_this_emitter")
                : UiText.text(
                    "screen.fieldemitters.control.only_the_field_to",
                    emitter.links.get(selectedLink).target().toShortString()))),
        () -> {
          chooseLink(selectedLink + 1 >= emitter.links.size() ? -1 : selectedLink + 1);
        });
    if (selectedLink >= 0
        && emitter.overrides.containsKey(emitter.links.get(selectedLink).target()))
      button(
          Control.USE_GROUP_RULES,
          UiText.text("screen.fieldemitters.control.use_group_rules"),
          () -> {
            if (!canConfigure() || edits.busy()) return;
            inheritPending = true;
            applyChanges();
          });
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
    if (emitter.isRail()
        && (availablePlanes() & (1 << Direction.Axis.Y.ordinal())) != 0)
      button(
          Control.BRIDGE_PRESET,
          UiText.text("screen.fieldemitters.control.bridge_preset_safe_walking_from_above"),
          () -> {
            draft.railNormal = Direction.Axis.Y.ordinal();
            draft.railCentered = false;
            draft.barrier = new EntityFilter();
            draft.barrier.groups = com.zeromods.core.filter.EntityCategories.ALL;
            draft.barrier.exemptOwner = false;
            draft.barrier.directions = 1 << Direction.DOWN.ordinal();
            for (var direction : Direction.values()) draft.barrierDirections.inherit(direction);
            draft.damageEnabled = false;
            redraw();
          });
    row += 8;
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
    if (tutorialPreview) return;
    if (!canConfigure()) {
      textDue = 0;
      minecraft.setScreen(null);
      return;
    }
    if (edits.timedOut()) {
      reset = false;
      inheritPending = false;
      notice = UiText.text("message.fieldemitters.edit.timeout");
    }
    if (textDue != 0 && System.currentTimeMillis() >= textDue) applyPending();
    if (++syncTicks >= SYNC_INTERVAL_TICKS && textDue == 0 && !edits.busy()) {
      syncTicks = 0;
      edits.submit(snapshot(), false, false, true);
    }
  }

  private void applyPending() {
    if (textDue != 0) {
      applyChanges();
    }
  }

  @Override
  public void onClose() {
    applyPending();
    super.onClose();
  }

  boolean canConfigure() {
    return minecraft.player != null
        && !emitter.isRemoved()
        && FieldControls.editable(emitter, minecraft.player);
  }

  private void applyChanges() {
    if (tutorialPreview) return;
    textDue = 0;
    if (!canConfigure()) return;
    Component error = FieldControls.validate(draft);
    if (error != null) {
      notice = error.getString();
      return;
    }
    if (selectedLink >= emitter.links.size()) {
      notice = UiText.text("screen.fieldemitters.control.field_disconnected_reopen_settings");
      return;
    }
    if (!edits.supported()) {
      notice = UiText.text("message.fieldemitters.edit.update_required");
      return;
    }
    if (edits.submit(snapshot(), reset, inheritPending, false)) {
      reset = false;
      inheritPending = false;
      notice = "";
    }
  }

  private net.minecraft.nbt.CompoundTag snapshot() {
    return SettingsPatch.snapshot(draft, color, enabled);
  }

  private void selectEditScope() {
    var target =
        selectedLink < 0 ? emitter.getBlockPos() : emitter.links.get(selectedLink).target();
    edits.select(target, selectedLink >= 0, snapshot());
  }

  private void receiveEdit(FieldControls.RemoteData reply) {
    var before = snapshot();
    var result = edits.acknowledge(reply, before);
    if (reply.data().getString("Status").equals("scope_changed") || !result.refresh()) {
      reset = false;
      inheritPending = false;
    }
    if (result.refresh()) {
      var settings = result.draft();
      draft.copyFrom(ControlSettings.load(settings.getCompound("Controls")));
      color = settings.getInt("Color");
      enabled = settings.getBoolean("Enabled");
    }
    if (result.conflict())
      notice =
          reply.data().getString("Status").equals("applied")
              ? UiText.text("message.fieldemitters.edit.conflict")
              : reply.message().getString();
    else if (!result.poll()) notice = "";
    if (minecraft.screen == this
        && (result.conflict() || !before.equals(snapshot()) && !(getFocused() instanceof EditBox)))
      rebuildWidgets();
    if (!result.conflict() && textDue == 0) applyChanges();
  }

  public void acknowledge(Component message) {
    notice = message.getString();
  }

  private static String sideName(Direction d) {
    return UiText.direction(d);
  }

  private static String travelName(Direction direction) {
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

  /**
   * The direction selection for the filter on screen. World directions are always available. The
   * relative pair is offered only where the group's posts enclose an area, because a rule that
   * names an inside has nothing to refer to without one.
   */
  /** Chooses whether the filter below is the shared rule or one written for a single direction. */
  private void ruleScopeControls(
      EntityFilter shared,
      com.zeromods.core.filter.DirectionalRules<Direction, EntityFilter> rules) {
    small(
        Control.RULES_FOR,
        UiText.text(
            "screen.fieldemitters.control.rules_for",
            (filterDirection == null
                ? UiText.text("screen.fieldemitters.control.all_directions")
                : travelName(filterDirection))),
        left + 12,
        row,
        220,
        () -> {
          applyPending();
          filterDirection =
              filterDirection == null
                  ? Direction.DOWN
                  : filterDirection == Direction.EAST
                      ? null
                      : Direction.values()[filterDirection.ordinal() + 1];
          rebuildWidgets();
        });
    small(
        Control.RULE_SOURCE,
        UiText.text(
            "screen.fieldemitters.control.rule_source",
            (filterDirection == null
                ? UiText.text("screen.fieldemitters.control.shared")
                : rules.has(filterDirection)
                    ? UiText.text("screen.fieldemitters.control.custom")
                    : UiText.text("screen.fieldemitters.control.shared"))),
        left + 237,
        row,
        155,
        () -> {
          if (filterDirection == null) return;
          applyPending();
          if (rules.has(filterDirection)) rules.inherit(filterDirection);
          else rules.set(filterDirection, EntityFilter.load(shared.save()));
          redraw();
        });
    row += ScreenMetrics.ROW_HEIGHT;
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
            if (shared.frame == DirectionFrame.RELATIVE) filterDirection = null;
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
    var box = new FieldEditBox(font, x, y + 9, w, 16, Component.literal(label));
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
    g.fill(0, 0, width, height, 0xB0101723);
    g.fill(left - NAV_WIDTH, top, left + CONTENT_WIDTH, top + PANEL_HEIGHT, 0xFF111D2C);
    g.fill(left - NAV_WIDTH + 4, top + 40, left - 4, top + PANEL_HEIGHT - 28, 0xFF0E1926);
    g.fill(left + 1, top + 2, left + 403, top + 20, 0xFF1B2D3E);
    g.fill(left + 8, top + 40, left + 396, top + PANEL_HEIGHT - 28, 0xFF0E1926);
    g.fill(left + 8, top + PANEL_HEIGHT - 26, left + 396, top + PANEL_HEIGHT - 25, 0xFF354D63);
    g.fill(left - NAV_WIDTH, top, left + 404, top + 2, 0xFF000000 | color);
    g.fill(left - NAV_WIDTH + 14, top + 149, left - 14, top + 150, 0xFF253D50);
    g.renderItem(tuner, left - NAV_WIDTH + 12, top + 13);
    String scope =
        tab == ControlTab.ACCESS
            ? UiText.text(
                "screen.fieldemitters.control.badge_access_does_not_grant_management_access")
            : selectedLink >= 0
                ? UiText.text(
                    "screen.fieldemitters.control.this_connection_only",
                    emitter.links.get(selectedLink).target().toShortString())
                : UiText.text(
                    "screen.fieldemitters.control.changes_affect_your_connected_emitters");
    if (emitter.presetLocked)
      scope = UiText.text("screen.fieldemitters.control.locked_preset", emitter.presetId);
    var headings =
        List.of(
            new Label(
                UiText.text("screen.fieldemitters.control.controls"),
                left - NAV_WIDTH + 34,
                top + 17,
                NAV_WIDTH - 39),
            new Label(
                selectedLink < 0
                    ? device.getHoverName().getString() + "   /   "
                        + Component.translatable(tab.translationKey()).getString()
                        + "   ·   " + emitter.getBlockPos().toShortString()
                    : UiText.text(
                        "screen.fieldemitters.control.editing_one_field_block_detect_damage"),
                left + ScreenMetrics.CONTENT_INSET,
                top + 7,
                ScreenMetrics.CONTENT_WIDTH),
            new Label(
                scope, left + ScreenMetrics.CONTENT_INSET, top + 26, ScreenMetrics.CONTENT_WIDTH));
    for (var heading : headings)
      g.drawString(
          font,
          fitLabel(heading),
          heading.x,
          heading.y,
          heading.y == top + 7 ? 0xDBF8FF : 0x92A9BE,
          false);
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
          top + 297,
          0xCAD6E5,
          false);
      g.drawString(
          font,
          font.plainSubstrByWidth(
              UiText.text("screen.fieldemitters.control.last_detected", detector.lastDetection),
              ScreenMetrics.CONTENT_WIDTH),
          left + 12,
          top + 311,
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
      for (var link : emitter.links) {
        g.drawString(
            font,
            UiText.text(
                "screen.fieldemitters.control.field_to_blocks",
                link.target().toShortString(),
                link.length()),
            left + 12,
            y,
            0xCAD6E5,
            false);
        y += 14;
        if (y > top + 192) break;
      }
    }
    for (var l : labels) g.drawString(font, fitLabel(l), l.x, l.y, 0x92A9BE, false);

    var footer = new Label(notice, left + 12, top + PANEL_HEIGHT - 18, 218);
    g.drawString(font, fitLabel(footer), footer.x, footer.y, 0x92A9BE, false);
    if (targetPanel != null) targetPanel.render(g,mx,my);
    super.render(g, mx, my, partial);
    if (targetPanel != null) targetPanel.tooltip(g,mx,my);
    if (!renderOverflowTooltip(g, labels, mx, my)
        && !renderOverflowTooltip(g, headings, mx, my))
      renderOverflowTooltip(g, List.of(footer), mx, my);
    endFit(g);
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

package com.zerotheabsolute.fieldemitters.client.tutorial;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import com.zerotheabsolute.fieldemitters.*;
import com.zerotheabsolute.fieldemitters.client.FieldRenderer;
import com.zeromods.core.animation.PlanarProjection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Read-only dioramas share the placed models and the gameplay field renderer. */
final class FieldTutorialScenes {
  private static final int WIDTH = 480, HEIGHT = 180;
  private static final int SPAN = 8;
  private static final float WALL_SCALE = 22, DOME_SCALE = 9;
  private static final float TICKS_PER_SECOND = 20;
  private static final int SETTLED_TICKS = 100;
  private static final double DEMONSTRATION_DELAY_SECONDS = .75;
  private static final float DEMONSTRATION_SPEED = 1.6f;
  private static final double RESULT_HOLD_SECONDS = .75;
  private static final float WALK_START_SECONDS = 1, WALK_DURATION_SECONDS = 4;
  private static final float DAMAGE_END_SECONDS = 5.5f;
  private static final float SHUTDOWN_START_SECONDS = 3;
  private static final FieldRenderer FIELDS = new FieldRenderer(null);
  private final com.zerotheabsolute.fieldemitters.client.TutorialTunerPreview tuner =
      new com.zerotheabsolute.fieldemitters.client.TutorialTunerPreview();
  private final com.zerotheabsolute.fieldemitters.client.QuickLesson quick =
      new com.zerotheabsolute.fieldemitters.client.QuickLesson();
  private final com.zerotheabsolute.fieldemitters.client.MaterialLesson materials =
      new com.zerotheabsolute.fieldemitters.client.MaterialLesson();
  private ClientLevel sceneLevel;
  private final ItemStack threeTnt = new ItemStack(Items.TNT, 3);
  private final ItemStack sixBread = new ItemStack(Items.BREAD, 6);
  private final ItemStack cobblestone = new ItemStack(Items.COBBLESTONE, 64);
  private LivingEntity zombie, secondZombie, sheep, visitor, baby;

  FieldTutorialScenes() {}

  private static final String[] SOUND_STEPS = {"sound-master", "sound-power", "sound-impact", "sound-style"};

  private static boolean placing(String chapter, int step) {
    return step == 0 && (chapter.equals("setup") || chapter.equals("rails") || chapter.equals("towers"))
        || chapter.equals("corners") && step == 1;
  }

  private static float speed(String chapter, int step) {
    return switch (chapter) {
      case "blocking", "age", "directions", "damage", "sensor", "items", "checkpoint", "cards" -> 1;
      default -> placing(chapter, step) ? 1 : DEMONSTRATION_SPEED;
    };
  }

  private static float secondDelay(String chapter, int step) {
    if (chapter.equals("age")) return step == 3 ? 2.65f : 1.35f;
    return switch (step) {
      case 0 -> 2.65f;
      case 2 -> 1.05f;
      default -> 0;
    };
  }

  static double minimumSeconds(String chapter, int step) {
    if (chapter.equals("sounds"))
      return com.zerotheabsolute.fieldemitters.client.TutorialTunerPreview.minimumSeconds(SOUND_STEPS[step]);
    if (chapter.equals("studio") && step == 1) return 16;
    if (chapter.equals("age") || chapter.equals("sensor"))
      return DEMONSTRATION_DELAY_SECONDS + WALK_START_SECONDS + WALK_DURATION_SECONDS
          + secondDelay(chapter, step) + 1.25;
    if (chapter.equals("quick") || chapter.equals("studio") || chapter.equals("response")) return 6;
    double animation = switch (chapter) {
      case "blocking", "directions", "items", "cards", "checkpoint" -> WALK_START_SECONDS + WALK_DURATION_SECONDS;
      case "damage" -> DAMAGE_END_SECONDS;
      case "corners" -> step == 1 ? HardwareAssembly.duration("corner-field-rail") / TICKS_PER_SECOND : 0;
      case "rails" -> step == 0 ? HardwareAssembly.duration("field-rail") / TICKS_PER_SECOND
          : step == 2 ? WALK_START_SECONDS + WALK_DURATION_SECONDS : 0;
      case "formations" -> PlanarProjection.DURATION_TICKS / TICKS_PER_SECOND;
      case "setup" -> step == 0 ? HardwareAssembly.duration("field-emitter") / TICKS_PER_SECOND
          : step == 1 ? PlanarProjection.DURATION_TICKS / TICKS_PER_SECOND : 0;
      case "terrain" -> step == 1 ? PlanarProjection.DURATION_TICKS / TICKS_PER_SECOND : 0;
      case "towers" -> step == 0 ? HardwareAssembly.duration("dome-emitter") / TICKS_PER_SECOND
          : step == 1 ? SphereField.FORMATION_TICKS / TICKS_PER_SECOND : 0;
      case "trouble" -> step == 3 ? SHUTDOWN_START_SECONDS + FieldShutdown.DURATION_TICKS / TICKS_PER_SECOND : 0;
      default -> 0;
    };
    return animation == 0 ? 0 : DEMONSTRATION_DELAY_SECONDS + animation / speed(chapter, step) + RESULT_HOLD_SECONDS;
  }

  void render(GuiGraphics graphics, String chapter, int step, double seconds, boolean controls) {
    var mc = Minecraft.getInstance();
    if (mc.level == null) return;
    if (chapter.equals("quick")) {
      quick.draw(graphics,step,seconds);
      return;
    }
    if (controls || chapter.equals("sounds")) {
      tuner.render(graphics, controls ? chapter : SOUND_STEPS[step], seconds);
      return;
    }
    if (chapter.equals("studio") || chapter.equals("response")) {
      materials.render(graphics,chapter.equals("response"),step,seconds);
      return;
    }
    actors(mc.level);
    visitor.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    visitor.hurtTime = zombie.hurtTime = sheep.hurtTime = baby.hurtTime = 0;
    boolean placing = placing(chapter, step);
    float local = (float) Math.max(0, seconds - DEMONSTRATION_DELAY_SECONDS) * speed(chapter, step);
    float ticks = local * TICKS_PER_SECOND;
    boolean dome = chapter.equals("towers");
    boolean corner = chapter.equals("corners");
    boolean perimeter = chapter.equals("networks") || chapter.equals("automation") || chapter.equals("directions") && step == 3;
    boolean bridge = chapter.equals("rails") && step != 3;
    boolean active = (!corner || step == 3) && !placing
        && !(chapter.equals("rails") && step < 2)
        && !(chapter.equals("setup") && step == 0)
        && !(chapter.equals("trouble") && step == 0)
        && !(chapter.equals("terrain") && (step == 0 || step == 3));
    boolean shutdown = chapter.equals("trouble") && step == 3 && local >= SHUTDOWN_START_SECONDS;
    graphics.fill(0, 0, WIDTH, HEIGHT, 0xFF0B1D2B);
    graphics.flush();
    var pose = graphics.pose();
    pose.pushPose();
    try {
      // All three axes use the same world scale, including the depth axis inherited from the GUI.
      boolean closeUp = corner && step < 2;
      boolean access = chapter.equals("checkpoint") || chapter.equals("cards");
      pose.translate(access ? 151 : WIDTH / 2.0, corner ? 94 : dome ? (step == 3 ? 89 : 88) : perimeter ? 128 : bridge ? 90 : 124, 250);
      float scale = corner ? (closeUp ? 54 : 22)
          : dome ? (step == 0 ? 15 : DOME_SCALE) : perimeter ? 24 : chapter.equals("terrain") ? 20 : WALL_SCALE;
      pose.scale(scale, -scale, scale);
      pose.mulPose(Axis.XP.rotationDegrees(corner ? 28 : perimeter ? 12 : 18));
      pose.mulPose(Axis.YP.rotationDegrees(corner ? -36 : -24));
      if (corner) pose.translate(closeUp ? -.15 : -2.5, -.25, closeUp ? -.15 : -2.5);
      else pose.translate(dome ? -.5 : -(SPAN + 1) / 2.0, dome && step == 0 ? -3.4 : 0, perimeter ? 1 : -.5);
      Lighting.setupFor3DItems();
      var fields = new ArrayList<EmitterEntity>();
      if (corner) {
        corners(graphics, fields, step, active);
      } else if (dome) {
        if (step == 0) platform(graphics, -2, 2, -2, 2);
        else if (step == 3) platform(graphics, -1, 1, -1, 1);
        else domeTerrain(graphics, step == 2);
        var tower = emitter(BlockPos.ZERO, FieldEmitters.TOWER.get().defaultBlockState(), active);
        tower.controls.sphereRadius = SphereField.MIN_RADIUS;
        tower.controls.dome = step != 3;
        tower.transition = 0;
        tower.controls.visible = step > 0;
        fields.add(tower);
      } else if (chapter.equals("rails")) {
        rails(graphics, fields, bridge, step, active, local);
      } else {
        if (chapter.equals("terrain")) terrain(graphics, active);
        else if (perimeter) platform(graphics, -1, SPAN + 1, -4, 1);
        else platform(graphics, -1, SPAN + 1, -3, 3);
        var left = emitter(BlockPos.ZERO, FieldEmitters.EMITTER.get().defaultBlockState(), active);
        var right = emitter(new BlockPos(SPAN, 0, 0), FieldEmitters.EMITTER.get().defaultBlockState(), active);
        int[] ground = new int[SPAN + 1];
        if (chapter.equals("terrain")) for (int x = 2; x < SPAN - 1; x++) ground[x] = -1;
        left.links = List.of(new EmitterEntity.Link(right.getBlockPos(), 1, 0, ground));
        if (chapter.equals("appearance") || chapter.equals("formations")) {
          int[] palette = {0x52E5FF, 0x9365FF, 0xFF65C8, 0x54E5A5};
          left.color = right.color = palette[step];
          left.controls.pattern = step;
          left.controls.formation = chapter.equals("formations") ? step + 4 : 0;
          if (chapter.equals("formations")) left.controls.pattern = 0;
        }
        left.powered = right.powered = active && !shutdown;
        left.transition = right.transition = shutdown ? (long) (SHUTDOWN_START_SECONDS * TICKS_PER_SECOND) : 0;
        fields.add(left);
        fields.add(right);
        details(graphics, chapter, step, local, left, fields);
      }
      // Flush opaque geometry first, so translucent fields depth-test against the actual models.
      graphics.flush();
      boolean forming = chapter.equals("setup") && step == 1 || dome && step == 1
          || chapter.equals("formations") || chapter.equals("terrain") && step == 1 || chapter.equals("trouble");
      float clock = ticks + (forming ? 0 : SETTLED_TICKS);
      float previewClock = placing ? ticks : active ? clock : 200;
      for (var emitter : fields) {
        emitter.network = fields;
        if (placing) emitter.placedAt = 0;
        pose.pushPose();
        try {
          var pos = emitter.getBlockPos();
          pose.translate(pos.getX(), pos.getY(), pos.getZ());
          FIELDS.renderPreviewHardware(emitter, previewClock, pose, graphics.bufferSource());
        } finally { pose.popPose(); }
      }
      graphics.flush();
      for (var emitter : fields) {
        if (!forming && !emitter.impactWaves.isEmpty()) {
          var waves = new ArrayList<FieldImpacts.Wave>();
          for (var wave : emitter.impactWaves)
            waves.add(new FieldImpacts.Wave(wave.position(), wave.time() + SETTLED_TICKS));
          emitter.impactWaves.clear();
          emitter.impactWaves.addAll(waves);
        }
        pose.pushPose();
        try {
          var pos = emitter.getBlockPos();
          pose.translate(pos.getX(), pos.getY(), pos.getZ());
          FIELDS.renderPreview(emitter, previewClock, pose, graphics.bufferSource());
        } finally { pose.popPose(); }
      }
      graphics.flush();
    } finally {
      graphics.flush();
      pose.popPose();
      Lighting.setupFor3DItems();
    }
    if (chapter.equals("equipment")) {
      var stack = new ItemStack(step == 3 ? FieldEmitters.BADGE_HOLDER.get() : FieldEmitters.TUNER.get());
      graphics.pose().pushPose();
      try {
        graphics.pose().translate(380, 49, 400);
        graphics.pose().last().pose().scale(5, 5, 1);
        graphics.renderItem(stack, 0, 0);
        graphics.flush();
      } finally { graphics.pose().popPose(); }
    }
    feedback(graphics, chapter, step, local);
    if (dome) graphics.drawString(mc.font, FieldTutorial.text(step == 3 ? "sphere_label" : "dome_label"),
        8, 5, 0xFFE2F5FF, false);
  }

  private EmitterEntity emitter(BlockPos pos, BlockState state, boolean powered) {
    var emitter = new EmitterEntity(pos, state);
    emitter.setLevel(sceneLevel);
    emitter.powered = powered;
    emitter.root = BlockPos.ZERO;
    return emitter;
  }

  private void corners(GuiGraphics g, List<EmitterEntity> fields, int step, boolean active) {
    for (int x = 0; x <= (step < 2 ? 0 : 4); x += 4) {
      for (int z = 0; z <= (step < 2 ? 0 : 4); z += 4) {
        var along = x == 0 ? Direction.EAST : Direction.WEST;
        var across = z == 0 ? Direction.SOUTH : Direction.NORTH;
        block(g, Blocks.SMOOTH_STONE.defaultBlockState(), x - along.getStepX(), 0, z);
        block(g, Blocks.SMOOTH_STONE.defaultBlockState(), x, 0, z - across.getStepZ());
        if (step == 0) continue;
        var pos = new BlockPos(x, 0, z);
        var state = FieldEmitters.CORNER_RAIL.get().defaultBlockState()
            .setValue(RailBlock.FACING, along).setValue(CornerRailBlock.SECOND, across)
            .setValue(RailBlock.ACTIVE, active);
        var rail = emitter(pos, state, active);
        rail.controls.railNormal = Direction.Axis.Y.ordinal();
        rail.controls.railCentered = false;
        if (active && x == 0 && z == 0)
          rail.links = List.of(new EmitterEntity.Link(pos.east(4), 1, 0, new int[5], 0,
              Direction.Axis.Y, true, null, false, 5, -1));
        fields.add(rail);
      }
    }
  }

  private void rails(GuiGraphics g, List<EmitterEntity> fields, boolean bridge, int step, boolean active, float local) {
    int strips = step == 0 ? 1 : 3;
    platform(g, -1, 0, -2, 4);
    platform(g, SPAN, SPAN + 1, -2, 4);
    for (int strip = 0; strip < strips; strip++) {
      int y = bridge ? 0 : strip, z = bridge ? strip : 0;
      for (int x : new int[]{0, SPAN}) {
        block(g, Blocks.SMOOTH_STONE.defaultBlockState(), x == 0 ? -1 : SPAN + 1, y, z);
        var rail = emitter(new BlockPos(x, y, z), FieldEmitters.RAIL.get().defaultBlockState()
            .setValue(RailBlock.FACING, x == 0 ? Direction.EAST : Direction.WEST)
            .setValue(RailBlock.ACTIVE, active), active);
        rail.controls.railNormal = (bridge ? Direction.Axis.Y : Direction.Axis.Z).ordinal();
        int[] ground = new int[SPAN + 1];
        Arrays.fill(ground, y);
        if (x == 0) rail.links = List.of(new EmitterEntity.Link(new BlockPos(SPAN, y, z), 1, 0,
            ground, 0, bridge ? Direction.Axis.Y : Direction.Axis.Z, true, null));
        fields.add(rail);
      }
    }
    if (bridge && step == 2) actor(g, visitor, 1 + travel(local) * 6, 1, 1, -90, progressWalking(local));
  }


  private void details(GuiGraphics g, String chapter, int step, float local, EmitterEntity field, List<EmitterEntity> fields) {
    float progress = travel(local);
    if (chapter.equals("setup") || chapter.equals("trouble")) {
      if (step == 3 || chapter.equals("trouble"))
        block(g, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR)
            .setValue(LeverBlock.POWERED, field.powered), -1, 0, 0);
      if (chapter.equals("setup") && step >= 2) {
        visitor.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(FieldEmitters.TUNER.get()));
        actor(g, visitor, 1, 0, 1.7, 150, 0);
      }
      return;
    }
    if (chapter.equals("networks") || chapter.equals("automation") || chapter.equals("directions") && step == 3) {
      for (int x : new int[]{0, SPAN}) {
        var back = emitter(new BlockPos(x, 0, -3), FieldEmitters.EMITTER.get().defaultBlockState(), true);
        int[] ground = new int[x == 0 ? SPAN + 1 : 4];
        back.links = List.of(x == 0
            ? new EmitterEntity.Link(new BlockPos(SPAN, 0, -3), 1, 0, ground)
            : new EmitterEntity.Link(new BlockPos(SPAN, 0, 0), 0, 1, ground));
        fields.add(back);
      }
      var side = new EmitterEntity.Link(new BlockPos(0, 0, -3), 0, -1, new int[4]);
      field.links = List.of(field.links.get(0), side);
      if (chapter.equals("directions"))
        actor(g, visitor, SPAN / 2.0, 0, -2.6 + progress * 5.2, 0, progressWalking(local));
      return;
    }
    if (chapter.equals("terrain")) return;
    if (chapter.equals("formations")) return;
    if (chapter.equals("appearance")) {
      impact(field, local);
      return;
    }
    if (chapter.equals("age") || chapter.equals("sensor")) {
      boolean ages = chapter.equals("age");
      float second = local - secondDelay(chapter, step);
      if (ages) {
        approach(g, sheep, 3, local, step == 0 || step == 2);
        approach(g, baby, 5, second, step == 1 || step == 2);
      } else {
        if (step == 0) approach(g, sheep, 3, local, false);
        if (step == 2) approach(g, secondZombie, 3, local, false);
        approach(g, zombie, 5, second, step == 3);
      }
      if (!ages || step == 3) lamp(g, signal(chapter, step, local));
      return;
    }
    if (chapter.equals("items")) {
      actor(g, sheep, 3, 0, 2.6 - progress * 5.2, 180, progressWalking(local));
      item(g, Items.GUNPOWDER.getDefaultInstance(), 5, .12, 2.6 - progress * 1.65);
      return;
    }
    if (chapter.equals("equipment")) {
      visitor.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(
          step == 3 ? FieldEmitters.BADGE_HOLDER.get() : FieldEmitters.TUNER.get()));
      actor(g, visitor, 3, 0, 2, 150, 0);
      return;
    }
    if (chapter.equals("cards") || chapter.equals("checkpoint")) {
      accessScene(g, chapter, step, local, field);
      return;
    }
    boolean player = chapter.equals("directions") || chapter.equals("damage") && step == 2;
    LivingEntity actor = player ? visitor : step == 1 ? sheep : zombie;
    boolean blocked = chapter.equals("blocking") && step != 1
        || chapter.equals("directions") && step % 2 == 0 || chapter.equals("damage") && step != 2;
    boolean reverse = chapter.equals("directions") && step % 2 == 1;
    double z = reverse ? -2.6 + progress * 5.2 : 2.6 - progress * (blocked ? 1.65 : 5.2);
    visitor.setItemSlot(EquipmentSlot.MAINHAND, chapter.equals("damage") && step == 2
        ? new ItemStack(FieldEmitters.BADGE.get()) : ItemStack.EMPTY);
    actor.hurtTime = chapter.equals("damage")
        && (step == 2 ? local >= 2.3 && local < 2.8 : progress >= 1 && local < DAMAGE_END_SECONDS) ? 5 : 0;
    actor(g, actor, SPAN / 2.0, 0, z, reverse ? 0 : 180, progressWalking(local));
    if (blocked && progress > .9) impact(field, local);
  }

  // Positions, item counts and feedback are derived from the same instant, even after a seek.
  private record AccessFrame(boolean stopped, boolean contact, boolean carrying,
                             boolean storage, boolean full, boolean collected, boolean dropped) {
    static AccessFrame at(boolean cards, int step, float local, float arrival) {
      boolean contact = local >= arrival;
      boolean stopped = cards ? step != 2 : step == 0 || step == 3;
      boolean collected = !cards && step == 2 && contact;
      boolean dropped = !cards && step == 4 && contact;
      boolean carrying = cards ? step > 0 : step != 1 && !collected && !dropped;
      return new AccessFrame(stopped, contact, carrying, !cards && step >= 2,
          !cards && step >= 3, collected, dropped);
    }
  }

  private float arrival() {
    return WALK_START_SECONDS + (2.1f - visitor.getBbWidth() / 2 - .1f) / 5.2f * WALK_DURATION_SECONDS;
  }

  private void accessScene(GuiGraphics g, String chapter, int step, float local, EmitterEntity field) {
    boolean cards = chapter.equals("cards");
    float contact = arrival();
    AccessFrame frame = AccessFrame.at(cards, step, local, contact);
    if (frame.carrying()) visitor.setItemSlot(EquipmentSlot.MAINHAND,
        cards ? new ItemStack(FieldEmitters.BADGE.get()) : threeTnt);
    if (frame.storage()) block(g, Blocks.CHEST.defaultBlockState(), -1, 0, 0);
    approach(g, visitor, SPAN / 2, local, frame.stopped());
    if (frame.stopped() && frame.contact()) {
      field.impactWaves.add(new FieldImpacts.Wave(new Vec3(SPAN / 2.0, 1, .5),
          Math.round(contact * TICKS_PER_SECOND)));
    }
    if (frame.dropped()) {
      float fall = Math.min(1, (local - contact) / .35f);
      item(g, threeTnt, 4, 1 - .88 * fall * fall, 1.25);
    }
  }

  private void accessFeedback(GuiGraphics g, boolean cards, int step, float local) {
    AccessFrame frame = AccessFrame.at(cards, step, local, arrival());
    var font = Minecraft.getInstance().font;
    g.pose().pushPose();
    try {
      g.pose().translate(0, 0, 510);
      if (!cards) {
        String key = "screen.fieldemitters.checkpoint.";
        String setting = frame.full() ? "storage_overflow" : frame.storage() ? "confiscate"
            : "deny_passage_while_carrying_contraband";
        String value = frame.full() ? key + (step == 4 ? "drop_on_entry_side" : "hold_player_keep_remaining_items")
            : frame.storage() ? key + "send_to_adjacent_storage" : "screen.fieldemitters.control.yes";
        var option = net.minecraft.network.chat.Component.translatable(value);
        String label = net.minecraft.network.chat.Component.translatable(key + setting, option).getString();
        badge(g, label, 6, 5, 0xFF87E9EB, false);
      }
      int top = frame.storage() ? 23 : 62;
      g.fill(291, top, 473, top + (frame.storage() ? 131 : 49), 0xF2102B3B);
      g.drawString(font, net.minecraft.network.chat.Component.translatable("container.inventory"),
          300, top + 7, 0xFFCDE5EE, false);
      slot(g, 301, top + 22, visitor.getMainHandItem());
      if (!cards) slot(g, 319, top + 22, sixBread);
      if (frame.storage()) {
        g.drawString(font, net.minecraft.network.chat.Component.translatable("container.chest"),
            300, top + 52, 0xFFCDE5EE, false);
        for (int index = 0; index < 27; index++) {
          ItemStack stack = frame.full() ? cobblestone
              : index == 0 && frame.collected() ? threeTnt : ItemStack.EMPTY;
          slot(g, 301 + index % 9 * 18, top + 68 + index / 9 * 18, stack);
        }
      }
      g.flush();
      if (frame.stopped() ? frame.contact() : local >= cleared(visitor))
        result(g, frame.stopped(), false);
    } finally { g.pose().popPose(); }
  }

  private void slot(GuiGraphics g, int x, int y, ItemStack stack) {
    g.fill(x - 1, y - 1, x + 16, y + 16, 0xFF365365);
    g.fill(x, y, x + 16, y + 16, 0xFF061523);
    if (stack.isEmpty()) return;
    g.renderItem(stack, x, y);
    g.renderItemDecorations(Minecraft.getInstance().font, stack, x, y);
  }

  private void approach(GuiGraphics g, LivingEntity mob, int lane, float local, boolean stop) {
    double distance = stop ? 2.1 - mob.getBbWidth() / 2 - .1 : 5.2;
    double position = travel(local) * 5.2;
    actor(g, mob, lane, 0, 2.6 - Math.min(distance, position), 180,
        position > 0 && position < distance ? local : 0);
  }

  // Recompute from the playhead, including the entity width, so pause and seek give the same result.
  private double cleared(LivingEntity mob) {
    return WALK_START_SECONDS + (2.1 + mob.getBbWidth() / 2 + .1) / 5.2 * WALK_DURATION_SECONDS;
  }

  private int crossings(String chapter, int step, float local) {
    boolean ages = chapter.equals("age");
    if (!ages && step == 3) return 0;
    int first = !ages && step == 2 && local >= cleared(secondZombie) ? 1 : 0;
    double last = secondDelay(chapter, step) + cleared(ages ? baby : zombie);
    return first + (local >= last ? 1 : 0);
  }

  private boolean signal(String chapter, int step, float local) {
    if (chapter.equals("sensor") && step == 3)
      return travel(local) * 5.2 >= 2.1 - zombie.getBbWidth() / 2 - .1;
    double last = secondDelay(chapter, step) + cleared(chapter.equals("age") ? baby : zombie);
    return crossings(chapter, step, local) > 0 && local < last + 1.65;
  }

  private String control(String id, Object... values) {
    return net.minecraft.network.chat.Component.translatable("screen.fieldemitters.control." + id, values).getString();
  }

  private void feedback(GuiGraphics g, String chapter, int step, float local) {
    if (chapter.equals("cards") || chapter.equals("checkpoint")) {
      accessFeedback(g, chapter.equals("cards"), step, local);
      return;
    }
    boolean ages = chapter.equals("age");
    boolean sensor = chapter.equals("sensor");
    if (!ages && !sensor && !chapter.equals("blocking") && !chapter.equals("directions")
        && !chapter.equals("damage")) return;
    g.pose().pushPose();
    try {
      g.pose().translate(0, 0, 850);
      if (ages || sensor) {
        boolean output = sensor || step == 3;
        String mode = ages ? control("age", control(step == 0 ? "adults_only" :
            step == 2 ? "any_age" : "babies_only")) : control(step == 3 ? "on_while_touching" : "pulse_on_crossing");
        String tab = net.minecraft.network.chat.Component.translatable(
            "screen.fieldemitters.tab." + (output ? "sensor" : "blocking")).getString();
        badge(g, tab + "   /   " + mode, 6, 5, 0xFF87E9EB, false);
        if (output) {
          boolean lit = signal(chapter, step, local);
          String lamp = net.minecraft.network.chat.Component.translatable("block.minecraft.redstone_lamp").getString();
          badge(g, lamp + "   /   " + control(lit ? "on" : "off"), 474, 161,
              lit ? 0xFFFFCF65 : 0xFFB7C7D4, true);
          badge(g, control("crossings_count", "", crossings(chapter, step, local)), 6, 161, 0xFF9CFFE1, false);
        } else {
          for (int lane = 0; lane < 2; lane++) {
            boolean adult = lane == 0;
            boolean stopped = step == 2 || (step == 0) == adult;
            var mob = adult ? sheep : baby;
            float time = local - (adult ? 0 : secondDelay(chapter, step));
            if (stopped ? travel(time) * 5.2 >= 2.1 - mob.getBbWidth() / 2 - .1 : time >= cleared(mob)) {
              String label = FieldTutorial.text(adult ? "adultSheep" : "lamb").getString();
              String state = net.minecraft.network.chat.Component.translatable(
                  "screen.fieldemitters.setup." + (stopped ? "blocked" : "passes")).getString();
              badge(g, label + "   /   " + state, adult ? 6 : 474, 161,
                  stopped ? 0xFFFFBE84 : 0xFF9CFFE1, !adult);
            }
          }
        }
      } else {
        boolean stop = chapter.equals("blocking") ? step != 1 : chapter.equals("damage") ? step != 2 : step % 2 == 0;
        boolean hit = chapter.equals("damage");
        double contact = stop ? WALK_START_SECONDS + WALK_DURATION_SECONDS : hit ? 2.3 : 3.05;
        if (local >= contact) result(g, stop, hit);
      }
    } finally { g.pose().popPose(); }
  }

  private void result(GuiGraphics g, boolean stop, boolean hit) {
    String text = net.minecraft.network.chat.Component.translatable(
        "screen.fieldemitters.setup." + (stop ? "blocked" : "passes")).getString();
    if (hit) text += "   /   " + control("damage", control("on"));
    badge(g, text, 6, 161, stop || hit ? 0xFFFFBE84 : 0xFF9CFFE1, false);
  }

  private void badge(GuiGraphics g, String text, int edge, int y, int color, boolean right) {
    var font = Minecraft.getInstance().font;
    String label = font.plainSubstrByWidth(text, y == 5 ? 389 : 217);
    int width = font.width(label) + 13;
    int x = right ? edge - width : edge;
    g.fill(x, y, x + width, y + 14, 0xF2102B3B);
    g.fill(x, y, x + 2, y + 14, color);
    g.drawString(font, label, x + 7, y + 3, color, false);
  }

  private void lamp(GuiGraphics g, boolean lit) {
    block(g, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, lit), SPAN + 1, 0, 0);
  }

  private void impact(EmitterEntity field, float local) {
    long time = (long) (local * TICKS_PER_SECOND);
    field.impactWaves.add(new FieldImpacts.Wave(new Vec3(SPAN / 2.0, 1, .5), time / 40 * 40));
  }

  private float progressWalking(float local) {
    return travel(local) > 0 && travel(local) < 1 ? local : 0;
  }

  private float travel(float local) { return Math.max(0, Math.min(1, (local - WALK_START_SECONDS) / WALK_DURATION_SECONDS)); }

  private void domeTerrain(GuiGraphics g, boolean lowered) {
    int edge = SphereField.MIN_RADIUS + 1;
    int bottom = -SphereField.DOME_DEPTH - 1;
    for (int x = -edge; x <= edge; x++) for (int z = -edge; z <= edge; z++) {
      int floor = lowered && x >= 3 ? -2 : -1;
      block(g, Blocks.GRASS_BLOCK.defaultBlockState(), x, floor, z);
      // Solid cutaway edges hide the buried shell, just as terrain does in the world.
      if (Math.abs(x) == edge || Math.abs(z) == edge || lowered && x == 2)
        for (int y = bottom; y < floor; y++) block(g, Blocks.DIRT.defaultBlockState(), x, y, z);
    }
  }

  private void terrain(GuiGraphics g, boolean active) {
    for (int x = -1; x <= SPAN + 1; x++) for (int z = -3; z <= 3; z++) {
      int floor = x >= 2 && x < SPAN - 1 ? -2 : -1;
      block(g, Blocks.GRASS_BLOCK.defaultBlockState(), x, floor, z);
      if (!active && z == 0 && (x == 3 || x == 5))
        block(g, Blocks.DANDELION.defaultBlockState(), x, floor + 1, z);
    }
  }

  private void platform(GuiGraphics g, int minX, int maxX, int minZ, int maxZ) {
    for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++)
      block(g, Blocks.SMOOTH_STONE.defaultBlockState(), x, -1, z);
  }

  private void block(GuiGraphics g, BlockState state, double x, double y, double z) {
    g.pose().pushPose();
    try {
      g.pose().translate(x, y, z);
      Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, g.pose(), g.bufferSource(),
          LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    } finally { g.pose().popPose(); }
  }

  private void item(GuiGraphics g, ItemStack stack, double x, double y, double z) {
    g.pose().pushPose();
    try {
      g.pose().translate(x, y, z);
      Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND,
          LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, g.pose(), g.bufferSource(), sceneLevel, 0);
    } finally { g.pose().popPose(); }
  }

  private void actors(ClientLevel level) {
    if (sceneLevel == level) return;
    sceneLevel = level;
    zombie = EntityType.ZOMBIE.create(level);
    secondZombie = EntityType.ZOMBIE.create(level);
    sheep = EntityType.SHEEP.create(level);
    var lamb = EntityType.SHEEP.create(level);
    lamb.setBaby(true);
    baby = lamb;
    visitor = new RemotePlayer(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-000000000001"), "Visitor"));
  }

  private void actor(GuiGraphics g, LivingEntity entity, double x, double y, double z,
      float yaw, float walking) {
    if (entity == null) return;
    entity.tickCount = (int) (walking * TICKS_PER_SECOND);
    entity.yBodyRot = entity.yBodyRotO = yaw;
    entity.yHeadRot = entity.yHeadRotO = yaw;
    float speed = walking == 0 ? 0 : .6f;
    entity.walkAnimation.update(walking * 8 - entity.walkAnimation.position(), 1);
    entity.walkAnimation.update(0, 1);
    entity.walkAnimation.setSpeed(speed);
    var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
    dispatcher.setRenderShadow(false);
    try {
      dispatcher.render(entity, x, y, z, yaw, 1, g.pose(), g.bufferSource(), LightTexture.FULL_BRIGHT);
    } finally { dispatcher.setRenderShadow(true); }
  }
}

package com.zerotheabsolute.fieldemitters;

import com.zeromods.core.filter.EntityCategories;
import com.zeromods.core.filter.FilterTarget;
import com.zeromods.core.filter.FilterTargetTags;
import com.zeromods.core.filter.LegacyLists;
import com.zeromods.core.filter.LegacyListUpdates;
import com.zeromods.core.filter.TargetExceptions;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;

/** Category selection with explicit inclusions and exclusions; legacy rules remain readable. */
public final class EntityFilter {
  public static final int MAX_TYPE_LENGTH = 128;
  public static final int MAX_ACCESS_GROUPS = 64;

  /** Saved with every filter; absent in rules from before projectiles had their own category. */
  public static final int CATEGORY_VERSION = 1;
  public int groups = 1, age = 0, directions = 63;

  /** Whether the selection below is read as world directions or as crossings of an enclosure. */
  public com.zeromods.core.filter.DirectionFrame frame =
      com.zeromods.core.filter.DirectionFrame.WORLD;

  /** Selected crossing senses while the relative frame is in use. */
  public int crossings = com.zeromods.core.filter.CrossingSense.ALL;

  /** 0 uses general filters; 1 matches listed players; 2 matches unlisted players. */
  public int playerMode = 0;

  public final java.util.LinkedHashSet<String> accessGroups = new java.util.LinkedHashSet<>();
  public final java.util.LinkedHashMap<UUID, String> playerList = new java.util.LinkedHashMap<>();
  public static final int MAX_PLAYERS = 64;

  /** 0 follows the general filter; 1 matches listed types; 2 matches unlisted types. */
  public int mobMode = 0, itemMode = 0;

  public static final int MAX_TYPES = 64;
  public final java.util.LinkedHashSet<String> mobList = new java.util.LinkedHashSet<>(),
      itemList = new java.util.LinkedHashSet<>();
  public boolean inverted = false, exemptOwner = false;
  public String entityType = "", itemType = "", identity = "", entityTag = "";

  public boolean categoryLists;
  private CompoundTag legacyWriteState = new CompoundTag();
  public final TargetExceptions exceptions = new TargetExceptions();
  public final java.util.LinkedHashSet<FilterTarget> included = exceptions.included(),
      excluded = exceptions.excluded();

  /** Move a target between lists instead of letting identical entries conflict. */
  public void addTarget(FilterTarget target, boolean exclude) {
    exceptions.add(target, exclude);
  }

  /** Convert only rules exactly expressible as categories and exceptions. */
  public boolean useCategoryLists() {
    if (categoryLists) return true;
    if (age != 0 || !identity.isEmpty() || !entityTag.isEmpty()
        || !entityType.isEmpty() || !itemType.isEmpty() || !listsFit()) return false;
    foldLegacyLists();
    categoryLists = true;
    return true;
  }

  /**
   * A rule edited as categories and exceptions ignores the legacy list settings. When a command,
   * script or preset writes them into such a rule, fold them into its exceptions instead.
   */
  public void foldLegacyWrites() {
    if (!categoryLists) return;
    var input = new CompoundTag();
    var saved = save();
    for (String key : java.util.List.of("Invert", "MobMode", "MobList", "ItemMode", "ItemList",
        "PlayerMode", "PlayerList", "AccessGroups")) input.put(key, saved.get(key).copy());
    if (input.equals(legacyWriteState.getCompound("Input"))) return;
    boolean active = inverted || mobMode != 0 || itemMode != 0 || playerMode != 0;
    if (!active && legacyWriteState.isEmpty()) return;
    var current = LegacyListUpdates.Selection.capture(groups, exceptions);
    var base = legacyWriteState.isEmpty() ? current : LegacyListUpdates.restore(
        loadSelection(legacyWriteState.getCompound("Before")),
        loadSelection(legacyWriteState.getCompound("Applied")), current);
    var updated = new TargetExceptions();
    base.applyTo(updated);
    int nextGroups = new LegacyLists(base.categories(), inverted, mobMode, mobList,
        itemMode, itemList, playerMode, legacyLists().players()).foldInto(updated);
    if (updated.included().size() > MAX_TYPES || updated.excluded().size() > MAX_TYPES) return;
    groups = nextGroups;
    exceptions.copyFrom(updated);
    legacyWriteState = new CompoundTag();
    if (active) {
      legacyWriteState.put("Input", input);
      legacyWriteState.put("Before", saveSelection(base));
      legacyWriteState.put("Applied", saveSelection(LegacyListUpdates.Selection.capture(groups, exceptions)));
    }
  }

  private static CompoundTag saveSelection(LegacyListUpdates.Selection selection) {
    var tag = new CompoundTag();
    tag.putInt("Groups", selection.categories());
    tag.put("Included", FilterTargetTags.saveAll(selection.included()));
    tag.put("Excluded", FilterTargetTags.saveAll(selection.excluded()));
    return tag;
  }

  private static LegacyListUpdates.Selection loadSelection(CompoundTag tag) {
    var entries = new TargetExceptions();
    FilterTargetTags.loadAll(tag.getList("Included", 10), MAX_TYPES, MAX_TYPE_LENGTH,
        FieldTargets::known, entries.included());
    FilterTargetTags.loadAll(tag.getList("Excluded", 10), MAX_TYPES, MAX_TYPE_LENGTH,
        FieldTargets::known, entries.excluded());
    return LegacyListUpdates.Selection.capture(tag.getInt("Groups"), entries);
  }

  private LegacyLists legacyLists() {
    var players = new java.util.ArrayList<FilterTarget>();
    playerList.forEach((id, name) -> players.add(new FilterTarget(FilterTarget.PLAYER, id.toString(), name)));
    for (String id : accessGroups) players.add(new FilterTarget(FieldTargets.CARD_GROUP, id, ""));
    return new LegacyLists(groups, inverted, mobMode, mobList, itemMode, itemList, playerMode, players);
  }

  private boolean listsFit() {
    return legacyLists().fits(MAX_TYPES);
  }

  private void foldLegacyLists() {
    groups = legacyLists().foldInto(exceptions);
    inverted = false;
    mobMode = itemMode = playerMode = 0;
    mobList.clear();
    itemList.clear();
    playerList.clear();
    accessGroups.clear();
  }

  /** Whether this rule blocks listed players and lists this one, by name or by card group. */
  public boolean blocksListed(Entity entity, UUID owner) {
    if (categoryLists) return entity instanceof net.minecraft.world.entity.player.Player
        && matches(entity, owner)
        && exceptions.includes(selection(), new com.zeromods.core.neoforge.MinecraftEntitySubject(entity),
            owner, FieldTargets.MATCHER);
    return playerMode == 1
        && entity instanceof net.minecraft.world.entity.player.Player player
        && !player.isSpectator()
        && !(exemptOwner && player.getUUID().equals(owner))
        && (playerList.containsKey(player.getUUID())
            || BadgeAccess.matches(player, owner, accessGroups));
  }

  public boolean matches(Entity entity, UUID owner) {
    if (entity == null) return false;
    var subject = new com.zeromods.core.neoforge.MinecraftEntitySubject(entity);
    if (categoryLists) return exceptions.matches(selection(), subject, owner, FieldTargets.MATCHER);
    if (entity instanceof net.minecraft.world.entity.player.Player player && playerMode != 0) {
      if (player.isSpectator() || exemptOwner && player.getUUID().equals(owner)) return false;
      return playerSelected(playerList.containsKey(player.getUUID())
          || BadgeAccess.matches(player, owner, accessGroups));
    }
    return matchesTypes(subject, owner,
        entity instanceof LivingEntity && !(entity instanceof net.minecraft.world.entity.player.Player),
        entity instanceof net.minecraft.world.entity.item.ItemEntity);
  }

  private boolean playerSelected(boolean listed) {
    return com.zeromods.core.filter.PlayerListMode.values()[Math.max(0, Math.min(2, playerMode))]
        .matches(listed);
  }

  /** Evaluate a read-only example with the same exclusions, categories and legacy list modes. */
  public boolean matchesExample(com.zeromods.core.filter.EntitySelection.Subject subject, UUID owner,
      com.zeromods.core.filter.TargetMatcher matcher, String cardGroup) {
    if (categoryLists) return exceptions.matches(selection(), subject, owner, matcher);
    boolean player = subject.category() == EntityCategories.PLAYER;
    if (player && playerMode != 0) {
      if (subject.spectator() || exemptOwner && subject.identity().equals(owner)) return false;
      return playerSelected(playerList.containsKey(subject.identity()) || accessGroups.contains(cardGroup));
    }
    return matchesTypes(subject, owner, !player && subject.living(),
        subject.category() == EntityCategories.ITEM);
  }

  private boolean matchesTypes(com.zeromods.core.filter.EntitySelection.Subject subject, UUID owner,
      boolean mob, boolean item) {
    int mode = mob ? mobMode : item ? itemMode : 0;
    if (mode != 0) {
      if (subject.spectator() || exemptOwner && subject.identity().equals(owner)) return false;
      boolean details =
          !mob
              || (age == 0 || subject.baby() == (age == 1))
                  && (identity.isEmpty() || subject.identity().toString().equalsIgnoreCase(identity))
                  && (entityTag.isEmpty() || subject.scoreboardTag(entityTag));
      return com.zeromods.core.filter.TypeList.matches(
          mode, mob ? mobList : itemList, mob ? subject::entityType : subject::itemType, details);
    }
    var selection =
        new com.zeromods.core.filter.EntitySelection(
            groups,
            com.zeromods.core.filter.EntitySelection.Age.values()[Math.max(0, Math.min(2, age))],
            inverted,
            exemptOwner,
            identity,
            entityTag,
            entityType,
            itemType);
    return selection.matches(subject, owner);
  }

  /** The category selection and entity details, without inversion or lists. */
  private com.zeromods.core.filter.EntitySelection selection() {
    return new com.zeromods.core.filter.EntitySelection(groups,
        com.zeromods.core.filter.EntitySelection.Age.values()[Math.max(0, Math.min(2, age))],
        false, exemptOwner, identity, entityTag, entityType, itemType);
  }

  public boolean direction(net.minecraft.core.Direction movement) {
    return (directions & (1 << movement.ordinal())) != 0;
  }

  /**
   * Whether this rule covers a crossing, given which way the span faces into the enclosure. In the
   * relative frame one setting reads correctly on every side of a perimeter, because each span
   * translates the crossing into inward or outward for itself. Vertical crossings and spans with no
   * enclosure fall back to world directions.
   */
  public boolean direction(net.minecraft.core.Direction movement, net.minecraft.core.Direction inward) {
    if (!relative(inward) || movement.getAxis() == net.minecraft.core.Direction.Axis.Y)
      return direction(movement);
    var sense =
        movement == inward
            ? com.zeromods.core.filter.CrossingSense.INWARD
            : com.zeromods.core.filter.CrossingSense.OUTWARD;
    return sense.selected(crossings);
  }

  /** Whether this rule is written relative to an enclosure that the span actually has. */
  public boolean relative(net.minecraft.core.Direction inward) {
    return frame == com.zeromods.core.filter.DirectionFrame.RELATIVE && inward != null;
  }

  public CompoundTag save() {
    var t = new CompoundTag();
    {
      t.putBoolean("CategoryLists", categoryLists);
      t.put("IncludedTargets", FilterTargetTags.saveAll(included));
      t.put("ExcludedTargets", FilterTargetTags.saveAll(excluded));
    }
    t.putInt("Groups", groups);
    t.putInt("CategoryVersion", CATEGORY_VERSION);
    t.putInt("PlayerMode", playerMode);
    saveTypes(t, "AccessGroups", accessGroups);
    var players = new net.minecraft.nbt.ListTag();
    playerList.forEach(
        (id, name) -> {
          var entry = new CompoundTag();
          entry.putUUID("Id", id);
          entry.putString("Name", name);
          players.add(entry);
        });
    t.put("PlayerList", players);
    t.putInt("MobMode", mobMode);
    t.putInt("ItemMode", itemMode);
    saveTypes(t, "MobList", mobList);
    saveTypes(t, "ItemList", itemList);
    t.putInt("Age", age);
    t.putInt("Directions", directions);
    t.putInt("DirectionFrame", frame.id());
    t.putInt("Crossings", crossings);
    if (!legacyWriteState.isEmpty()) t.put("LegacyWriteState", legacyWriteState.copy());
    t.putBoolean("Invert", inverted);
    t.putBoolean("OwnerExempt", exemptOwner);
    t.putString("Entity", entityType);
    t.putString("Item", itemType);
    t.putString("Identity", identity);
    t.putString("Tag", entityTag);
    return t;
  }

  public void copyFrom(EntityFilter source) {
    categoryLists = source.categoryLists;
    legacyWriteState = source.legacyWriteState.copy();
    exceptions.copyFrom(source.exceptions);
    groups = source.groups;
    playerMode = source.playerMode;
    mobMode = source.mobMode;
    itemMode = source.itemMode;
    age = source.age;
    directions = source.directions;
    frame = source.frame;
    crossings = source.crossings;
    inverted = source.inverted;
    exemptOwner = source.exemptOwner;
    entityType = source.entityType;
    itemType = source.itemType;
    identity = source.identity;
    entityTag = source.entityTag;
    accessGroups.clear();
    accessGroups.addAll(source.accessGroups);
    playerList.clear();
    playerList.putAll(source.playerList);
    mobList.clear();
    mobList.addAll(source.mobList);
    itemList.clear();
    itemList.addAll(source.itemList);
  }

  public static EntityFilter load(CompoundTag t) {
    var f = new EntityFilter();
    f.categoryLists = t.getBoolean("CategoryLists");
    f.legacyWriteState = t.getCompound("LegacyWriteState").copy();
    FilterTargetTags.loadAll(t.getList("IncludedTargets", 10), MAX_TYPES, MAX_TYPE_LENGTH,
        FieldTargets::known, f.included);
    FilterTargetTags.loadAll(t.getList("ExcludedTargets", 10), MAX_TYPES, MAX_TYPE_LENGTH,
        FieldTargets::known, f.excluded);
    f.groups = t.contains("CategoryVersion")
        ? t.getInt("Groups") & EntityCategories.ALL
        : EntityCategories.fromLegacy(t.getInt("Groups"));
    f.playerMode = Math.max(0, Math.min(2, t.getInt("PlayerMode")));
    loadTypes(t, "AccessGroups", f.accessGroups);
    var players = t.getList("PlayerList", 10);
    for (int i = 0; i < Math.min(MAX_PLAYERS, players.size()); i++) {
      var entry = players.getCompound(i);
      if (!entry.hasUUID("Id")) continue;
      String name = entry.getString("Name");
      f.playerList.put(entry.getUUID("Id"), name.matches("[A-Za-z0-9_]{1,16}") ? name : "");
    }
    f.mobMode = Math.max(0, Math.min(2, t.getInt("MobMode")));
    f.itemMode = Math.max(0, Math.min(2, t.getInt("ItemMode")));
    loadTypes(t, "MobList", f.mobList);
    loadTypes(t, "ItemList", f.itemList);
    f.age = Math.max(0, Math.min(2, t.getInt("Age")));
    f.directions = t.contains("Directions") ? t.getInt("Directions") & 63 : 63;
    f.frame = com.zeromods.core.filter.DirectionFrame.byId(t.getInt("DirectionFrame"));
    f.crossings =
        t.contains("Crossings")
            ? com.zeromods.core.filter.CrossingSense.sanitize(t.getInt("Crossings"))
            : com.zeromods.core.filter.CrossingSense.ALL;
    f.inverted = t.getBoolean("Invert");
    f.exemptOwner = t.getBoolean("OwnerExempt");
    f.entityType = bounded(t.getString("Entity"));
    f.itemType = bounded(t.getString("Item"));
    f.identity = bounded(t.getString("Identity"));
    f.entityTag = bounded(t.getString("Tag"));
    return f;
  }

  private static void saveTypes(CompoundTag tag, String key, java.util.Set<String> values) {
    var list = new net.minecraft.nbt.ListTag();
    values.forEach(value -> list.add(net.minecraft.nbt.StringTag.valueOf(value)));
    tag.put(key, list);
  }

  private static void loadTypes(CompoundTag tag, String key, java.util.Set<String> values) {
    var list = tag.getList(key, 8);
    for (int i = 0; i < Math.min(MAX_TYPES, list.size()); i++)
      values.add(bounded(list.getString(i)));
  }

  private static String bounded(String s) {
    return s.substring(0, Math.min(s.length(), MAX_TYPE_LENGTH)).trim();
  }
}

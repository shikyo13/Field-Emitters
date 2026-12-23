package com.zerotheabsolute.fieldemitters.client;

import com.zeromods.core.filter.*;
import com.zerotheabsolute.fieldemitters.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;

/** One trip through an active, fully formed field. No entities are spawned and no inventory is changed. */
final class RuleProbe {
  record Actor(String name, UUID identity, int category, EntityType<?> type, ItemStack icon,
               boolean baby, boolean self, String group) implements EntitySelection.Subject {
    public boolean spectator() { return false; }
    public boolean living() { return (category&7)!=0; }
    public boolean scoreboardTag(String tag) { return false; }
    public boolean entityType(String value) {
      boolean tag=value.startsWith("#");
      var id=ResourceLocation.tryParse(tag?value.substring(1):value);
      return id!=null&&(tag?type.is(TagKey.create(Registries.ENTITY_TYPE,id))
          :BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(id));
    }
    public boolean itemType(String value) {
      if(category!=8)return false;
      boolean tag=value.startsWith("#");
      var id=ResourceLocation.tryParse(tag?value.substring(1):value);
      return id!=null&&(tag?icon.is(TagKey.create(Registries.ITEM,id))
          :BuiltInRegistries.ITEM.getKey(icon.getItem()).equals(id));
    }
  }

  record Result(boolean blocked, boolean contact, boolean pulse, boolean hit,
      boolean card, boolean checkpoint, boolean held, boolean matched, boolean uncertain) {}

  private final List<Actor> actors=new ArrayList<>();
  private final UUID owner;
  final ItemStack cargo;

  RuleProbe(EmitterEntity emitter,ControlSettings s) {
    var player=Objects.requireNonNull(Minecraft.getInstance().player);
    owner=emitter.owner;
    cargo=player.getOffhandItem().copy();
    add("hostile",1,EntityType.ZOMBIE,Items.ZOMBIE_HEAD);
    add("passive",2,EntityType.COW,Items.WHEAT);
    add("players",4,EntityType.PLAYER,Items.PLAYER_HEAD);
    actors.add(new Actor(SetupScreen.text("you"),player.getUUID(),4,EntityType.PLAYER,
        new ItemStack(Items.DIAMOND_HELMET),false,true,""));
    if(owner!=null)actors.add(new Actor(SetupScreen.text("owner"),owner,4,EntityType.PLAYER,
        new ItemStack(Items.GOLDEN_HELMET),false,false,""));
    add("drops",8,EntityType.ITEM,cargo.isEmpty()?Items.IRON_INGOT:cargo.getItem());
    add("projectiles",32,EntityType.ARROW,Items.ARROW);
    add("nonliving",16,EntityType.MINECART,Items.MINECART);
    actors.add(new Actor(SetupScreen.text("young"),UUID.randomUUID(),2,EntityType.COW,
        new ItemStack(Items.MILK_BUCKET),true,false,""));
    var groups=new LinkedHashSet<>(s.cards.groups);
    for(var f:s.filters()) {
      groups.addAll(f.accessGroups);
      for(var list:List.of(f.included,f.excluded))
        for(var target:list)if(target.kind().equals(FieldTargets.CARD_GROUP))groups.add(target.id());
    }
    if(owner!=null)for(String group:groups)actors.add(new Actor(SetupScreen.text("card")+" · "+group,
        UUID.randomUUID(),4,EntityType.PLAYER,new ItemStack(Items.NAME_TAG),false,false,group));
    var tuners=new ArrayList<ItemStack>();
    tuners.add(player.getMainHandItem());
    tuners.add(player.getOffhandItem());
    tuners.addAll(player.getInventory().items);
    for(var stack:tuners) {
      if(!stack.is(FieldEmitters.TUNER.get()))continue;
      var data=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
      if(data==null)continue;
      var tag=data.copyTag();
      var id=ResourceLocation.tryParse(tag.getString("SampleType"));
      if(id==null)continue;
      var type=BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
      if(type==null)continue;
      try {
        UUID individual=UUID.fromString(tag.getString("SampleUUID"));
        int group=type==EntityType.PLAYER?4:type.getCategory()==MobCategory.MONSTER?1:
            type==EntityType.ITEM?8:type.getCategory()==MobCategory.MISC?16:2;
        actors.add(new Actor(SetupScreen.text("sample")+" · "+type.getDescription().getString(),
            individual,group,type,stack.copy(),false,false,""));
        break;
      } catch (IllegalArgumentException ignored) {}
    }
  }

  private void add(String name,int group,EntityType<?> type,Item icon) {
    String subject=type==EntityType.ITEM?new ItemStack(icon).getHoverName().getString():type.getDescription().getString();
    actors.add(new Actor(SetupScreen.text("actor",subject,SetupScreen.common(name)),UUID.randomUUID(),group,type,new ItemStack(icon),false,false,""));
  }

  int size() { return actors.size(); }
  Actor actor(int i) { return actors.get(i); }
  int find(int group) {
    for(int i=0;i<actors.size();i++)if(actors.get(i).category==group)return i;
    return 0;
  }

  Result evaluate(ControlSettings s,ControlSettings network,Actor who,Direction move,Direction inward) {
    var player=Minecraft.getInstance().player;
    var b=s.barrierRule(move,inward);
    var f=s.sensor.relative(inward)?s.sensor:s.sensor(move);
    var d=s.damage.relative(inward)?s.damage:s.damage(move);
    var cp=s.checkpoint;
    var rule=cp.players.relative(inward)?cp.players:cp.directions.resolve(move,cp.players);
    boolean blocked,card,detect,damage,checked;
    if(who.self) {
      card=s.cardPasses(b,player,owner);
      blocked=s.blocks(player,owner,move,inward);
      detect=s.detects(player,owner,move,inward);
      damage=s.damages(player,owner,move,inward);
      checked=cp.applies(player,owner,move,inward)&&FieldCheckpoint.hasContraband(player,cp);
    } else {
      TargetMatcher matcher=(target,subject,issuer)->target.kind().equals(FieldTargets.CARD_GROUP)
          ?target.id().equals(who.group):TargetMatcher.STANDARD.matches(target,subject,issuer);
      boolean listed=b.categoryLists?b.included.stream().anyMatch(t->matcher.matches(t,who,owner)):
          b.playerMode==1&&(b.playerList.containsKey(who.identity)||b.accessGroups.contains(who.group));
      card=!listed&&s.cards.enabled&&s.cards.groups.contains(who.group);
      blocked=!card&&b.direction(move,inward)&&b.matchesExample(who,owner,matcher,who.group);
      detect=f.direction(move,inward)&&f.matchesExample(who,owner,matcher,who.group);
      damage=s.damageEnabled&&s.damageAmount>0&&d.direction(move,inward)&&d.matchesExample(who,owner,matcher,who.group);
      checked=who.category==4&&cp.enabled&&rule.direction(move,inward)
          &&rule.matchesExample(who,owner,matcher,who.group)&&cp.matches(cargo);
    }
    boolean held=checked&&(cp.deny||cp.confiscate==2&&!cp.dropOverflow);
    boolean uncertain=!who.self&&(!b.entityTag.isEmpty()||!d.entityTag.isEmpty()||!f.entityTag.isEmpty()
        ||who.icon.is(FieldEmitters.TUNER.get()));
    return new Result(blocked||held,detect&&network.sensorMode==2,
        detect&&network.sensorMode==1&&!blocked&&!held,damage,card,checked,held,detect,uncertain);
  }
}

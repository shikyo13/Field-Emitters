# Getting started

## Recipes

| Item | Pattern | Ingredients |
| --- | --- | --- |
| Field Emitter | `C A C` / `G R G` / `I I I` | C copper ingot, A amethyst shard, G glass, R block of redstone, I iron ingot |
| Field Rail (4) | `I C I` / `A R A` / `I C I` | I iron ingot, C copper ingot, A amethyst shard, R redstone dust |
| Field Tuner | `_ A _` / `C G C` / `I R I` | A amethyst shard, C copper ingot, G glass pane, I iron ingot, R redstone dust |

All three items are in the Field Emitters creative tab. Emitters and rails need a pickaxe to be picked up again. Breaking any section of an emitter post removes the whole post and drops one Field Emitter.

## Build a perimeter

1. Place a Field Emitter on the ground. It needs five free blocks of height and stands as a five-block post.
2. Place more emitters up to 20 blocks away by default to the north, south, east or west of the first one. Each post links to the nearest post in each of the four directions, so four posts make a rectangle and a row of posts makes a wall.
3. The field between two posts follows the terrain. It steps up or down with the ground, up to four blocks per step, and is five blocks high above the ground at every point. A link fails when the ground between the posts rises or drops more than four blocks in one step, or when the far post stands more than four blocks above or below the path.
4. Feed Forge Energy into any post with a cable, generator or energy cell from another mod. Field Emitters ships no generator, and redstone switches fields but never powers them. Connected posts pool their stored energy, so one input can run the whole perimeter.

The field switches on as soon as enough energy is stored for one tick of operation and projects outward along each link from the same end every time, so detection output and storage stay put no matter which post you feed. Turn the whole perimeter off from any post with **Field: Off** on the Overview tab.

## Put a field on an airship

On Minecraft 1.21.1, the NeoForge and Fabric builds can attach fields to moving structures when Sable is installed. You can use Field Emitters without Sable on stationary builds.

1. Place both posts on the same deck and connect an onboard energy source. Check that the field turns on before you assemble the ship.
2. Use the Field Tuner to set the crossing rules. If the field protects a doorway, check who can enter and who can leave.
3. Assemble the ship with the Physics Assembler in Create: Aeronautics. The field moves and tilts with the deck. A blocked crossing produces an impact where the player touches the field, even if their head reaches it first.

## Seal an opening

Field Rails cover doorways, pits and shafts. See [Rails](Rails.md).

## Seal a room in Northstar Redux

On Forge 1.20.1 and NeoForge 1.21.1, a powered field holds oxygen in once it finishes forming.

1. Build a room with solid walls, a floor and a ceiling. Place a post on each side of the opening and power either post. Check that the field fills the entire opening.
2. Supply a Northstar Redux Oxygen Sealer inside the room with oxygen and rotational power. Its speed determines how large a space it can seal.
3. To let people walk through, open **Blocking** and clear **Players**. The oxygen seal works independently of **Keep rain out**.
4. Point an Oxygen Detector at the air inside the room. It should stay on as you walk through. If it turns off, check the field’s power, the sealer and any gaps.

A dome needs a sealed floor. A full sphere also covers the space underneath you. Switching the field off opens the seal the next time the sealer checks the room.

## Choose what passes

Right-click a post or rail with an empty hand or with the Field Tuner to open its controls. The Blocking tab picks the categories the field stops; the Sensor tab picks what it reports over redstone. See [Blocking filters](Filters.md) and [Detection and redstone](Detection.md).

The player who placed an emitter owns it. Other players need management permission or server operator access to change its settings. Invite managers under **Access → Field management**. With the default filters the owner passes through their own fields.

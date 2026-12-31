# Field Emitters resources and rendering

[Engineering index](index.md) · [Architecture](Architecture.drawio) · [Maintenance](Maintenance.md)

NeoForge ab96b8a5. Paths to assets and data below start at `src/main/resources`. The [mechanism guide](Mechanisms.md) covers mesh loading and movement. The following contracts connect the files in a resource pack to the code that consumes them.

## From placement to the static model

`HardwareAssembly.java:10-33` loads `assets/fieldemitters/mechanisms/timing.json:2-21` once from the classpath. The corner test precedes the general rail test because the corner is a rail subclass. The two rail clocks happen to agree, but their mesh names differ. A missing stream raises an error at initialization. There is no substitute clock for a missing clip.

| Hardware | Clip | Frames per second | Last frame | Placement ticks |
|---|---|---:|---:|---:|
| Post | field-emitter | 120 | 391 | 65 |
| Tower | dome-emitter | 140 | 505 | 72 |
| Straight rail | field-rail | 120 | 235 | 55 |
| Corner | corner-field-rail | 120 | 235 | 55 |

A rail reaches its last frame in about 1.96 seconds at the authored rate. Placement takes 55 ticks, or 2.75 seconds at 20 ticks per second. Deriving one duration from the other would change the handoff. Server age treats a future start as complete. Visible age clamps a negative difference to zero. Preassembly and the completion sentinel bypass animation. A difference around clock correction can therefore occur before any mesh is selected. See `HardwareAssembly.java:34-48`.

The post has five sections with active and inactive variants. The tower has seven and reuses middle sections. A straight rail rotates into six directions. A corner points at the straight rail model. None of these resource names by itself identifies the displayed mechanical mesh. See `assets/fieldemitters/blockstates/field_emitter.json:3-32`, `projection_tower.json:3-45`, `field_rail.json:3-48` and `corner_field_rail.json:2-6`.

`client/FieldClient.java:18-27,45-47,73-128` registers the item and block renderers and wraps baked states for all four devices. `client/HardwareBakedModel.java:26-44` supplies geometry through the model-data path for a present mesh and an unsided request. The legacy path returns no quads. A missing static device calls for checking the mesh and model data first. The corner inventory render explicitly selects the compact corner mesh in `client/MechanicalItemRenderer.java:12-20`. The air model in `blockstates/forcefield.json:1-2` says nothing about collision.

The tuner has a separate override chain. `client/MechanicalModel.java:31-43` divides the finish by eight. `models/item/field_tuner.json:1939-1976` uses thresholds 0.125 through 0.75 for steel, copper, ceramic, graphite, obsidian and weathered. An emitter finish of zero delegates to device preferences in `client/FieldVisuals.java:13-23`. A new finish requires keeping the numeric order, property registration and item models together.

## From a visible field to a frame

1. `client/FieldEffects.java:108-138` clears tracking after the sky pass, catches up after block entities and draws queued fields after weather so water cannot overwrite them. Removed emitters are skipped. The finalization path restores the matrix and optics state and clears the queue.
2. `client/FieldMaterial.java:23-37,61-93` selects the native shader only when registered and no shader pack is active. The native path uses a color write, a less-than-or-equal depth test and two-sided geometry. Material selection also depends on pattern in `FieldRenderer.java:105`, `RailRenderer.java:38` and `SphereRenderer.java:67`. Pattern 9 has a shell shader branch and separate planar circuit geometry in `FieldMaterial.java:254-284`, `PlanarDetails.java:39-58,280` and `shaders/core/membrane.fsh:196`.
3. `client/FieldOptics.java:17-81` can take one scene snapshot for the queue at quality 3, or at quality 4 with refraction enabled. A powered, visible, surviving emitter with pattern 4, 7, 10, 11 or 15 and squared distance to its bounds below 2,304 qualifies. A zero-sized target, missing depth or incompatible framebuffer bindings prevent the copy. Resizing replaces the target. The original binding is restored even on exit. The default quality is 2 in `FieldVisuals.java:8-19,25-40`.
4. `assets/fieldemitters/shaders/core/membrane.json:2-79` declares scene color and depth and initializes UseScene to zero. `membrane.fsh:280-307` rejects preview refraction and checks the sampled depth before bending the scene. A nearby qualifying device can cause a capture while another device in the same frame still shows no bend.

### Vertex data

`client/FieldMaterial.java:130-145,209-218` writes values decoded by `membrane.vsh:2-32` and `membrane.fsh:123-307,364-383`. A loader port that interprets these channels as ordinary lighting or normals will change the image.

| Channel | Meaning |
|---|---|
| Normal | Accent color |
| Overlay X | Sign selects hemisphere. Low ten magnitude bits encode biased incidence. Bits 10 through 14 hold opening. |
| Overlay Y | Seven hit bits, four front bits and four pressure bits |
| UV2 X | Low five bits select pattern. Masks 32 and 64 select shell and smooth facing. Detail starts at bit 7. Masks 512 and 1024 control near fade and surface. Intensity starts at bit 11. Mask 8192 marks preview. |
| UV2 Y | A 32,768-step phase over 1,280 ticks |

Useful checks include switching shader packs, resizing while refraction is active, comparing shell and flat circuits, observing water behind a field and crossing the phase wrap. These are source-derived cases. The game has not been run.

## Crafting, drops and optional equipment

The projection tower appears absent from `data/FieldLoot.java:29-39` if only generated output is considered. The hand-authored `data/fieldemitters/loot_table/blocks/projection_tower.json:1` supplies one unconditional roll for the tower. A second generated definition would target the same resource. The recipe uses three emitters, a redstone block and a netherite ingot. Recipe discovery accepts possession of an emitter or the existing recipe unlock. See `data/fieldemitters/recipe/projection_tower.json:4-23` and `advancement/recipes/misc/projection_tower.json:4-31`.

Badge and holder recipes produce one item each. Paper and leather respectively trigger discovery. See `recipe/access_badge.json:4-20`, `recipe/badge_holder.json:4-20` and the matching advancement files at lines 4-31. Curios adds two slots to the existing count for players. The tuner, badge and holder join the item tag. See `data/fieldemitters/curios/entities/player.json:2-7`, `curios/slots/curio.json:2-3`, `data/curios/tags/item/curio.json:2-6` and the optional dependency in `src/main/templates/META-INF/neoforge.mods.toml:36-44`.

The dragon and wither immunity tags in `data/minecraft/tags/block` both omit the corner at line 1. The mining tag covers all four devices in `data/FieldBlockTags.java:19-22`. The corner inherits a player-only destruction check from `CornerRailBlock.java:17` and `RailBlock.java:32`. Actual boss damage remains unverified. A check must distinguish tag-only destruction from a path that calls the block hook.

Assembly sounds and adjustments use distance 16 and passage uses 8 in `assets/fieldemitters/sounds.json:2-46`. Keep the recording notices and mix changes in `META-INF/fieldemitters-sound-credits.txt:1-18` with redistributed audio. `TEMPLATE_LICENSE.txt:3-16` covers the starter template.

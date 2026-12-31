# Field Emitters 1.6.12 interactions and projection towers

[Engineering index](index.md) · [Architecture](Architecture.drawio) · [Checkpoint behavior](Checkpoints.md)

## Server interaction checks

The five [loader variants](Loader-variants.md) share the reach, placement, boat and mount hooks. These additions are absent from the earlier NeoForge `b4df36bd` tree. The server setting `fields.protectInteractions` defaults to true. Disabling it restores the earlier interaction behavior. It does not disable ordinary field collision. The distinction matters for custom placement and moving structures.

| Action | Point checked from the player's eyes | Result of an obstructed path |
|---|---|---|
| Start mining | Center of the loaded block, for START_DESTROY_BLOCK only | Send the authoritative block update and cancel the start |
| Finish destruction | Center of the block again | Return false, including when passage changed during mining |
| Use an item on a block | Exact hit location | Resynchronize the open container and return FAIL |
| Place a block | Center of the placement context's clicked position | Resynchronize the open container and return false |
| Use a boat item | Block hit from the player view trace with fluid mode ANY | Resynchronize the open container and return failure with the item in hand |
| Start riding | Vehicle bounding-box center for a nonforced server player mount | Return false |

Sources are `mixin/FieldReachMixin.java:24-51`, `FieldPlacementMixin.java:13-25`, `FieldBoatMixin.java:18-33` and `FieldMountMixin.java:10-18` under the same mixin directory. Registration is in `fieldemitters.mixins.json`. The checks cover these call sites. They do not imply coverage of every bucket, moving structure or special tool.

## Segment and collision selection

1. `FieldReach.blocked` returns without a field veto for spectators or a disabled setting. A nonfinite squared distance yields a veto. A finite segment longer than 256 blocks returns to ordinary game validation. This bound limits traversal work and grants no additional reach. Exactly 256 blocks is still examined.
2. The scan skips unloaded positions. A field cell needs a loaded source and a live emitter. A rail tests its own collision and the other network members so that an aperture can be owned elsewhere.
3. On a miss, `FieldGaps.blocksReach` checks the stationary gap index. Moving entries, disjoint bounds, unloaded sources and missing emitters are skipped. The bounds use an eye-to-target box inflated by 0.000001. A traversed position must belong to that gap set.
4. Both paths use `FieldReach.crosses`. The source must be powered and present. The field computes a player-specific shape using the center of the player's bounding box. The segment to clip starts at the eye. These two points have different roles. An empty or missed collision shape leaves the operation to the game.

See `FieldReach.java:12-42`, `FieldGaps.java:29-45`, `FieldBlock.java:164-195` and architecture tabs 51–52.

## Riding, credentials and scripts

An independent entity is stopped by the barrier or the inventory checkpoint. A mounted group includes the root vehicle and every indirect passenger. A checkpoint hold on any member wins before ordinary group passes. If nobody matches the blocking rule the group passes. Otherwise a qualifying card or explicitly permitted rider can carry the group through. Merely falling outside a category does not grant that permission. Owner exemption, matching excluded targets and the legacy listed-player mode take different paths in `FieldBlock.java:109-162`.

The resulting default is passed to `FieldAutomation.passage`. A valid cached decision has priority. Without one, an interested server listener can allow or deny the passage. Other event types cannot change access. Nested dispatch is suppressed by a thread-local guard. A runtime exception is logged and the guard is cleared in finally. The event object can already contain a decision when a listener fails.

Every five ticks, a powered emitter with an interested passage listener evaluates nearby players within 48 blocks in emitter-local coordinates. For each direction it combines the emitter's default barrier and checkpoint response, then saves explicit decisions in per-player Allow and Deny bit masks. The expiration is the current tick plus 15. A changed table synchronizes. A clock at or beyond expiration is a cache miss. The lookup checks deny before allow. Visual activity reads this cache or the direct rules without a second dispatch. See `ScriptPassage.java:9-49`, `FieldAutomation.java:36-71` and `FieldActivity.java:20-26`.

## Projection towers

The dome and sphere selector clamps the radius to 8 through 32 blocks, defaults to 12 and advances in steps of two. The previous upper limit was 24. The sphere center is the base position plus (0.5, 0, 0.5). A full sphere must fit between the world's build limits. A dome needs the upper bound and its shell can extend four blocks below the base. Positions below the build floor are omitted. The loaded check samples a square in 16-block steps and explicitly checks its positive edges and last corner.

Shell offsets are cached by radius and dome mode. The rebuild requires an enabled and loaded tower that is powered or still within shutdown. It clips dome positions to terrain, handles vegetation, updates projected cells and stationary gaps and releases obsolete cells. The collision shape uses a radius-specific cache and quarter-block subdivisions. It requires power and 80 ticks since transition. Dome terrain further clips that shape.

Power uses an area estimate independent of how many cells survive the terrain clip. A full sphere uses round(4πr²). A dome uses round(2πr²) + round(2πr × 4). The terms round separately before multiplication by the configured price. Demand is capped at the maximum signed integer.

| Radius in blocks | Full sphere at 2 FE per cell per tick | Dome at 2 FE per cell per tick |
|---:|---:|---:|
| 8 | 1,608 FE/t | 1,206 FE/t |
| 12 | 3,620 FE/t | 2,414 FE/t |
| 24 | 14,476 FE/t | 8,444 FE/t |
| 32 | 25,736 FE/t | 14,476 FE/t |

For radius 32, both shapes can require more than a single default 10,000 FE transfer. Internal consumption can draw beyond that transfer size from energy already stored. Long-term operation depends on replenishment. Rendering quality and view distance do not reduce this demand.

Sources are `SphereField.java:12-119,121-165`, `client/ControlScreen.java:868-879`, `FieldNetwork.java:265-306` and `EmitterEnergyStorage.java:9-33`. [Operation](Operations.md) covers ordinary post and rail activation. [Resources](Resources.md) covers hardware timing.

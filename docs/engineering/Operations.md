# Field Emitters 1.6.12 operations

[Documentation index](index.md) · [Network state](Network.md) · [Configuration and build](Build.md)

The NeoForge source at ab96b8a5 distinguishes an enabled network, an active emitter and a formed cell. A running status can appear before a particular cell blocks motion. The location of a fault depends on which of those steps succeeded.

## From placement to a running field

Two posts eight blocks apart on one axis, five free blocks above each and an FE supply at one post form the first example in `lang/en_us.json:582-586`. The example assumes compatible ownership, loaded chunks and terrain. A tower can stand alone. An ordinary post cannot, even at zero cost.

1. `FieldEmitters.java:106-141` registers the configuration, requests, blocks, energy capability and level tick listener. Energy access returns the same store for any queried side. `FieldNetwork.add` records the position and marks the level for a rebuild. Removal and re-enabling can also invalidate it (`FieldNetwork.java:16-30`).
2. `FieldNetwork.tick` runs after a server level tick. With no loaded emitters it refreshes the managed directory every tenth tick and returns. With emitters, it restores card credentials and corrects timestamps ahead of the world clock. The old values could otherwise delay formation and suppress impacts after a structure copy. Simulation processes tower and impact effects, script passage, activity, sensor, damage and checkpoint **before** the new power decision. Full synchronization occurs every 20 ticks, with changed activity sent separately between updates (`FieldNetwork.java:227-257,321-326`).
3. A dirty level rebuilds on that tick. The periodic rebuild runs every tenth tick. For posts, `nearest` filters by common owner, cardinal alignment, maximum distance and at most eight blocks of height difference. Shorter horizontal distance wins, then smaller height difference. `neighbors` requires both ends to select each other and a viable ground trace both ways. This keeps traversal consistent when posts are stacked. A closer unsuitable choice can therefore prevent a link to a farther post. Rails use separate selection. Towers leave this search immediately (`FieldNetwork.java:97-138`).
4. `rebuild` assigns a span to one end. For straight links the charge per tick is the sum of length adjusted by one, multiplied by height, width and price per cell. Posts subtract one, rails add one. For a single post link of length eight, height five and width one at the default two FE, the result is 70 FE per tick. Towers use their own rebuild path (`FieldNetwork.java:405-452`).
5. The server visits each group once. It sums all demand and capacity but counts stored energy only at enabled members. Mode zero accepts either input state. Mode one needs a signal at any member. Other modes require no signal. At least one enabled, assembled device must have a loaded tower field, a rail link or a post span longer than one. Only a qualifying group with enough energy consumes the demand. The stored-energy figure copied to the status record is the sample **before** that debit (`FieldNetwork.java:258-305`).
6. After rail timing updates, each member needs group power, its own enabled flag and assembly readiness to become active. A transition emits `powerChanged`, synchronizes the member, updates lighting and invokes the power sound. A changed group sends a group update (`FieldNetwork.java:292-317`). A cell can still be in formation.

## Diagnosis from the Overview screen

The first matching branch in `FieldNetwork.tick` wins. English messages are in `en_us.json:186-190,479-485`.

| Result | Deciding condition | Recovery or next observation |
|---|---|---|
| Field switched off | Member disabled | Apply the intended enabled state. Re-enabling can require a new topology pass. |
| No field connection | No qualifying assembled member | Check chunk registration, both selections, heights, traces and matching owners before adding energy. |
| Not enough energy | Enabled stores below total demand | Compare required FE per tick with replenishment and stored energy. A redstone problem can remain hidden until this condition clears. |
| Waiting for redstone ON or OFF | Required input absent or prohibited input present | Inspect the whole group and the selected faces. Any-side mode excludes the sensor output. Single-side mode reads the selected face directly. |
| Field running | All prior status checks passed | Check the particular member's assembly, then the cell arrival time, blocking rule and [checkpoint](Checkpoints.md). |

The signal rule is in `FieldNetwork.java:722-732`. The enclosure test requires at least four posts, each with at least two neighbors (`FieldNetwork.java:347,396-404`). The three-post advice in `docs/wiki/Filters.md:11` is incorrect for this revision.

## Weather and projection

`FieldShelter.update` publishes a replacement list of weak references for powered stationary rails and towers with shelter enabled. `surface` rechecks the level and live emitter. A tower needs a formed shell above the column. A horizontal rail needs a column inside a link and enough time for that tile. A vertical rail offers no roof. The roof height must exceed the underlying surface (`FieldShelter.java:16-61`).

For a selected planar formation, `RailActivation.arrivalTicks` subtracts prior progress, scales by duration and rounds up. `ProjectionArrival.at` uses halfway for non-travelling effects. For travelling effects it caches a panel, samples four offsets per cell and bisects the interval eight times for mean coverage of at least one half. Default rails use symmetric or linear progress instead (`RailActivation.java:60-66`, `ProjectionArrival.java:8-17,28-54,66-70`). The flat-field tooltip and wiki claim completion is required for all six effects. That is too broad. The [tower](Interactions.md) follows a separate 80-tick path (`client/ControlHelp.java:91-96`, `en_us.json:290,306`, `de_de.json:307`, `docs/wiki/Access-and-Projection.md:93`).

Rain and snow each require their own hook. `mixin/FieldRainMixin.java:11-17` suppresses a positive rain response. `FieldSnowMixin.java:13-22` gates server snow placement. `WeatherRendererMixin.java:16-54` handles client precipitation, splash height and particles. Its optional injections can match nothing. A dry server with visible rain warrants checking client hook targets before changing shelter logic.

## Change locations

| Change | Primary code | Related code | Acceptance case |
|---|---|---|---|
| Link selection | FieldNetwork.nearest and neighbors, 101-138 | FieldConfig.java:40-49 and FieldNetwork.inward, 140-159 | Stacked endpoints, reversed traversal and a concave perimeter |
| Energy status | FieldNetwork.tick, 265-305 | FieldNetwork.rebuild, 443-452 | One disabled store, an absent signal and energy exactly equal to demand |
| Roof arrival | FieldShelter.surface, 38-61 | RailActivation.arrivalTicks and ProjectionArrival.at | Two tiles with different arrival times, then power loss during construction |
| Direction help | client/ControlTab.wordingKey, 35-45 | ControlScreen.java:574,599,724-726 and SetupScreen.java:467-476 | Blocking, Sensor and Damage in both shared and single-direction modes |

The current NeoForge catalogues have separate keys per purpose. The [localization guide](Localization.md) documents the earlier missing keys, the current caller and remaining differences across loaders. The legacy type list chooses block.listed for mode one and allow.unlisted for the other nonzero blocking mode (`TypeListScreen.modeLabel:65-81`).

The [maintenance guide](Maintenance.md) gives the related acceptance cases. The current radius limits, storage cost and interaction checks appear in [Interactions](Interactions.md).

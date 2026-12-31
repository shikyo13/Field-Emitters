# Field Emitters on Forge 1.20.1

[Project index](index.md) · [NeoForge build](Build.md) · [Checkpoint behavior](Checkpoints.md)

Forge 1.20.1 source at `a5e73367` declares 1.6.12. It retains the registration, networking, inventory, filter and rendering behavior described here from `144059c1`. The later changes add the [32-block radius and interaction checks](Interactions.md). The [loader guide](Loader-variants.md) distinguishes source settings from the stable 1.6.11 upgrade.

## Build and installation

The build uses JDK 17, LegacyForge ModDev 2.0.141, Foojay resolver 0.9.0 and Forge 47.4.10. The declared game range starts at 1.20.1 and ends before 1.20.2. The Forge range ends before 48. A sibling ZeroMods-Core checkout supplies `:forge-1.20.1` through dependency substitution. The nested Core artifact prefers 0.1.6 and allows versions from 0.1.6 up to but excluding 0.2.0. Its production mapping is SRG. A working development classpath cannot establish the nested production mapping. Record both source revisions when comparing builds.

The wrapper invocation in the README is `./gradlew build` with output under `build/libs/`. Metadata comes from `src/main/templates`. The archive removes file timestamps, orders entries reproducibly, includes the license and supplies the version the tuner displays. A development classpath can yield an empty version. Replace the corresponding mod file on the server and clients together. Rollback requires the earlier mod files plus the matching world and configuration backup.

| Build input | Use | Source |
|---|---|---|
| Toolchain, game and loader | Java 17 and Forge client and headless server runs | `gradle.properties:5-16`, `settings.gradle:1-14`, `build.gradle:1-19` |
| Core, metadata and archive | Sibling substitution, bundled adapter, mappings and version | `build.gradle:22-61,69-80`, `FieldEmitters.java:18-25` |
| Curios API 5.14.1+1.20.1 | Optional equipment registration and carried items | `build.gradle:64-65`, `FieldEmitters.java:120-122`, `BadgeAccess.java:203-209` |
| Mixin processor 0.8.5 and MixinExtras 0.5.5 | Movement hook remapping, refmap and nested Forge runtime | `build.gradle:82-95` |
| Northstar Redux EdDubVYd, KubeJS hVR2xUSr, Rhino uNALdylI | Compile-only with transitive resolution disabled. The block factory checks Northstar presence. | `build.gradle:97-103`, `FieldBlock.java:22-26` |

## Documentation corrections

- `CONTRIBUTING.md:5-7` and `.github/ISSUE_TEMPLATE/bug_report.yml:8-12` ask for NeoForge. The issue record for this port needs the actual Forge version, game, mod version, pack or energy source and reproduction. Registry and save IDs must remain stable.
- The contribution guide's regeneration instruction applies to the data-producing branches. `README.md:82-90` says the 1.20.1 port uses converted data. `build.gradle:14-19` declares client and server runs and includes the generated directory. It declares no data run. Keep converted data under version control. Check packaging separately from gameplay.
- `docs/wiki/Configuration.md:17-26` names the world server configuration and the global client file. The latter also has quality, detail, weather, finish, refraction, movement and quiet crossing options in `FieldConfig.java:47-70`. Defaults and ranges match the [NeoForge configuration](Build.md). The Forge registration is in `FieldEmitters.java:107-112`.
- `CHANGELOG.md:5` describes both ends counting. `FieldSensor.receiver:21-27` forwards to a loaded far post only when it owns no outgoing link. `FieldSensor.tick:143-158` records a crossing locally and at that optional receiver. The middle post in a chain may therefore give a different result from the free end of a single span.
- The transfer limit in `docs/wiki/Configuration.md:11` is described per tick. `EmitterEntity.java:113-136` exposes one energy store on all sides. `EmitterEnergyStorage.java:9-32` delegates cable calls to Forge with no local per-tick accumulator. Internal consumption bypasses that rate. Multiple calls in one tick require a dependency or runtime check before relying on an aggregate cap.

## From a post to a working span

`EmitterBlock.getStateForPlacement:47-52` rejects a blocked five-cell column or the build ceiling. Server placement creates four upper sections and puts ownership, placement time and pending adoption on the base at lines 54-65. The base registers on load and on its server ticker. A newly registered position marks topology dirty. A ticking chunk can precede block entity registration. The simulation defers the saved group if its root or partner is still waiting. See `EmitterEntity.java:560-564`, `EmitterBlock.java:93-102` and `FieldNetwork.java:27-30,61-95`.

At the end of the server level tick, current activity, sensing, damage and checkpoint work precede reconstruction. Reconstruction runs on a dirty topology or every tenth tick. Mutual cardinal neighbors need the same owner, at most eight blocks of end height difference and a viable ground trace in both directions. Each step tries full faces from four up to four down before accepting other collision. The lesser packed position owns the link. This ordering is independent of which end received energy. See `FieldNetwork.java:101-137,161-224,227-258,359-378,416-453`.

The power pass sums demand, counts stored energy on enabled members and evaluates the input mode. Even with a zero rate it needs a ready span or loaded tower. The reported energy snapshot precedes consumption. Status distinguishes disabled, no connected field, insufficient energy, wrong signal and running, in that order. A power change emits an event, updates lighting and sound and sends grouped updates. One tracking player can receive several bundles when the member count exceeds 4,096. See `FieldNetwork.java:259-319,722-730` and `FieldGroupUpdates.java:10-28`.

## A crossing at the crest of a hill

A reproducible geometry for source comparison has relative heights 0, 4, 8, 4 and 0 along a four-block link. Each step fits the trace in `FieldNetwork.java:201-224`. The five-block wall at the center starts eight blocks above the ends. The following observations assume a powered, formed span and an entity standing on the crest.

| Path | Candidate selection | Consequence |
|---|---|---|
| Damage | `FieldDamage.tick:26-32,40-55` expands the vertical interval to minimum ground through maximum ground plus five. | A matching entity can reach the per-cell damage test. |
| Checkpoint | `EmitterEntity.Link.box:232-243` uses the endpoints. `FieldCheckpoint.tick:124-144` inflates by 0.8. | The query ends at 5.8. A player whose feet are at 8 never reaches inventory processing. |
| Detection | `FieldSensor.tick:64-96` inflates by three and checks the unexpanded non-normal axes again. | The second test excludes an entity wholly above the endpoint wall even where the local ground matches. |
| Impact | `FieldNetwork.impacts:636-662` uses endpoint heights before the terrain comparison. | A matching collision can lack the expected contact effect. |

The narrow tests cannot restore an entity lost during initial selection. A shared vertical extent calculation belongs on the link. Keep each caller's range along the normal, rail geometry and formed-cell check. Compare a level span, the crest, an inverted valley and a vertical rail. Check the inventory, both lamps, the damage interval and the visible impact independently.

## Typed player exceptions and manager permissions

The exception editor in `client/ControlScreen.categoryListControls:598-607` opens `TargetEntryScreen` for the selected include or exclude column. The first eight online profiles have direct buttons. A valid tuner sample also supplies the ID directly. Both paths call add, validate the target, enforce the list limit and record the draft change. A typed name or UUID takes a different route.

1. `client/TargetEntryScreen.java:47-58,62-93` allocates a sequence number, records the start time, sends a player lookup and disables Add. The generic text box accepts 128 characters while `PlayerLookup.Request:21-31` writes at most 36. Apply the UUID bound to player input without shortening registry IDs for the other kinds.
2. `PlayerLookup.lookup:72-144` checks the loaded editable emitter and requires a tuner or a position within 12 blocks. A lookup sets a 20-tick delay before parsing. A canonical UUID resolves directly, with a name if online. A valid account name first searches the online list. The asynchronous profile cache returns to the server thread at lines 145-175 and discards the answer after disconnection or loss of access.
3. The client routes the result through `FieldClient.setup:24-30`. `PlayerListScreen.receive:216-231` accepts only its own screen. `ManagementScreen.lookup:174-185` accepts only the manager screen. Neither calls `TargetEntryScreen.receive:95-101`. Even a successful server result leaves the typed exception pending until the ten-second timeout at `TargetEntryScreen.java:102` and `ScreenMetrics.java:33`.
4. The NeoForge branch at ab96b8a5 already forwards to the target editor first in `client/PlayerListScreen.java:216-219`. Keep the active screen and pending number checks. Compare a name, a UUID, an online button, a late reply after navigation and a full list. Successful resolution followed by capacity rejection also needs to restore Add. See the [editor notes](Editor.md).

For a manager invitation, lookup completion starts another operation. `ManagementScreen.java:154-198` resets pending before requesting action 2. `ManagementPackets.java:61-85` checks permission and range again. The owner or a level-two operator can change membership, up to 64 managers, in `ManagementAccess.java:16-28,43-63`. The state reply matches position only. A dropped update has no remaining lookup timer. Reopening requests the authoritative list with action -1. Verify membership there before another attempt.

## Saving edits and recovering after a missing reply

The editor keeps a baseline, the desired state at send time and the current working draft. Opening a filter can convert a legacy rule for display. `client/ControlEditSession.storedForms:90-115` restores the original saved form when that conversion is the only difference. Selecting a link captures the endpoint position, placement time and network context. A new block in the same position can change that context. See `ControlEdits.java:17-40`.

- `client/ControlScreen.java:996-1059` polls after 20 ticks only with a clean valid draft, no pending text or busy request and no focused text box. Device-only changes save locally. World changes require a valid, supported, permitted edit. A combined edit saves local preferences upon successful refresh at lines 1084-1103.
- `client/ControlEditSession.java:30-87` matches both session and sequence. It removes a timed-out request after ten seconds when busy state is checked. It permits a poll after timeout and blocks another write. A dirty draft prevents the automatic poll. A lost reply leaves the actual server outcome unknown. Preserve pending values before discarding the draft or reopening to inspect server state.
- `ControlEdits.handle:42-103` remembers up to 32 sessions per player, rejects repeated sequence numbers, checks source and endpoint access, compares scope, answers polls, checks locked presets and then checks override status. Returning to inherited settings requires the full expected baseline. Both ends lose the override and cached passages.
- `ControlEdits.java:104-163` validates merged controls by serialization, filter checks and color range. Link writes cannot change color or activation or reset counters. Network writes select editable members, clear passage state and optionally reset detection history. The reply carries the identifiers, status and, when available, current scope, override, snapshot, shared settings and revision.
- `client/ControlEditSession.acknowledge:119-142` reapplies differences made since sending onto the returned snapshot. A scope change selects the authoritative baseline. A reply without a snapshot reports conflict without refreshing. The draft returned after a conflict may differ from the submission. Confirm the selected target before reapplying.

Card issuance has a separate lifetime. `client/CardScreen.java:182-241` identifies an issued badge through a translation key and group at the same position. A matching success can enable a group in the draft. Issuance already changed the held item on the server in `AccessPackets.java:136-179`. Discarding the draft does not revoke the badge. The reply has no request number to distinguish two attempts for the same group. Check the held badge after a timeout before attempting to issue another.

## Forge message order and dispatch

The channel is `fieldemitters:main`. Both peers require protocol string `3`. The registrar passes each codec, handler and direction to Forge with a single incrementing integer. Both directions draw from the same counter. The numeric IDs below follow from registration order in `FieldEmitters.java:113-118` and `network/ForgeNetworkRegistrar.java:12-34`. They are independent of an edit session, a lookup sequence or the mod version shown in the tuner.

| ID | Payload and receiving side | Action and source |
|---|---|---|
| 0 | Rename → server | Require tuner, loaded seed and edit access. Strip whitespace and reject control and section-sign characters. Rename and synchronize each editable member. Reply with remote action 2. `FieldControls.java:228-274` |
| 1, 2 | RemoteRequest → server, RemoteData → client | Dispatch the operation with the sending player. Deliver the result through the installed client callback. `FieldControls.java:275-282` |
| 3 | Update → server | Queue the control transaction described above. `FieldControls.java:283-292` |
| 4 | FizzleNotice → client | Deliver the affected entity ID. `FizzleNotice.java:16-17` |
| 5, 6 | PlayerLookup.Request → server, Result → client | Resolve a profile and deliver the response to the client dispatcher. Screen routing can still lose it. `PlayerLookup.java:62-70` |
| 7, 8, 9 | AccessPackets.Result and Grants → client, Request → server | Report the card operation separately from the grant snapshot. Clear cached grants before loading the replacement. A null snapshot leaves an empty cache. Invalid UUID entries are ignored individually. `AccessPackets.java:84-112` |
| 10, 11 | ManagementPackets.State → client, Request → server | Return the membership view or queue the permission request. `ManagementPackets.java:50-61` |

Each handler schedules work. The registrar marks the packet handled after invoking the handler. That flag provides no evidence that the scheduled operation succeeded or that an editor received the reply. A registration inserted before the lookup pair renumbers both the pair and every later message. A change to the wire format needs a compatibility decision at the channel as well as matching registration and codecs on both ends. Check a mixed installation at connection time and a matched installation through the final screen update.

## Projection and the first solid cell

The wall and rail paths can affect movement before the picture finishes forming. `FieldBlock.formedAt:159-169` projects the position along the link, tests membership and compares elapsed game ticks with the threshold for that cell. Posts exclude both endpoints. Rails include them. For posts the row follows the terrain under the cell. Rails take the transverse index. See `EmitterEntity.formationTicks:29-39`.

For a selected planar projection on posts, the threshold is the ceiling of arrival fraction times the full duration. A traveling pattern samples four points at quarter-block offsets and averages their coverage. Eight bisections locate the first half-covered interval. The resulting array is cached by formation, length, width, rail flag and orientation. The plasma dissolve uses half duration. Rails with formation zero take a separate symmetric or linear path. Rails resuming a transition subtract progress already made and clamp the remaining fraction at zero before multiplying and rounding up. See `ProjectionArrival.java:8-71` and `RailActivation.arrivalTicks:60-66`.

A visible join can change the frame used to draw the pattern. `client/RailRenderer.projectionFrame:206-225` expands a one-wide strip over matching neighbors. `joined:228-249` checks power, visibility, color, pattern, formation, animation, accent and the offset counterpart and orientation. The server computes arrival with each link's own width. Compare three adjacent strips against one isolated strip with a center-out pattern. Record the first visible and first impassable tick at the center and both outside edges. Repeat with one mismatching accent. The frame difference is verified in source. Its visible effect remains unmeasured.

## Localization by branch

`client/SetupScreen.java:316-322,400-410,460-464` uses the generic reset prompt without a title and selects closedRules, sharedRules, followsRules or ownRules. `client/ControlScreen.java:598-600` passes the exclusion label to category_help. The [NeoForge wording](Localization.md) uses purpose-specific keys instead. Porting only the language files would break the agreement between caller and translation.

The English, German and Spanish resources under `src/main/resources/assets/fieldemitters/lang` need the following behavior checks. They are separate from key and argument checks.

| Help line | What actually determines the result | Change and verification |
|---|---|---|
| 307, formation | Per-cell threshold for projected spans, as above. | Distinguish a span from a tower. Compare two cells along a traveling projection during formation. |
| 316, reset | `ControlEdits.java:124-143` clears crossings and the last detection. `FieldSensor.java:14,167-176` keeps an active pulse until expiry while the power, monitoring and pulse mode remain valid. | Reset during a long pulse. Check the counter, last detection and lamp separately. |
| 507, missing confirmation | The timeout notice is set before the polling conditions at `client/ControlScreen.java:996-1010`. A dirty draft prevents polling. | Report an unknown outcome until the server answers. Compare a clean draft and a changed draft with a delayed answer. |
| 675, plants | `FieldVegetation.release:116-160` drops both halves if the partner space is obstructed, drops individual displaced column segments and destroys unsupported restored blocks with drops. | Distinguish normal replacement from resource drops. Test a free cell, a newly occupied upper half and removed soil. |

## Other change locations

| Change | Source and effect | Verification case |
|---|---|---|
| Relative checkpoint rules | `FieldCheckpoint.blocks:33-43` receives inward. `process:46-56,156-160` uses only movement. The common `CheckpointSettings.java:28-35` selects the overload. | Cross both ways with a relative inward-only rule. Compare actual inventory with the hold. |
| Storage choice | `FieldCheckpoint.java:74-115` checks an opposite non-rail post only when the first handler is absent. Committed insertions and successful world drops determine deductions. | Contrast a full first handler with a missing first handler. |
| Badge movement | `BadgeHolderItem.java:42-54,60-72` preserves an insertion remainder in the slot path. The cursor path removes before observing whether the cursor accepted it. | Compare rejected cursor assignment and rejected slot insertion. |
| Preset interchange | `EntityFilter.java:240-245` saves typed target lists. `FieldPresets.java:98-113,165-187` exports compounds but accepts objects only for PlayerList. | Export a typed exception and reload it beside a plain player list. |
| Color change | `EmitterEntity.java:292-299,515-523` varies the server count for a tower. Client tint refresh always visits five positions. | Observe upper tower sections and a rail below another device after a color-only change. |

These checks apply to this loader. [Maintenance](Maintenance.md) identifies the additional cases for current development changes.

# Drafts, local settings and replies

[Engineering index](index.md) · [Architecture](Architecture.drawio) · [Maintenance](Maintenance.md)

## Change history

The NeoForge editor at ab96b8a5 copies the control state through its serialized form. A history entry holds the controls, color, enabled state, counter reset request and a copy of the local device settings. A changed snapshot pushes the former state onto a 24-entry undo stack and clears redo. Undo and redo restore the entire snapshot, then recompute the section mask. Unknown control keys default to appearance. The comparison iterates the new keys, so absence is significant if a future serializer omits earlier values. See `client/RuleDraft.java:13-104`.

Device changes are separate from world changes. Local preferences include quality, detail, weather budget, inventory finish, refraction, motion, quiet crossings and guides. Saving starts with the current configuration and replaces only keys edited since the initial snapshot. Concurrent edits to a different key survive. The editor wins a simultaneous change to the same key. See `LocalPreferences.java:8-33`.

## Portable setup files

Eight slots use `config/fieldemitters/setups/setup-1.json` through `setup-8.json`. The read limit is 8,192 bytes. Schema version 1 requires a nonblank name up to 32 characters and a positive section mask at most 31. The name input allows 28 characters. A missing ImpactEffects property defaults to enabled. Unreadable files remain present and distinct from empty slots. The slot transfer runs against a test draft before the entry becomes available.

| Bit | Section | Portable content |
|---|---|---|
| 1 | Barrier | Groups, age, directions, frame, crossing sense and owner exemption |
| 2 | Sensor | Same filter fields plus mode, counting, pulse duration and output face |
| 4 | Damage | Same filter fields plus enabled state, amount, interval and fizzle |
| 8 | Sound | General and event switches, style and passage sound |
| 16 | Appearance | Visibility, light, animation, pattern, palette, color, formation, projection, finish and effects |

Loading intersects saved sections with requested and allowed sections. Links accept only the first three filter sections, without sensor-wide fields or fizzle. A conflicting output face is skipped. A new export uses an allowlist. Rename copies the object and drops Flow, so unknown fields can survive rename. The writer stages the JSON beside the destination and falls back to ordinary replacement if atomic movement is unavailable. See `RuleShelf.java:12-50,52-124` and `SetupScreen.java:578-639`. World presets have a [different format](Presets.md).

## Reply lifecycle

Management and player-list screens allocate request numbers from a common counter. A new screen does not start over at the first request number. The sequence wraps to zero after the maximum positive integer. An inactive request uses a negative sentinel. The name lookup deadline is ten seconds. Manager mutation is a separate message. A successful lookup clears its pending ID before sending the UUID, leaving no remaining timeout if confirmation is lost. The state reply checks screen and position. See `PlayerLookupSequence.java:5-13`, `ScreenMetrics.java:31-33`, `ManagementScreen.java:93-108,154-198` and `PlayerListScreen.java:185-242`.

The target editor shares the same sequence. This dispatch path is specific to NeoForge. The [loader guide](Loader-variants.md) covers the missing target-entry forwarding in the comparable Forge and Fabric versions. A sample comes from the first valid tuner in hand or inventory. A player sample becomes a player rule. A typed player name starts a lookup, while clicking an online player supplies the identity immediately. The client passes a reply to the player-list handler and the manager handler. The former first gives the target editor a chance to claim it. A matching active editor clears the pending number, validates the result and checks the selected list capacity before applying. A late result after timeout or navigation cannot add an entry to a different editor with a different request number. See `client/FieldClient.java:35-41`, `PlayerListScreen.java:216-232` and `TargetEntryScreen.java:50-58,62-104`.

There is a retry case on a full list. The pending view disabled Add at line 50. A successful lookup clears the pending number at line 98, but a new entry rejected at line 93 returns without rebuilding that button. Compare with a server error at line 99, which does rebuild. A kind change rebuilds the widgets at line 44. Verify the Add state after each path in the game.

The remote directory debounces renames for 350 ms and flushes them before navigation or close. It edits the displayed name before receiving confirmation. Directory and detail replies can replace the current view without correlating a screen-opening request. See `RemoteScreen.java:30-73,93-115,157-169,183-243`. A comparison should cover a delayed reply after closing the directory, a denied rename and a dropped management state.

## Simulation boundary

The local player path checks actual player rules and contraband. Other actors use example groups, copied offhand cargo and simulated identities. Their scoreboard tags are always false. The projected hold condition does not simulate available storage. Pulse mode requires detection without blocking or a checkpoint hold. Touch mode only requires detection. A simulated result cannot confirm an inventory transfer. In this revision, the opposite-side hint first tests barrierCovers for the selected direction. Only if uncovered does it inspect the opposite effective rule and its groups. A side-specific override can therefore change the explanation. See `RuleProbe.java:16-37,43-88,103-134` and `SetupScreen.java:242-267`.

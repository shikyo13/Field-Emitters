# Field Emitters network state

[Engineering index](index.md) · [Architecture](Architecture.drawio) · [Maintenance](Maintenance.md)

## Membership and placement

The NeoForge adapter at ab96b8a5 handles three separate identifiers. The emitter ID follows one projector. A managed network ID groups persistent membership. The physical root is the least packed position in the current connected group. It can differ from the oldest editable member displayed by remote controls. A historical anchor can remain visible after the original block disappears.

FieldNetwork.java:61-95 prunes unavailable chunks from the active set and defers groups while saved partners wait for a ticking chunk or registration. ManagedFields.java:13-63 resolves identities before asking Core to reconcile components. A missing emitter in a loaded chunk counts as an observation. A present emitter that has not registered does not count as a removal. Network membership retains unloaded nodes.

FieldNetwork.java:358-377,405-428 chooses a stable root and assigns a span to the lesser packed endpoint. FieldControls.java:113-136 sorts editable members by placement time, then packed position. The Core ManagedNetwork.java:33-42 anchor is historical.

## Saved data

| Dimension data | Representation | Retention |
|---|---|---|
| fieldemitters_core_networks | Core directory, ownership, management, settings reference | Observed components and unloaded members |
| fieldemitters_emitter_ids | Positions plus paired UUID halves | Positions present in the complete directory |
| fieldemitters_network_settings | Sorted Key and Value records for content-addressed settings | References held by any current network |

EmitterIdentities.java:41-82 migrates old member lists only for existing network nodes. The legacy text is emptied after a successful parse. EmitterIdentityData.java:18-59 stores positions independently from network names. NetworkSettingsData.java:11-69 stores copies so that a split can retain one settings key on each side. NetworkSettings.java:32-60,96-116 normalizes the older controls and resolves competing saved copies by greater revision, then lower packed origin. The 4,096 character Core property limit applies to references. The settings payload lives outside that property.

## Edit and reconciliation

NetworkSettings.java:62-94 selects an established member before one awaiting adoption. Placement order breaks ties within that choice. A single pending member without prior state can wait. A higher active revision can displace the selected template. A changed plane constraint increments the chosen revision.

An authorized edit uses the greater of game time and the highest member revision plus one. When a managed network exists, the store receives the snapshot before member updates. Members receive constrained rail planes, locked presets clear previous link overrides when applied, and changing settings clears passage history. FieldGroupUpdates.java:16-28 groups block updates by tracking player in batches of at most 4,096 packets. The bundle boundary is also the limit of the single-task visual update. These writes are not evidence of a completed disk flush.

Sources include NetworkSettings.java:118-160 and ManagedFields.java:51-75.

## Editing rights

ManagementAccess.java:16-40 grants editing to an owner or level-two operator, network managers and public editors. Changing management policy requires the owner or operator. Actions 0 and 1 disable or enable public management. Actions 2 and 3 add or remove a member, with a maximum of 64 managers. ManagementPackets.java:50-86 requires a loaded editable emitter plus a tuner or a distance of at most 12 blocks. A returned snapshot describes the current state. A request may have made no change.

## Request and response formats

| Channel | Matching rule | Failure behavior |
|---|---|---|
| Field settings, protocol 3 | Session UUID and increasing request number | A ten-second timeout permits a poll and suppresses a new write. Automatic polling still requires a clean draft. Server drops older or equal sequences. |
| Player lookup, protocol 2 | Integer request ID | Server checks the editor again after a profile lookup. Disconnection or lost access can end it without a reply. |
| Badge issue and revocation | Block position and translated message. Successful issuance additionally checks the group. | Timeout permits another action. An earlier error at the same position can clear a newer pending action. |

ControlEditSession.java:9-87,98-142 preserves unedited legacy rules in their stored form, accepts one pending transaction, and rebases subsequent edits against the reply. A change of scope returns the new baseline instead of the rebased draft. ControlEdits.java:43-89,149-163 checks the group or link and returns the authoritative scope, revision and snapshot where available. SettingsPatch.java:25-59,85-105 treats lists as indivisible and separates category, direction and crossing bits.

PlayerLookup.java:21-83,96-177 accepts a full UUID or an account name of up to 16 characters, with a 20 tick interval. Name resolution checks online players before the asynchronous profile cache. AccessPackets.java:14-55 and client/CardScreen.java:182-242 have no corresponding request identifier. Item issuance is immediate, while enabling passage for the group remains a draft. A timeout alone cannot establish whether an item was issued. [Loader transport](Loader-variants.md) differs across game versions, including whether an incoming result reaches the target editor. An acceptance case should delay the first failure until a second request for the same block is pending and verify which request remains active.

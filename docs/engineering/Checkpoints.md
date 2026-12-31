# Field Emitters checkpoint behavior

[Engineering index](index.md) · [Architecture](Architecture.drawio) · [Maintenance](Maintenance.md)

## NeoForge ab96b8a5

A checkpoint selects players and items independently. The default player filter exempts the owner. Item rules match registry names or tags and support selection or inversion of a list. A qualifying player with selected items is stopped if denial is enabled or if storage is required without overflow drops. A vehicle shares the result across its passengers. A checkpoint hold takes precedence over ordinary group passes. A server passage callback still receives the combined decision.

Sources include CheckpointSettings.java:9-55, FieldCheckpoint.java:19-43, FieldBlock.java:102-151 and FieldAutomation.java:51-70.

## Inventory accounting

Stacked rails use their root for contact records. A gap longer than four ticks marks fresh contact. Detection can update the output and a receiver. A continued contact can retry transfer without a second fresh detection.

| Mode | Transfer | Remaining quantity |
|---|---|---|
| 0 | None | Stays with the player |
| 1 | Spawn on the entry side with a 40 tick pickup delay | Cleared only after successful spawn |
| 2 | Offer a copy to adjacent storage, using the opposite post if the first handler is absent on a non-rail link | Only accepted items are deducted. Overflow can be dropped with the same spawn check |

A present but full first handler does not trigger a second handler lookup. Inventory changes trigger a container update. Sources include FieldCheckpoint.java:46-114,160-163.

## Relative movement

A closed perimeter derives an inward direction for each span by testing ray crossings off the midpoint. Closure requires at least four posts and at least two neighbors per post. The adjacency calculation includes disabled posts. The links used for projection require enabled endpoints, subject to shutdown retention. The closure flag alone does not prove an unbroken active perimeter.

Blocking supplies the inward direction. The transfer path selects movement from the previous side and calls the shorter overload with no inward direction. When inward is absent, the filter uses world directions. A horizontal outward crossing can therefore avoid a relative inward-only block and still trigger item removal if the world mask permits it.

Sources include FieldNetwork.java:140-159,346-362,378-441, FieldCheckpoint.java:33-56,142-157, CheckpointSettings.java:28-35 and EntityFilter.java:215-237.

## Verification cases

- Opposite sides of a rectangular enclosure with one inward-only rule, all world directions enabled and storage available. Compare blocking, detection and item movement for both crossing directions.
- A full first handler and a free handler at the other post. Compare retained quantities with and without overflow drops.
- A partial insertion followed by a rejected drop. Compare total quantities across storage, player and world.
- A steep span with an intermediate height outside the endpoint range. FieldDamage.java:26-32 expands the search by ground extrema. FieldCheckpoint.java:123-138 and EmitterEntity.java:204-216 use the endpoint box before testing individual cells.

The [Fabric storage path](Loader-variants.md) inserts an ItemVariant in an outer transaction and commits before reducing the inventory. Both paths need an independent count of the player, storage and world quantities.

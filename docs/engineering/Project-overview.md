# Field Emitters 1.6.12

Field Emitters connects powered Minecraft posts, rails and projection towers into configurable barriers. The server owns field geometry, passage, inventory changes and energy use. Clients draw the field, preview changes and submit edits. A visible field can be unformed, and a formed field can permit a particular player to pass.

[Engineering index](index.md) · [Editable architecture](Architecture.drawio) · [Loader compatibility](Loader-variants.md) · [Maintenance](Maintenance.md)

## Version and installation

The source examples target NeoForge 1.21.1 at `ab96b8a5`. The project README identifies 1.6.11 as the stable release. The later source declares 1.6.12 and adds a larger radius and server interaction checks. [Loader variants](Loader-variants.md) identifies exactly which changes apply to each build.

The server and every client need the corresponding mod for the same game and loader. The build bundles ZeroMods Core. Fabric also needs Fabric API and Forge Config API Port. A separate energy source powers the field. A backup of the world and configuration together with the previous mod files is the basis for rollback.

## First working span

Two posts from the same owner eight blocks apart on one horizontal axis, with clear columns and loaded terrain, provide a small diagnostic case. A power source at either post can feed the network. A five-block-high, one-block-wide span has seven chargeable columns. At the default rate the total is 70 FE per tick. Redstone selects when a field may run and carries detection output. It cannot supply energy.

| Symptom | First distinction | Relevant subsystem |
|---|---|---|
| No connection with full storage | Eligible endpoints, reciprocal selection and terrain | [Operation](Operations.md) |
| Field running but motion passes through | Hardware, formation progress, direction, access and checkpoint hold | [Passage and interactions](Interactions.md) |
| A control changed but the screen reverted | Local draft, pending transaction and authoritative revision | [Editor](Editor.md) and [network](Network.md) |
| Items moved unexpectedly | Direction at collision versus processing, then storage and overflow | [Checkpoints](Checkpoints.md) |
| Geometry missing after a resource change | Static mesh handoff, hardware clocks and render stages | [Mechanical models](Mechanisms.md) and [resources](Resources.md) |
| Settings failed to restore | Portable setup, server preset and persistent world state are distinct | [Presets](Presets.md) |

The [architecture](Architecture.drawio) overview maps the server, world, persistent data and client. Its numbered links lead to implementation details, file references and failure paths.

# Field Emitters NeoForge build and compatibility

[Documentation index](index.md) · [Operation and diagnosis](Operations.md) · [Preset format](Presets.md)

## Source identity

The player README at line 11 identifies 1.6.11 as stable. The source at ab96b8a5 declares 1.6.12 in `gradle.properties:5-16`. Its changelog at lines 3-49 distinguishes the 1.6.12 endpoint, projection and tuner changes from 1.6.11. The source number alone cannot establish a published build.

| Input | Resolution and purpose | Source |
|---|---|---|
| Minecraft and loader | Game 1.21.1, below 1.21.2. NeoForge 21.1.206 or later below 21.2. FML 4 or later. | gradle.properties:5-9 |
| Toolchain | Java 21, ModDev 2.0.141, Foojay convention 0.9.0 | build.gradle:1-18 and settings.gradle:8-10 |
| ZeroMods-Core | The sibling checkout substitutes project `:neoforge-1.21.1`. Jar-in-jar declaration prefers 0.1.6 within [0.1.6,0.2.0). A build record needs both revisions. | settings.gradle:12-14 and build.gradle:94-100 |
| Curios | Compile-only API 9.5.1+1.21.1. Common setup registers the bridge when Curios is present. Cosmetic slots are excluded from equipped item lookup. | build.gradle:102-103, FieldEmitters.java:115-117 and CuriosBridge.java:9-32 |
| Northstar Redux | Compile-only Modrinth version 2xMVbJcV. Contact with oxygen uses a signature check because older builds share the ID. | build.gradle:105-110 and NorthstarFields.java:15-51 |
| KubeJS and Rhino | Compile-only Modrinth versions THIGFPwf and SqkDvOLG. Like Northstar, transitive resolution is disabled. Server bindings and event forwarding remain optional. | build.gradle:105-110 and integration/kubejs/FieldKubePlugin.java:7-23 |

## Build and delivery

The source build expects `../ZeroMods-Core`. The documented invocation is `./gradlew build` with output under `build/libs/`. For changed recipes, tags or loot, `./gradlew runData` writes committed data under `src/generated/resources`. The data run reads existing resources. Client and headless server runs have separate definitions. The metadata task expands template properties and adds its output to main resources. The archive excludes cache entries, drops file timestamps, orders files reproducibly and includes LICENSE under META-INF. The wrapper tasks and source-set configuration are defined in `build.gradle:9-92`.

`data/FieldRecipes.buildRecipes:20-63` generates the post, four rails, two corners from three rails and the tuner. The first three recipes in `docs/wiki/Getting-started.md:3-11` omit the corner conversion. `FieldLoot.java:29-39` covers the post and both rails. These are generator outputs, not a complete inventory of hand-authored resources.

The documented installation replaces the matching JAR on the server and every client after a backup of world and configuration. Rollback restores both with the previous mod files. A single exported preset cannot recover the world or every typed target. See [export limitations](Presets.md). The README lists four other loader combinations. The [loader matrix](Loader-variants.md) separates Forge and Fabric from the NeoForge build described here (`README.md:11,75-85`).

## Optional integrations and failures

`NorthstarFields.create` checks the exact method and boolean return before constructing the sealing subclass. A missing class or method selects an ordinary field. In the subclass only the oxygen source side qualifies. A missing field cell, unloaded source, absent or unpowered emitter, or cell outside the server's membership fails the seal. A tower requires full formation. Other cells require a formed link at the queried position. A visible barrier alone does not establish a seal (`NorthstarFields.java:15-51`).

`FieldKubePlugin.init` forwards crossing, contraband, powerChanged and passage to registered listeners. Only passage can override access. A cached answer takes priority. Without an interested listener and server level the original result stands. The thread-local guard suppresses nested dispatch. A runtime exception is logged and the guard clears in a finally block. No rollback of an earlier decision in the event is shown. A change to an event needs both its registration and its wrapper (`FieldAutomation.java:39-71`, `integration/kubejs/FieldKubeEvent.java:6-16`, `FieldKubePlugin.java:7-23`).

## Configuration

`FieldEmitters.java:106-110` registers two specifications. `FieldConfig.java:17-73` supplies defaults and bounds.

| Server key | Default | Range and effect |
|---|---:|---|
| balance.energyPerCellTick | 2 | 0 to 10,000 FE per projected block per tick. Zero still requires geometry and the selected signal state. |
| balance.emitterCapacity | 100,000 | 1,000 to 1,000,000,000 FE per device |
| balance.emitterTransferRate | 10,000 | 1 to 1,000,000,000 FE transfer setting |
| fields.maxConnectionDistance | 20 | 2 to 128 blocks. No chunk loading. |
| fields.protectInteractions | true | Server-side line checks for mining, use, placement, boats and ordinary mounting. See [Interactions](Interactions.md). |

The transfer setting feeds the external storage API. The local implementation keeps no per-tick accumulator and uses a distinct internal consumption method. A single network debit can exceed one transfer. See `EmitterEnergyStorage.java:9-33` and `FieldNetwork.java:282-291`.

Client direction guides default on. Render distance defaults to 128 blocks from the nearest field bounds and accepts 32 to 512. The visuals section selects quality 2 of modes 0 through 4. Custom mode exposes detail 3 of 0 through 3 and a weather budget of 240 of 0 through 1,000. Hardware finish defaults to 0 of 0 through 6. Refraction and moving parts default on. Quiet crossings defaults off. These settings belong to the device. The server controls the field. [Editor storage](Editor.md) describes concurrent changes.

## Contributions and licensing

`CONTRIBUTING.md:3-13` calls for stable registry and save identifiers, targeted checks and separate harnesses, recordings and release tools. An issue record includes loader, game, mod version, power source, reproduction and expected behavior. Logs require removal of private data. The Field Emitters License 1.0 accompanies the source. The redistribution section at `LICENSE:38-53` distinguishes unchanged official JARs with notices and attribution from modified builds and redistribution of code or assets. The project license does not establish the terms of third-party packages.

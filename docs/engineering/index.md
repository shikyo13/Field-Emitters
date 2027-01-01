# Field Emitters 1.6.12 engineering documentation

The 32-block radius and interaction checks described for NeoForge `ab96b8a` apply to all five stable 1.6.12 builds. [Source versions](../../README.md#engineering-documentation-by-source-version).
[Overview](Project-overview.md) · [Architecture.drawio](Architecture.drawio) · [Source and compatibility](Loader-variants.md)

## Maintenance paths

| Engineering question | Guide | Diagram tabs |
|---|---|---|
| What runs on the server, which classes register it, and what belongs to the client? | [Build and configuration](Build.md) | 00, 01, 13, 31, 50 |
| How is a span selected, powered, activated and shut down? | [Operation and diagnosis](Operations.md) | 14–16, 26, 27, 53 |
| How does an edit reach a loaded network? What survives a split or chunk unload? | [Identity and synchronization](Network.md) | 02–05, 20–25, 44 |
| Which shape blocks an action? When can a rider, badge or script change the result? | [Interactions, towers and passage](Interactions.md) | 06, 07, 12, 51–53, 59 |
| Where do confiscated items go and what happens on partial failure? | [Inventory checkpoints](Checkpoints.md) | 08–11, 55 |
| How do server presets and local setup files differ? | [Preset format](Presets.md) and [editor state](Editor.md) | 17–19, 45–49 |
| How are field materials and weather drawn? | [Resources and rendering](Resources.md) | 28–35, 42, 43 |
| How does the live hardware yield to chunk geometry? | [Mechanical models](Mechanisms.md) | 36–41 |
| How do help, simulation and lessons resolve a selected rule? | [Localization and tutorials](Localization.md) | 35, 45, 48, 49 |
| What differs across supported loaders? | [Loader variants](Loader-variants.md) and [Forge 1.20.1](Forge-1.20.1.md) | 50, 54–56 |
| Which outputs and behavior need checks after a change? | [Maintenance](Maintenance.md) | 51–59 |

## Architecture references

The 60-tab editable diagram separates navigation, connections, implementation components and source notes. Every detail tab links to the overview and related flows. The numeric prefix in a tooltip identifies a source snapshot. The following revision and repository-relative path locate the file. Exact copies shared by multiple loader revisions use one source reference. A source prefix alone does not select a runtime loader.

The NeoForge implementation is at `ab96b8a5`. Many unchanged classes are referenced by their identical `b4df36bd` source. The controls and setup changes are retained at `987829f7`. The reach classes, stationary gap scan and enlarged shell source have identical contents across the five current loader lines and are referenced at `2af4f83c`. The historical tools on tab 58 describe `034c08b4` and have no runtime role in 1.6.12.

For Java references the package root is `src/main/java/com/zerotheabsolute/fieldemitters`. Resource paths usually start at `src/main/resources` or `src/generated/resources`. A location in the separate ZeroMods Core repository describes a dependency boundary. The application logic stays with the matching loader variant.

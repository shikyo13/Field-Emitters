# Field Emitters

[Engineering guides](docs/engineering/index.md) · [Architecture](docs/engineering/Architecture.drawio) · [Interactions](docs/engineering/Interactions.md) · [Maintenance](docs/engineering/Maintenance.md)

<img align="right" src="docs/images/project-logo.png" width="128" height="128" alt="Field Emitters">

**Forcefields. Smart doors. Filtered redstone.**

Build a force field that follows the terrain, a bridge across a ravine or a dome that keeps out the rain. Put a field across a doorway and use the Field Tuner to choose who can pass and from which side. A separate filter controls which crossings send a redstone signal.

[Modrinth](https://modrinth.com/mod/field-emitters/versions) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/field-emitters/files/all) · [Wiki](https://github.com/shikyo13/Field-Emitters/wiki) · [Issues](https://github.com/shikyo13/Field-Emitters/issues) · [Discord](https://discord.gg/P82Rt5xS6e)

**[Field Emitters 1.6.12](https://github.com/shikyo13/Field-Emitters/releases/tag/v1.6.12)** is the stable release. Before upgrading, back up the world and configuration. Replace the previous Field Emitters JAR on the server and every client with the matching file for the loader and Minecraft version. Existing networks and settings carry over. To roll back, restore the backup with the previous mod files.

On a fully formed dome, sphere or horizontal rail field, **Field → Keep rain out** also prevents new snow layers. On NeoForge and Fabric 1.21.1, fields can move with Sable airships. On Forge 1.20.1 and NeoForge 1.21.1, powered fields can [seal a room in Northstar Redux](https://github.com/shikyo13/Field-Emitters/wiki/Domes-and-spheres#seal-a-room-in-northstar-redux) while players walk through.

[![Watch the Field Emitters showcase](docs/gallery/field-emitters.jpg)](https://youtu.be/rJPRQZLvgbA)

## Video guides

- [Build and power a field](https://youtu.be/KIoVGWGF41Q) · [Craft all seven items](https://youtu.be/oLLM9F0VEjw)
- [Mob filters and redstone](https://youtu.be/FLfMuycInpE) · [Three gate settings](https://youtu.be/5lCftgetHAk) · [Field Tuner presets](https://youtu.be/xWaizadGS44)
- [Bridges, hatches and domes](https://youtu.be/ry4YLUnCtjU) · [17 patterns and seven finishes](https://youtu.be/ZnPET-oE82E)

[All eight videos](https://www.youtube.com/watch?v=rJPRQZLvgbA&list=PLB1golOuLYrM) · [Gallery with animated examples](docs/gallery/README.md)

| Blocking hostile mobs | Choosing the allowed direction |
| --- | --- |
| ![A zombie stops while a villager passes](docs/gallery/blocking-hostile-mobs.gif) | ![Two villagers approach from opposite sides](docs/gallery/one-way-gate.gif) |
| This gate stops hostile mobs and lets peaceful mobs through. | Both visitors are villagers. Only the one walking toward you can pass. |

[See how a redstone filter works](https://youtu.be/FLfMuycInpE?t=30). A pig and a villager can both walk through the gate. The sensor counts only villagers, so the lamp lights up only when the villager crosses.

## Fields and controls

Dome Emitters add hollow spheres and domes, and horizontal rails make walkable bridges. Choose the formation animation separately from the field pattern, configure contact damage, issue access cards, invite network managers, or set up an inventory checkpoint that drops or stores contraband. Open **Presets** to try one before applying it. Open **Exceptions & age** for individual exceptions and **Appearance → Advanced** for exact colors.

## Try a crossing

Choose **Presets → One-way guard**. A hostile mob stops at the field, the lamp lights up and the mob can take 2 HP of damage. Click **Direction** to see it pass from the other side. **Test with** changes the visitor. **Guarded direction** sets which way the preset works.

Use **Hide example** for a compact editor. **Undo** works across pages. Check the destination at the top, then choose **Apply to network** or **Apply to link**. **Discard** leaves the field alone. Save combinations in **Presets → My presets** to reuse them elsewhere.

### Try a new look

Open **Appearance → Patterns**, choose **Aurora** and drag the preview to turn it. Click the field for an impact. Turn on **Preview sound** to hear it. Choose **Hardware** to change the finish or replay assembly.

Save a look on this computer in **Presets → Looks**. In **Appearance → Graphics**, try **Balanced** for a busy base. **Custom → Rendering detail** lets you adjust curves and effects independently of the field pattern.

## Features

- Emitter posts link to other posts up to 20 blocks away by default in the four cardinal directions and project a field that climbs and descends with the terrain.
- Rails mount on any block face, span up to 20 blocks by default to an opposing rail, and join side by side into one wall, floor or ceiling.
- Corner Field Rails mount against two perpendicular block faces. Four matching corners fill the space between them to make a floor, ceiling or window.
- Blocking filters by category: hostile, passive, players, dropped items, projectiles and other entities. Use **Always block** and **Always allow** for exceptions, such as blocking hostile mobs but allowing creepers. Age, individual entity and scoreboard tag filters refine the category selection. Travel directions and owner access are configured separately.
- Detection output on a redstone face: an immediate pulse on crossing, extended by further crossings, or a steady signal while a matching entity touches the field. Counts dropped items per stack or per item.
- Separate rules for each link, redstone enable modes, color presets or any hex color, an animated field pattern, and optional block light.
- A handheld Field Tuner that opens controls, manages every loaded field from anywhere in the dimension, samples mobs and players for filters, and cycles colors.
- Energy input on every emitter and rail: Forge Energy on Forge/NeoForge and Team Reborn Energy on Fabric. Connected emitters pool their stored energy.

## Getting started

1. Craft a Field Emitter with copper, an amethyst shard, glass, a block of redstone and iron. Craft a Field Tuner with an amethyst shard, copper, a glass pane, iron and redstone.
2. Place emitters on level ground in a rectangle or a line, up to 20 blocks apart by default. A post needs five free blocks of height.
3. Feed energy into any post from a cable or generator. Connected posts share power, so one input runs the whole perimeter.
4. Right-click a post with the Field Tuner. Choose a preset, test the crossing in the preview and select **Apply to network**.
5. Right-click the air with the tuner to open the Field Manager and reach any loaded field remotely.

Rails are crafted four at a time from iron, copper, amethyst and redstone. Place one on a wall, floor or ceiling and another one facing it up to 20 blocks away by default. Place more rails side by side to widen the field.

Follow the illustrated guides to [build your first field](https://github.com/shikyo13/Field-Emitters/wiki/Build-your-first-field), [make a bridge](https://github.com/shikyo13/Field-Emitters/wiki/Rails-and-bridges) or [wire a redstone sensor](https://github.com/shikyo13/Field-Emitters/wiki/Sensors-and-redstone).

## Energy

With default settings a running field consumes 2 FE per projected block each tick. A twenty-block perimeter side costs about 190 FE/t; a whole 20 by 16 perimeter costs about 680 FE/t. Each emitter and rail stores 100,000 FE and accepts up to 10,000 FE/t. Redstone controls operation and carries detection output but does not supply energy. The server config sets the cost, capacity and transfer rate. Zero cost allows free operation. Fabric uses the same numeric energy scale through Team Reborn Energy. The Fabric and NeoForge builds keep server settings in `config/fieldemitters-server.toml`; the Forge builds use the world’s `serverconfig` directory.

## Compatibility

| Minecraft | Loader | Java |
| --- | --- | --- |
| 1.21.1 | NeoForge 21.1.206 or later in the 21.1 series | 21 |
| 1.21.1 | Forge 52.1.0 or later in the 52 series | 21 |
| 1.21.1 | Fabric Loader 0.16.14 or later | 21 |
| 1.20.1 | Forge 47.4.10 or later in the 47 series | 17 |
| 1.20.1 | Fabric Loader 0.16.14 or later | 17 |

Install Field Emitters on both the server and clients. **ZeroMods Core is bundled.** Supply power from another mod and keep the field in loaded chunks. Use the matching Minecraft and loader file. Fabric requires Fabric API and Forge Config API Port; Team Reborn Energy is bundled.

With [Northstar Redux](https://modrinth.com/mod/northstar-redux) on Forge 1.20.1 or NeoForge 1.21.1, a powered field can [seal an oxygenated room](docs/wiki/Getting-started.md#seal-a-room-in-northstar-redux) while players walk through.

## Field distances

Stationary fields can stop players from mining, using or placing blocks, launching boats or boarding vehicles through a barrier that blocks their passage. The server setting `fields.protectInteractions` defaults to `true`. Set it to `false` to keep the previous interaction behavior. This applies to a formed boundary. Buckets, moving structures and tools with custom placement rules can behave differently.

The server setting `fields.maxConnectionDistance` controls the maximum spacing between linked posts and opposing rails. It defaults to 20 blocks and accepts 2–128. Longer fields use more energy because energy cost is calculated per projected block. Fields require loaded chunks; increasing this setting does not keep chunks loaded.

The client setting `fieldRenderDistance` controls how far away fields are drawn, measured from their bounds rather than only their emitter. It defaults to 128 blocks and accepts 32–512. Minecraft's chunk render distance still limits what can be shown. This setting does not change collision, filters or energy use.

## Engineering documentation by source version

[Build version](gradle.properties) and [Core dependency](build.gradle) identify the implementation in this checkout. Development snapshots and the stable release differ in radius and interaction rules.

| NeoForge source | Version | Core minimum | Maximum dome or sphere radius | Interaction checks |
| --- | --- | --- | --- | --- |
| `5383f93` | 1.5.3 | 0.1.3 | 24 blocks | No reach hooks |
| `615e209` | 1.6.11 | 0.1.5 | 24 blocks | No reach hooks |
| `b4df36b` | 1.6.12 development | 0.1.6 | 24 blocks | No reach hooks |
| `ab96b8a` | 1.6.12 development | 0.1.6 | 32 blocks | `fields.protectInteractions` defaults to true |
| `v1.6.12` | 1.6.12 stable | 0.1.6 | 32 blocks | `fields.protectInteractions` defaults to true |

The [engineering guide](docs/engineering/index.md), [architecture diagrams](docs/engineering/Architecture.drawio) and [loader comparison](docs/engineering/Loader-variants.md) describe the interaction checks introduced in `ab96b8a`. The 24-block variants lack the reach checks.

## Build

The current NeoForge branch requires JDK 21 and [ZeroMods Core](https://github.com/shikyo13/ZeroMods-Core) checked out beside this repository in a folder named `ZeroMods-Core`. Use the included Gradle wrapper:

```sh
./gradlew build
```

The source build expects a sibling `ZeroMods-Core` checkout. For Fabric, first build its matching adapter from that checkout with `./gradlew :fabric-1.21.1:build` or `./gradlew :fabric-1.20.1:build`, then build Field Emitters. The JAR is written to `build/libs/`. The NeoForge source is on `main`; ports use `mc/1.21.1-forge`, `mc/1.21.1-fabric`, `mc/1.20.1-forge` and `mc/1.20.1-fabric`. Recipes, loot tables and tags are committed under `src/generated/resources`. The 1.21.1 Forge/NeoForge branches regenerate them with `./gradlew runData`; other branches retain their version-specific converted data.

## Contributing and license

Bug reports, translations and contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) and the [Field Emitters license](LICENSE).

You may play, research, contribute, redistribute unmodified official releases and include them in modpacks without asking. Retain the license and credit. Separately released modified builds, ports and feature variants require permission.

Support me through [Buy Me a Coffee](https://buymeacoffee.com/zerotheabsolute) or [Patreon](https://www.patreon.com/cw/ZeroTheAbsolute/membership).

## Translations

Want to translate Field Emitters? All English strings, including the Field Tuner menus and tooltips, are in [en_us.json](src/main/resources/assets/fieldemitters/lang/en_us.json). See the [translation guide](docs/LOCALIZATION.md) for language files, placeholders, and testing instructions.

See [Datapacks and KubeJS](docs/wiki/Automation.md) for field presets, reusable filters, server commands and scripting events.

## Languages

Field Emitters includes 11 translations in addition to English. See the [localization guide](docs/wiki/Localization.md) for supported languages and contribution instructions.

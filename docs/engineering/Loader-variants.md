# Field Emitters 1.6.12 loader variants

[Engineering index](index.md) · [Editable architecture](Architecture.drawio) · [NeoForge build](Build.md) · [Forge 1.20.1](Forge-1.20.1.md)

## Revision boundaries

The stable tag `v1.6.11` resolves to `34dfb6a1`. The NeoForge `main` source at `5383f93f` and the four corresponding `mc/` tips at `d7fc274c`, `a1207c19`, `30de23b4` and `92707b06` identify themselves as 1.5.3. The development checkout `b4df36bd` identifies itself as 1.6.12 but still limits tower radius to 24 and lacks the reach hooks. Its successor `987829f7` expands the limit and `ab96b8a5` adds the interaction checks. A version string alone cannot establish either capability.

The table identifies the five comparable implementations of 1.6.12 in source. Each contains the four [interaction hooks](Interactions.md) in `fieldemitters.mixins.json`, the server setting and the expanded radius. None of these source identifiers is a publication or runtime result.

| Minecraft and loader | Source | Java | Build input | Core subproject |
|---|---|---:|---|---|
| 1.21.1 NeoForge | `ab96b8a5` | 21 | ModDev 2.0.141, NeoForge 21.1.206 | `:neoforge-1.21.1` |
| 1.21.1 Forge | `4ef2b19b` | 21 | ForgeGradle 6.0.54, Forge 52.1.0 | `:forge-1.21.1` |
| 1.20.1 Forge | `a5e73367` | 17 | LegacyForge 2.0.141, Forge 47.4.10 | `:forge-1.20.1` |
| 1.21.1 Fabric | `c69c9421` | 21 | Loom 1.10.5, Loader 0.19.5 | `:fabric-1.21.1` |
| 1.20.1 Fabric | `2af4f83c` | 17 | Loom 1.10.5, Loader 0.19.5 | `:fabric-1.20.1` |

Each `settings.gradle` includes the sibling ZeroMods-Core build and substitutes the platform module. Builds use `./gradlew build` or `gradlew.bat build` for the selected source. The distribution artifact belongs under `build/libs`. Standard sources, developer and slim artifacts are unsuitable as automatic substitutes. A build record needs both project revisions and the resulting archive identity.

## Packaging and installation

- **NeoForge** registers the game and dependency ranges in the generated mod metadata. The embedded Core dependency prefers 0.1.6 and requires a version from 0.1.6 up to but excluding 0.2.0. Loader support is the 21.1 series from 21.1.206. See `build.gradle:1-21,45-100` and `gradle.properties:5-16`.
- **Forge 1.21.1** disables reobfuscation and uses the JarJar task for the unclassified archive. The ordinary JAR receives the slim classifier. The nested dependencies include Core pinned to 0.1.6 and MixinExtras Forge 0.5.5. Forge must be at least 52.1.0 and below 53. Inspect the actual JarJar manifest before relying on a property configured only on the ordinary JAR. See `build.gradle:4-17,42-45,85-111`.
- **Forge 1.20.1** uses the 47 series from 47.4.10. It requests the production Core mapping for the nested artifact, MixinExtras 0.5.5 and the mixin reference map. The [Forge guide](Forge-1.20.1.md) covers registration order and wire format.
- **Fabric** uses its Loom build file and `src/main/resources/fabric.mod.json` for the actual target. Some inherited Forge or NeoForge properties remain in `gradle.properties`. They do not select the Fabric loader. The game and Java levels follow the table. Both metadata files require Fabric Loader 0.16.14 or newer. Fabric API and Forge Config API Port are separate install requirements. Team Reborn Energy and Core 0.1.6 are included by the build.

| Fabric target | Fabric API build and minimum | Config API Port build and range | Team Reborn Energy build and range |
|---|---|---|---|
| 1.21.1 | 0.116.17, minimum 0.116.0 | N5qzq0XV, 21.1.0 through below 21.2 | 4.1.0 through below 4.2 |
| 1.20.1 | 0.92.12, minimum 0.92.0 | HvR3IdRE, 8.0.0 through below 9 | 3.0.0 through below 4 |

The project README documents `config/fieldemitters-server.toml` for NeoForge and Fabric, and the world's `serverconfig` directory for Forge. The loaded configuration is authoritative. The client preference file cannot increase placement reach or change energy demand.

## Runtime adapters

All targets apply the network update on a server level. NeoForge registers a post-level callback, Forge checks the END phase and Fabric uses END_WORLD_TICK. The Fabric callback subsequently ticks access packets for the level's players. See `FieldEmitters.java` lines 106–141 on NeoForge, 107–141 on Forge and 102–115 on Fabric.

| Adapter | Request delivery | Consequence for protocol changes |
|---|---|---|
| NeoForge | Field controls use payload registrar 3. The player lookup registrar uses 2. Each handler explicitly enqueues work. | Update the specific registration and codec. One version does not cover every channel. |
| Forge 1.20.1 | `network/ForgeNetworkRegistrar.java:12-36` uses SimpleChannel, protocol string 3 and incrementing IDs. PacketCodec uses FriendlyByteBuf. | Registration order and direction must agree on both ends. A handled packet can still have world work queued. |
| Forge 1.21.1 | The same class at lines 14–36 uses ChannelBuilder protocol 3, directional message builders and StreamCodec with RegistryFriendlyByteBuf. | Keep packet registration and server work scheduling distinct. |
| Fabric 1.20.1 | `network/NativeNetwork.java:13-39` stores codecs by resource ID, decodes the receive buffer and forwards the server executor. | The payload ID must resolve to the matching codec when sent. |
| Fabric 1.21.1 | The native registry at lines 16–33 registers stream codecs for playC2S and playS2C. Client registration callbacks run at client initialization. | Match both registry directions and the client receiver. |

NeoForge and Forge use energy storage adapters with bounded cable transfers. Internal field consumption draws directly from stored energy. Fabric exposes Team Reborn Energy through a snapshot participant. Its insert and extract operations capture the previous amount before a transactional change. Final commit notifies the owning block entity. The item checkpoint also uses a Fabric transaction, committing the adjacent storage insertion before shrinking the player's stack. NeoForge and Forge compute the moved amount by the returned remainder. See `EmitterEnergyStorage.java`, Fabric `energy/EnergyStorage.java` and `FieldCheckpoint.java:74-119`. [Checkpoint behavior](Checkpoints.md) covers overflow.

## Optional integrations

| Component | Applicable builds | Boundary |
|---|---|---|
| Curios | NeoForge 1.21.1 and Forge 1.20.1 | Normal equipped slots only. The compile-time APIs are 9.5.1+1.21.1 and 5.14.1+1.20.1 respectively. |
| Trinkets | Fabric 1.21.1 and 1.20.1 | Compile-only 3.10.0 and 3.7.2. The bridge reads the equipped stacks from a present component. |
| Northstar Redux | NeoForge 1.21.1 and Forge 1.20.1 | The optional sealing interface requires the expected method signature and live field membership. |
| KubeJS | NeoForge 1.21.1, Forge 1.20.1 and Fabric 1.20.1 | The plugin binds the server API. Only passage events can override access. |

These boundaries follow the respective build dependencies, `BadgeAccess.java`, adapter classes and plugin descriptors. Forge 1.21.1 has no Curios or Trinkets adapter in this source. Shared automation hooks alone do not establish the presence of an integration.

## Client differences

On NeoForge, `client/PlayerListScreen.java:216-219` passes a typed player response to TargetEntryScreen before the ordinary player list. Both Forge and both Fabric revisions have a target-entry request and receiver, but the corresponding PlayerListScreen dispatch begins by requiring an active player list. The client registration routes results to the player list and manager. A typed lookup from the target-entry view can therefore fail to reach that view even when the server answered. Selecting an online player directly follows another path. A focused check distinguishes this routing issue from cooldown, permission loss and a full list. See [editor behavior](Editor.md).

The expanded NeoForge help uses purpose-specific keys. Forge and Fabric retain generic section reset and direction strings paired with their existing callers. [Localization](Localization.md) separates the language key changes from the direction logic.

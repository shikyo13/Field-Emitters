# Field Emitters 1.6.12 maintenance

[Engineering index](index.md) · [Architecture](Architecture.drawio) · [Build](Build.md) · [Loader differences](Loader-variants.md)

## Change impact

| Change | Implementation boundary | Focused verification |
|---|---|---|
| Link selection or distance | FieldNetwork.nearest, neighbors and trace, FieldConfig, RailPanels, RailGeometry | Stacked candidates at equal distance, a missing chunk, a blocked nearest path and reciprocal choice from the other end |
| Power and status | FieldNetwork.tick and rebuild, EmitterEnergyStorage, HardwareAssembly | Equality at the demand threshold, a full disabled store, a missing signal and a connected device still assembling |
| Radius or shape | SphereField, DomeTerrain, ControlScreen, settings serialization and resource text | Both bounds, odd radii near the limits, an edge chunk missing, a tower near the floor and a dome under terrain |
| Collision and reach | FieldBlock, FieldReach, FieldGaps and four interaction mixins | Start mining before activation and finish after activation. Compare use, placement, boarding and a moving structure separately |
| Filter or badge | FieldBlock.blockedByRules, EntityFilter, BadgeAccess, ScriptPassage and the editor probe | Rider plus vehicle, explicit pass plus contraband, cached script decision and a changed rule after expiration |
| Inventory checkpoint | FieldCheckpoint, CheckpointSettings and the loader storage adapter | Partial acceptance followed by a refused drop. Count player, storage and world quantities together. Compare inward and world masks |
| Persistent membership | EmitterIdentities, ManagedFields, NetworkSettings and dimension saved data | Split a network, unload a partner, reopen and replace a post at its former position. Check membership, ownership, anchor and revisions |
| Editor operation | SettingsPatch, ControlEdits, ControlEditSession, RuleDraft and RuleShelf | A concurrent edit to a different bit, changed scope, a delayed reply after navigation and an invalid local setup slot |
| Rendering | FieldEffects, FieldRenderTracking, FieldRenderer, FieldMaterial and FieldOptics | Native and external shader paths, refraction thresholds, a late chunk unload, restart after resource reload and the frame of a mesh handoff |
| Compatibility | Loader registration, optional bridges, descriptors and bundled Core module | Clean server and matching clients, first without optional dependencies, then with each affected adapter present |

The cases distinguish a source contract from observed gameplay. There is no tracked `src/test` tree in the five current revisions. The contribution guide places external harnesses and recordings outside the mod repository. Actual release acceptance depends on game runs for the affected targets.

## Build and archive checks

The wrapper, target source and sibling Core project form one build input. NeoForge data generation is separate from compilation. A change to recipes, loot or tags also changes committed resource files. The mod ID and saved-data identifiers must remain stable unless migration is explicit. A successful classpath build alone cannot establish that the production artifact includes the expected Core variant.

For each supported archive, the matching game and loader metadata, nested libraries, mixin descriptor, client assets, license and notices matter independently. Forge 1.21.1 creates a separate slim JAR. Fabric uses its own descriptor for game and loader constraints. [Loader variants](Loader-variants.md) identifies the package boundaries. The NeoForge resource and metadata tasks appear in `build.gradle:45-92`.

## Asset invariants

The four compressed FEM3 resources and the corresponding timing JSON are identical across the five identified source revisions. These counts describe the compressed models after decoding. They do not count triangles rendered per frame.

| Mechanism | Materials | Rigid parts | Transform keys | Vertices in stored batches |
|---|---:|---:|---:|---:|
| field-emitter | 3 | 27 | 3,962 | 18,528 |
| dome-emitter | 3 | 39 | 9,348 | 28,064 |
| field-rail | 3 | 16 | 961 | 4,968 |
| corner-field-rail | 3 | 33 | 1,923 | 10,888 |

The count read from the binary is the upper bound for keyframe indexes. For example the post header stores 391 and a valid index must be below 391. The separate timing JSON field is named lastFrame. The [mechanism loader](Mechanisms.md) and [hardware clocks](Resources.md) describe how those inputs are used. The loader rejects a nonfinite float or trailing bytes. A valid binary can still have the wrong pose, material or alignment.

## Operational examples

A position-based command requires a loaded emitter. The command tree requires operator level 2. These examples assume an emitter at the sample coordinates. The first two are queries.

```text
/fieldemitters presets
/fieldemitters status 8 64 8
/fieldemitters apply 8 64 8 example:warehouse
/fieldemitters enable 8 64 8 true
/fieldemitters unlock 8 64 8
```

The sample resource `data/example/fieldemitters/presets/warehouse.json` can contain a partial controls object and an optional color or enabled state.

```json
{
  "controls": {},
  "color": "#45B9CC",
  "enabled": true,
  "locked": false
}
```

The server validates all definitions on reload. An unrelated invalid filter can prevent replacement. An apply operation merges the controls with the current settings and resets prior passage records. A locked preset also clears existing configurable member overrides. Changing the enabled flag still leaves geometry, energy, signal and formation requirements in effect. [Preset recovery](Presets.md) explains why a JSON export cannot replace the original files or a world backup. See `FieldCommands.java:12-64`, `FieldPresets.java:29-58` and `FieldHandle.java:56-76`.

## Historical production tools

The source at `034c08b4` includes a PNG and model generator, resource validation and a showcase project. These belong to the earlier asset workflow. The current FEM3 loader and Gradle build do not depend on those scripts.

| Historical file | Purpose and boundary |
|---|---|
| `tools/generate_hardware.py` and `tools/verify_resources.py` | Produce texture strips and model JSON, then parse resource JSON. The older recipe check is specific to plural recipes paths and expects an item identifier in a result object. |
| `tools/showcase/scripts/prepare-assets.mjs` | Collect models, animations and ten 1,708 × 960 reference captures from version 1.0.0. Record sources and hashes. |
| `remotion.config.ts` and `eslint.config.mjs` | Set PNG frames, ANGLE and concurrency two, and declare the script environment for linting. |
| `render-stills.mjs` and `export-icons.py` | Produce seven selected frames and a separate icon manifest. |
| `write-manifest.mjs` | Use FFPROBE or ffprobe, expect silent H.264 at 1,920 × 1,080 and 30 fps with 900 frames. Record dimensions and digests. |

The earlier showcase records presentation inputs and export metadata. It cannot demonstrate behavior on the later loader implementations.

# Field Emitters preset format

[Engineering index](index.md) · [Architecture](Architecture.drawio) · [Maintenance](Maintenance.md)

## NeoForge ab96b8a5

A server resource reload reads JSON files from the namespace directories `fieldemitters/filters` and `fieldemitters/presets`. The file stem, including subdirectories, supplies the resource path. The loader reads up to 65,536 characters per file. It validates unused filters too. A failed preparation leaves the current map in place. Successful application replaces the registry. Server shutdown clears it.

Sources include FieldDataPlatform.java:4-8 and FieldPresets.java:11-78.

| Property | Accepted form | Application |
|---|---|---|
| controls | Object with keys from saved ControlSettings | Merge over current settings, then fold legacy writes |
| color | Six hexadecimal digits prefixed with # | Override only when present |
| enabled | Boolean | Change activation only when present |
| locked | Boolean, defaults to false | Set the lock and clear member overrides if locked |

The decoder ignores a retired Boolean `Flow` field. Other unknown keys fail. Direction names must resolve to game directions. A filter can be inline or name a separate filter resource. A filter resource is decoded without a registry for nested references. A missing category version with a group mask selects legacy conversion. A general list has a limit of 256 entries, subject to tighter limits when the result is loaded and saved again. The decoder compares requested values against that normalized result.

Sources include FieldPresets.java:29-54,81-162, EntityFilter.java:306-343 and FieldHandle.java:56-76.

## Administration

The `fieldemitters` command requires operator level 2. The `presets` operation lists identifiers. The `status` operation reports the field and returns its signal. The `export` operation prints JSON. The `apply`, `enable` and `unlock` operations modify a loaded emitter. A script handle checks the server thread, loaded chunk and emitter identity on access. Replacing a block at the same coordinates invalidates the old handle. A rail reports signal and crossings through its loaded root where available.

Sources include FieldCommands.java:12-64, FieldScriptApi.java:6-12 and FieldHandle.java:11-54.

## Recovery limits

**Export does not establish a restorable backup.** A barrier with one included target suffices to expose a format mismatch. ControlSettings.java:189-198 saves the barrier. EntityFilter.java:240-246 writes IncludedTargets and ExcludedTargets using Core. In the current ZeroMods-Core tree, minecraft-common/src/main/java/com/zeromods/core/filter/FilterTargetTags.java:14-20,30-33 writes an object per target with Kind, Id and Name. FieldPresets.java:165-187 preserves those objects on export. Its decoder at lines 98-113 accepts object entries only for PlayerList. A nonempty target object fails the string check.

Another conditional key, LegacyWriteState, is emitted only when populated (EntityFilter.java:46,268). The decoder uses a fresh filter as its schema and rejects unknown keys (FieldPresets.java:81-88,134-146). An active legacy update can therefore make an exported filter unreadable.

A recovery check needs the original definitions and a separate test world. Acceptance cases include a preset with empty lists, one included target, one excluded target, an active legacy update and a malformed unused filter. The last case must preserve the old registry. The [maintenance example](Maintenance.md) gives a minimal partial preset and command sequence.

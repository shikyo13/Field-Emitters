# Mechanical models and display

[Engineering index](index.md) · [Architecture](Architecture.drawio) · [Maintenance](Maintenance.md)

This reference covers the ab96b8a5 NeoForge client. Field logic, hardware geometry and the projected surface use different clocks and completion checks.

## FEM3 data layout

The model resource at `mechanisms/<name>.fem` is gzip compressed. The reader uses Java DataInputStream primitives. Counts are positive signed integers with local ceilings. The header value is 0x46454D33. The decoder rejects unordered keys, nonfinite input floats and trailing bytes.

| Record | Fields and bounds |
|---|---|
| Header | Magic, frames per second up to 240, frame count up to 10,000 |
| Materials | Up to 256. Texture and inactive texture use readUTF. An empty inactive texture reuses the active one. Then 0 to 1,200 ticks and four color floats. |
| Parts | Up to 4,096. A readUTF name supplies the joint before the first vertical bar. A name without that separator denotes a fixed part. |
| Keys per part | At most the frame count. Each key has a strictly increasing zero-based frame index followed by translation XYZ, quaternion WXYZ and scale XYZ. |
| Batches per part | At most the material count. Each uses a zero-based material index and a positive vertex count divisible by four, at most 1,000,000. |
| Vertex | Eight floats in position XYZ, texture UV and normal XYZ order. A sink receives four vertices in a reused array. |

The bounds apply individually. They do not guarantee a total decoded memory budget. Compact geometry omits the nested joint. A model composed only of nested joints leaves the compact bounds without a finite center. Nonzero normals and nonsingular scales are further assumptions of normalization and normal transforms. The format check alone does not prove them. References are `client/MechanicalModel.java:45-129,144-176,179-205,249-278`.

## Sampling and rendering

Compact and final poses are baked per joint. Intermediate frames use binary search, linear translation and scale interpolation and quaternion slerp. The item renderer centers the compact pose. Powered materials with a positive frame duration use a 16-frame strip and full brightness. The chunk model receives the unlit final pose. See `MechanicalModel.java:144-168,207-245,256-278,303-324` and `MechanicalItemRenderer.java:12-20`.

Each new pose or finish owns a fresh section mask. A worker clears its section bit while fetching quads. The live renderer retains the full copy through the completion frame. A late worker for an old pose cannot clear a newer mask. The signal records geometry generation. Actual upload and presentation need independent observation. With an active shader pack, a regular post stays live. See `HardwareChunks.java:14-31,40-84`, `HardwareBakedModel.java:26-40` and `HardwareQuads.java:30-49,56-88`.

## Rails

The carriage lowers, turns and rises over 16 ticks when the angle changes. A constant angle instead interpolates height and aperture together. Mid-motion retargeting samples the old trajectory at the new start. The renderer accepts a server edit time up to five ticks ahead or one motion interval behind. Otherwise it uses the local integral tick. The projected field samples the same aperture positions as the hardware. A missing endpoint falls back to the nominal opening. Wide beams interpolate between outer edges. Single strips normalize the width direction. See `RailMotion.java:5-54`, `RailHardwareRenderer.java:75-116,135-160,171-217` and `RailBeamGeometry.java:33-87`.

`RailRenderer.java:285-317` and `FieldRenderer.java:273-304` calculate the same rectangular clipping interval before expanding a line to a strip. The complete polygon clipping at `PlanarDetails.java:379-431` has different boundary semantics because it includes stroke width. A diagonal touching a corner distinguishes them.

## World and preview

The live tracker uses the camera in local coordinates where supported. Each frame clears the camera and drawn sets. Fallback rendering considers visible bounds for tracked emitters that were missed. During unload, registration removal checks chunk identity, but the subsequent scan removes all tracked entries in the same level at the same chunk coordinates. A delayed unload after a replacement load merits a regression case. See `FieldRenderTracking.java:20-39,52-79,92-126`.

A preview assigns time by emitter identity across the network and restores the previous bindings in a finally block. Its separate detail and weather controls avoid spending the main frame budget. World weather permits 0, 54, 164 or 372 trajectories by preset, or a custom value. Allocation precedes several visibility tests. It does not count rendered vertices. See `FieldRenderClock.java:10-44`, `FieldVisuals.java:25-36` and `FieldWeather.java:30-47,69-100,128-140,198-233`.

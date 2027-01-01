# Changelog

## 1.6.12

- The maximum radius for domes and spheres is now 32 blocks. The default remains 12. Large fields may need more than one power input.
- A fully formed stationary field stops players it blocks from mining, using or placing blocks, launching boats or boarding vehicles through it. The server setting `fields.protectInteractions` controls these checks and defaults to `true`.
- The in-game guide explains when access card changes take effect and shows what happens at an inventory checkpoint when storage is full.
- A Dome Emitter can project beyond the edge of a small Sable ship even when most of the field extends over empty space.
- Standing in a field no longer repeats the passage animation and sound. Leaving and entering again triggers a new passage.
- An arrow stuck in a field produces one impact and remains available for pickup.
- Both posts of a field now count crossings, light their lamp and show what crossed last. A checkpoint can use a chest beside either post.
- The link map, **Connections** and the setup examples work from either post. Opening a field from its second post goes straight to that field's settings.
- **Count each item** works on domes and spheres.
- Fields cast colored light on the ground beside them and glow where they leave a post.
- With shader packs enabled, sparks travel along the edges of **Hex lattice** and its corners light up as the charge passes.
- On flat fields with the **Runic** pattern, the symbols light up clearly as the ring from a hit passes them.
- **Field Rail** fields now have the same thin edge on both sides. A bright line from the opening animation used to stay on one side.
- The **Copper** finish is now copper; it looked the same as the default finish. **Brushed steel** is lighter and shows its brushing.
- Turn off **Impact effect** in **Appearance → Response** to hide the light and ripples where something hits a field. Blocking, damage and sounds keep working.
- Repeated impacts and damage vary slightly in pitch.
- Access cards and badge holders have new icons that show their front in the inventory.
- Filter lists show a sampled mob's name tag while it is nearby, so you can tell named mobs of the same type apart.
- Fields with a projected or fading formation become solid as the picture reaches each block, so you can run onto a new bridge without falling through.
- Help boxes stay out of the way after you click a button, and long headings in the tuner are no longer cut off.
- The Field Tuner uses plainer wording and one name for each thing. Presets say what they do, the example names the mob it tests with, and every switch on the Blocking, Sensor and Damage pages explains itself when you point at it.
- Help boxes for presets no longer show a stray \n between lines.
- **Sensor** and **Damage** have their on/off switch at the top of the page. **Rules for** and **Set own rules** give one direction its own rules, and exceptions moved from **Advanced** to **Exceptions & age**.
- The Blocking, Sensor and Damage pages each explain what they block, detect or damage in place of a shared line about rules.
- The 11 translations match the new wording. Many older lines that described the wrong thing are corrected, and long labels are shortened to fit their buttons.

## 1.6.11

- Fixed rain splashes appearing under sheltered fields when G3Project Doors Reborn was installed. Closed ramps still stop splashes.
- Fixed a startup crash with Immersive Vehicles. Vehicle roofs and powered fields can both provide weather cover.
- **Keep rain out** now stops new snow from accumulating under a fully formed dome, sphere or horizontal rail field. Snow already on the ground stays in place.
- Powered fields can seal rooms for Northstar Redux oxygen sealers. In **Blocking**, clear **Players** to let people walk through the field without venting the room.
- Updated the mod icon and bundled ZeroMods Core 0.1.5, with changes to network updates, filter settings and tutorial playback.

## 1.6.10 beta

- Powered fields stay attached to Sable airships as the deck moves and tilts. On a slope, a player who touches the field head first now sees and hears the impact.
- Fields also follow ships assembled with Create: Aeronautics on NeoForge 1.21.1.
- Impacts on domes and spheres light up individual pixels, hexagons, circuit paths, threads, runes and fireflies. Plasma strands bend around the point of contact.
- Ripples shift the crests in Liquid glass and Ocean. Aurora ribbons brighten where the wave reaches them, and the dark gaps between Event horizon bands stay visible during a hit.

## 1.6.7

- Fixed an intermittent crash when a player approached a sphere or dome in singleplayer.
- Event horizon shows moving bands around domes and spheres with shader packs enabled. The bands remain visible on a wall viewed straight on and bend around impacts.
- Fixed rain splash particles falling through powered domes, spheres and horizontal rail fields with Keep rain out enabled.

## 1.6.6

- With shader packs enabled, Circuitry and Runic show their traces and symbols on domes and spheres. Magnetic flux and Silk show individual strands. Highlights travel along the lines and react to impacts.
- Curved fields reuse shading calculations across adjacent faces when a shader pack is active.

## 1.6.5

- Constellation shows linked stars on walls and horizontal fields. Circuitry shows connected traces with moving pulses. Impacts light up nearby stars and circuits, including with shader packs enabled.
- Shader packs now show individual facets, runes, strands and fireflies on flat fields. Aurora follows the field at any height.
- Patterns stay upright on north-south and east-west rail walls. Event horizon responds to the viewing angle with shader packs enabled.

## 1.6.4

- Newly placed emitters start folded, even when the first server update arrives after the block appears.
- Watch the adult and baby approach separately in the guide. The age filter and crossing counter show which animal triggered the lamp.
- Compare a redstone pulse after crossing with a steady signal during contact. The guide now shows the count as each mob clears the field.
- Try One-way guard from both sides, read the damage and sensor results together and compare all seven hardware finishes in the guide.

## 1.6.3

- Connected rails now share one brightness under shader packs, even when part of a wall is in shadow.
- Post fields have matching top and bottom edges along slopes and steps. Both posts light up together with shaders enabled.
- Sweep follows a single moving edge at full brightness. Choose Fade for a gradual change in opacity.
- Walk onto and off a level bridge from either end without catching on a rail. You can also jump from a field over an open gate. Footsteps and landings still light up the surface. The direction lights option has been removed.
- Switching a field back on restores its links on the next tick. Copied builds keep their hardware assembled even if the destination world has an earlier clock.

## 1.6.2

- Edit a network or one link in a single tuner draft. Switch pages, undo individual changes and check the destination before applying. The tuner asks before discarding unsaved work.
- Use **Test from** to approach from another side without changing **One-way guard**. Damage shortcuts now change only the amount.
- Choose **Presets → Bridge** to make a walkable floor while keeping the sensor and existing exceptions. **Open field** now has one consistent action.
- Adjust coverage and rain protection in **Field**. Changing a look or resetting visual responses keeps the field's shape, size and sound settings.
- Find personal setups and saved looks in **Presets**. Try optional preview audio, quieter menu clicks and individual sound samples. The animated guide follows the new controls.

## 1.6.1

- Try blocking, sensor and damage rules together in **Quick setup**. Watch a mob or player approach from either side. Lamps show the sensor output. **Hide example** gives you a compact menu.
- Choose a ready-made setup or save up to eight combinations in **My presets**. Select the sections to reuse. Access and exception lists stay with each field.
- Undo, redo and reset changes before applying them. Enter an exact damage amount, hit interval or pulse length, or use the step buttons.
- Open **Appearance** directly in live preview. Audition individual events in **Sounds** and choose a sound profile.
- Use **Link map** to select one connection. The new **Quick setup** lesson walks through a one-way guard, a crossing counter and saved presets.

## 1.6.0

- Open **Appearance → Live preview** to try all 17 field patterns. Rotate the field, test an impact with sound, replay formation and save up to six looks on your computer.
- Choose brushed steel, copper, white ceramic, graphite, obsidian or weathered metal for the hardware. Linked devices light up together when the field turns on.
- Fields respond to permitted crossings, impacts, steps and landings. Weather and biome effects are optional.
- Enable **Keep rain out** on formed shells and horizontal rail fields to shelter the area below. Existing fields keep this off.
- Hold the tuner to see a tower’s radius and occupied cells along walls and rails. The field manager shows the pattern, power demand and tower radius.
- Choose a local graphics preset or customize rendering detail, weather effects, refraction and moving hardware. Large fields use simpler meshes at a distance. Repeated contacts send smaller updates.
- Two new animated lessons cover **Live preview** and **Field responses**.

## 1.5.3

- Hex lattice now follows the curve of domes and spheres. Smooth glow brightens at the edges, Drifting pixels moves in small clusters, and Plasma has flowing strands that retain the selected color.
- Impacts send ripples through each pattern. The guide shows the same effects as placed fields.
- Connected walls and rails share continuous patterns. Level spans and terrain-following domes reuse more of their geometry.
- Reduced repeated work when the server checks groups of emitters and rails.

## 1.5.2

- Shortened deployment for emitters, domes and both rail types. Recorded servo sounds follow the new movement and end with a short latch.
- The Field Tuner has a new housing and animated display. Its controls show live status, energy use and detection history together with the selected hardware.
- Open Guide for the current task or All lessons to browse the complete tutorial. New lessons cover corner rails and sound settings.

## 1.5.1

- The Field Emitter, Dome Emitter and Field Rail are now moving mechanical hardware. A newly placed block assembles itself with a mechanical sound, and rails unfold, rise or turn when their field shape changes. Connected rails move together.
- Added the Corner Field Rail. It mounts against two faces, and four connected corner rails form a flat rectangular floor or window.
- Renamed the Projection Tower to Dome Emitter. Its dome follows the terrain beneath it.
- The tuner overview shows the selected device, field color, formation and energy capacity.
- Items use the folded hardware you see when you place them. The mechanisms have new metal and ceramic surfaces, sliding covers and telescoping guides.
- Connected rails share nearby motor sounds. Mechanical sounds have subtitles.
- Settled hardware uses smaller chunk meshes, and motion stays smooth in older worlds.
- Servers can set the maximum distance between linked posts or rails (default 20 blocks). Clients can set how far away fields are drawn (default 128 blocks).

- Fixed a server crash ("Invalid network property") once a network reached about 50 emitters. Emitter identities now have their own saved data; existing worlds convert on their own.
- Fixed the same crash for networks with large settings, such as long filter lists or many per-direction rules. Network settings now have their own saved data as well.

- Add datapack field presets, reusable filters, operator commands and optional server-side KubeJS controls/events. Preset locks persist with networks and prevent tuner overrides.

- Prevent an open tuner from overwriting another manager's unrelated changes. Conflicting edits refresh to the server value with an inline notice; instant apply remains enabled.

- Persist shared network settings across joins, reconnects and world loads, including switched-off fields.
- Let one redstone input control a connected group of posts or rails. Show server-reported group energy and the actual reason a field is stopped.
- Show relative direction controls at every post in an enclosed perimeter.

- Blocking, detection and damage rules can name directions relative to the area the posts enclose, as Outside → Inside and Inside → Outside, instead of as world directions. One setting then reads correctly on every side of a perimeter and survives moving or rotating it, where world directions need a separate setting per side. World directions remain the default and are unchanged. The relative choice appears only where the posts enclose an area.
- Facing rails now link only when they choose each other, the same rule posts follow. Three rails in a line could previously give one rail a span reaching past its neighbour, which made the group look different depending on which rail was read and could switch its power on and off every tick.
- A field given rules of its own can be returned to the group rules from the Connections tab. Previously there was no way to undo a per-field rule, so later group-wide changes silently skipped that field forever. Rules kept for a partner that has since been removed are now dropped as well.
- Water and lava now stop at a powered field. Previously a fluid destroyed the field cell and took its place, leaving a permanent gap because the rebuild only refills air.
- Detection pulses trigger immediately and never queue. Simultaneous crossings share one pulse; further crossings refresh its duration. Item counting still updates the lifetime counter independently. Removed the pending-signal display and discard old saved pulse queues.
- The detection output face, checkpoint storage and formation origin of a group no longer move when a buffer empties or a redstone signal changes. They stay with the same emitter until the field is changed or broken. On an existing world the first rebuild may move a group's formation origin and its "connect redstone at" hint once, to the lowest post in the group, after which they stay put.
- A mount and its riders are now checked together. A field that stops the rider or the vehicle stops the whole group, so a blocked player can no longer cross on a horse, boat or minecart. Inventory checkpoints check riders the same way. A rider with passage rights, the exempt owner or an access badge holder, takes the group through.
- Fixed a crash when a post was placed directly above another post. Links between posts are now mutual, and stacked posts link to the post closest to their own height.
- The redstone input reads from any side except the output face by default. A single side can still be chosen.
- The Power tab now says what a stopped field is missing: no energy, not enough energy for the group, or the redstone condition. Mode names and help make clear that redstone switches fields and FE powers them.
- The tuner header shows the mod version.
- Connected emitters and rails now share one set of settings. Changes made from any block of a group apply to the whole group, and newly placed posts and rails adopt the group's settings when they link up. Previously a post applied changes to itself only, so blocking and detection rules could differ between the sides of one perimeter depending on which post was opened. The "Change settings for" toggle is gone; link-specific rules still work.
- Added translation support for tuner menus, filter editors, help, animation names, item instructions, configuration labels, and server messages.
- Separated control identities and filter purposes from display text. Organized tuner controls into tab builders and shared UI constants.
- Added fitted labels with full hover text for longer translations.
- Preserved translatable detection messages across saves. Existing custom names and legacy detection text remain readable.
- Updated menu-response networking; clients and servers must use the matching mod build.

## 1.1.0

- Projection towers create hollow spherical fields or domes. Domes reach four blocks below their base to meet nearby terrain. Surface rails form bridges level with adjacent full blocks.
- Multiple contacts produce simultaneous impact ripples. Intersections brighten on walls and bridges.
- Six field formation animations, including plasma dissolve, work independently of the selected field texture. Added visual styles, color presets and sound controls.
- Adjustable contact damage with directional filtering and fizzle effects.
- Separate directional rules and allow/block lists for players, mobs and items. Compatible recipe browsers can drag items and spawn eggs into filters.
- Private networks by default, invited managers and optional public management. Passage badges and access groups remain separate from management permissions.
- Access badges, a badge holder and a tuner keybind, with optional wearable-slot integration where supported.
- Inventory checkpoints can detect contraband, deny passage, drop matching items on the entry side, or transfer them into adjacent storage. Overflow dropping is optional.
- Reorganized tuner controls with immediate updates, clearer filter explanations and scaling for smaller windows. Revoked managers lose access to open controls immediately.
- ZeroMods Core is bundled. No separate Core download is needed.

## 1.0.0

First release for Minecraft 1.21.1 on NeoForge.

- Field Emitters: five-block posts that link to other posts up to 20 blocks away in the four cardinal directions and project a five-block-high field that follows the terrain between them.
- Field Rails: surface-mounted strips for any block face. Opposing rails up to 20 blocks apart span a one-block-wide field, and adjacent rails join into a single wall, floor or ceiling.
- Field Tuner: opens emitter controls, manages every loaded field remotely, samples mobs and players for filters, and cycles field colors.
- Blocking filters by category (hostile, passive, players, drops, nonliving) with optional age, entity type or tag, item, UUID and scoreboard tag details, movement direction rules, inversion and owner exemption.
- Detection with crossing pulses or presence output on a chosen redstone face, per-item or per-stack counting and a lifetime crossing counter.
- Per-link rule overrides, redstone enable modes, colors, ambient animation and optional block light.
- Forge Energy input on every emitter and rail. Defaults: 2 FE per field block each tick, 100,000 FE storage and 10,000 FE/t transfer, adjustable in the server config.
- Survival recipes for the emitter, rail and tuner, a Field Emitters creative tab, and drops for every emitter section.

# Controls and the tuner

Right-click an emitter with an empty hand or the Field Tuner to open its controls. Start with **Quick setup** in Overview. You can try a change without affecting the world. **Apply changes** sends your draft to the field. **Cancel** discards the draft. Overview switches, the **Advanced** editor and the management screens save changes as you make them.

## Try a setup

1. Choose **One-way guard**. On a straight wall, the travel label shows the guarded direction. Around an enclosure the guard faces inward. A hostile mob stops, the contact signal lights the lamps and the field can deal 2 HP of damage.
2. Choose **Reverse**. The same mob approaches from the other side. Use **Test as** to change the example or Shift-click to go back. Select **You** to check your own inventory and cards. A simulated visitor carries the item in your off hand. The examples assume the field is fully formed and powered.
3. Open **Blocking**, **Sensor** or **Damage**. The highlighted categories are selected. **Travel** edits the rule. **Reverse** changes only the example. A contact signal can light a lamp even if the mob cannot cross. A crossing pulse needs the entire mob to get through.
4. Click a number to enter an exact value. Use the minus and plus buttons for one step or hold Shift for ten. Twenty ticks equal one second. For damage, 2 HP equals one heart.
5. Choose **Apply changes**. To use the controls without the animated scene, choose **Hide example**. **Show example** brings it back.

**Undo** reverses one edit or an entire preset. **Redo** puts it back. **Reset section** restores defaults for that section. **Reset all** asks for confirmation before resetting rules, exceptions, redstone, sound, appearance and rain protection. It keeps access, checkpoint settings, stored energy, size, counters and individual connection overrides. On a single connection it only resets that connection’s rules.

## Save a setup

Open **My presets**, pick one of eight slots, name the setup and select the sections you want. **Save** writes the selected settings to this computer. To make a copy, load the setup and save it to a different slot. **Rename** changes just the name. Replacing or deleting a saved setup asks for confirmation.

Select the sections you want to reuse and choose **Load**. The result is a draft. Check it before applying. Access, named exceptions, individual direction overrides, inventories, energy, checkpoint rules and size stay with the destination. If the saved sensor output would conflict with the input face, the current output is kept. Use **Appearance → Presets** for six separate slots devoted to looks.

## Tabs

- **Overview:** turn the network on or off, check its energy and status, and choose when it responds to redstone.
- **Blocking:** choose what the field stops, including travel directions, categories and lists.
- **Sensor:** choose what triggers detection, the signal type, output side and pulse length. You can also reset the crossing counter here.
- **Damage:** turn contact damage on or off, choose what it affects, and set damage per hit, hit interval and particles.
- **Appearance:** choose colors, patterns and formation animations. This page also controls field visibility, nearby lighting and direction guides.
- **Sounds:** choose a sound set or turn off individual sound types.
- **Connections:** edit network defaults or one connection. For rails, choose the field shape or apply **Bridge mode**. For towers, choose the shape and radius.
- **Access:** open Field management, Access cards or Inventory checkpoint.

## Filter details

Choose **Advanced** in Blocking, Sensor or Damage to see the category buttons above two exception lists, such as **Always allow** and **Always block**. See [Blocking filters](Filters.md).

Open **Travel directions** to restrict movement or edit a particular direction. Choosing a direction only changes the view. Choose **Custom filter** to give it separate rules. **Age** and **Details** are on the main filter page. Details opens UUID and scoreboard-label restrictions for the checked categories. Press **+** on a list to add entries, including sampled mobs and players. Returning from these screens keeps the restrictions active.

In Sensor, **Redstone & counting** contains the output side, pulse length and crossing counter. Pulse length appears only in pulse mode. In Damage, **Damage settings** contains the amount and hit interval.

### Live preview

Open **Appearance** to go straight to the live preview. If you selected a single connection, switch back to **Network defaults** in **Connections** first. Drag the preview to rotate it. Click the field to test an impact or choose **Replay** to see the field form. **Day** and **Night** change the preview background.

| Tab | What it changes |
|---|---|
| **Field** | **Pattern** chooses the look of the active field. **Formation** chooses how it appears when powered. Try the color swatches, intensity and Aurora palettes. |
| **Hardware** | **Finish** changes the physical posts, towers and rails. Switch between folded and deployed views. **My default** applies locally to items and hardware set to **Default finish**. |
| **Response** | Choose weather, biome and passage effects. Towers also have shape and radius controls. Rails have footsteps and direction lights. |
| **Presets** | Name a look and save it to one of six local slots. Loading it keeps access, radius, power rules and rain protection intact. |
| **Graphics** | Choose a local quality preset. **Custom** lets you adjust **Rendering detail**, weather effects per frame, refraction and moving hardware. Higher rendering detail smooths curves and adds fine effects without changing anyone else’s view. |

**Apply changes** updates the field. **Cancel** discards edits to the field. A preset you already saved stays on your computer. In **Appearance → Advanced**, use **Custom colors** for hex values and separate effect colors. **Display options** controls field visibility, lighting and tuner guides.

**Passage effect** shows where a permitted player crosses. Use **Blocking** to decide who can cross. **Keep rain out** affects the world under a formed dome, sphere or horizontal rail field. Rain effects alone leave the weather unchanged.

Hold the tuner near a tower to see the radius marks. Gold marks along walls and rails identify occupied cells, such as an open gate, where the field still blocks movement.

Inventory checkpoint separates **Players & directions** from **When contraband is found**. Storage controls appear when confiscation is set to send items to adjacent storage.

## Networks and individual connections

Connected emitters share settings. A newly linked emitter inherits the network's settings, even when the field is off.

Use **Overview → Link map** to select a numbered endpoint, then choose **Test this connection**. The map shows links from this emitter. Coordinates include height.

In **Connections**, select **Network defaults** to edit the whole network. Select a particular connection to give it different Blocking, Sensor or Damage filters. **Use network defaults** removes that connection's custom filters. Appearance, power and redstone settings apply to the network.

Settings survive world reloads. If two networks reconnect, the most recently edited settings are used. Connection-specific filters remain attached to their connections.

## The Field Tuner

- **Right-click an emitter** to open its controls.
- **Right-click the air** to open the Field Manager. Select a loaded field to rename it or open its controls remotely.
- **Sneak-right-click a mob or player** to sample it, or sneak-right-click the air to sample yourself. Then press **+** on a filter list and choose **Add sampled individual** for that entity or **Add sampled type** for its type.
- **Sneak-right-click an emitter** to cycle its color.

Set an **Open Field Tuner** key in Minecraft's Controls menu to open it from your inventory. With Curios installed on a supported loader, you can also equip it in a Curios slot.

While holding the tuner, arrows show the blocked and allowed travel directions. Amber means blocking is enabled; green means it is disabled. The filters still decide which entities are affected. Turn the arrows off with **Direction guides** under Appearance → Advanced → Display options.

## Editing together

Managers can edit different settings at the same time. If someone changes the same setting while you are editing it, the tuner refreshes it and asks you to retry. A player, mob or item list is saved as one setting, so two edits to the same list cannot be combined automatically.

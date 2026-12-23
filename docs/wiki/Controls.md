# Controls and the tuner

Right-click an emitter with an empty hand or the Field Tuner. The header shows the network or individual link you are editing. Field settings share a single draft. Switch pages to combine changes, then choose **Apply to network** or **Apply to link**. **Discard** leaves the field unchanged. Closing the tuner with a pending change asks for confirmation.

## Try a crossing

1. Open **Presets** from the sidebar or **Choose a preset** on Overview. Select **One-way guard**. A hostile mob approaches the field. Look below the example for the blocking, sensor and damage results. A contact signal can light a lamp even if the creature cannot cross.
2. Change **Direction**. The same mob can pass from the other side. **Test with** changes the visitor. Shift-click to step back. **You** uses your own inventory and cards. A simulated visitor carries the item in your off hand.
3. Use **Guarded direction** to turn the guard around. This changes the preset itself. To tune just one rule, open **Blocking**, **Sensor** or **Damage** and choose **Active directions**.
4. The example assumes the field is fully formed and powered. Try **Replay** or **Pause**. **Preview sound** plays sounds in the example. **Hide example** switches to a compact menu.
5. Check the pending sections in the footer and apply. Use **Open field** in Presets to clear the default blocking categories and turn off damage and detection. Check any explicit exceptions and link overrides separately.

**Undo** reverses one change, including a whole preset. **Redo** restores it. **Reset section** affects the current section. In Presets, **Reset all** asks before resetting rules, exceptions, redstone, sound, appearance and rain protection. Access, inventory checkpoints, energy, size, counters and individual connection overrides stay in place. On a single connection only the link's rules are reset.

## Save and reuse a setup

- **Built-in** offers starter settings. **Recent** shows the last six built-in choices used during this game session.
- **My presets** has eight slots. Select a slot, enter a name and select the sections to include. **Save preset** writes a copy on this computer. **Load** places the chosen sections in your draft. **Rename** changes the name. To copy a setup, load it and save to another slot. Replacing or deleting a saved setup asks for confirmation.
- **Looks** holds six visual presets, including looks saved in earlier versions. Loading one leaves sound, size, power rules and rain protection unchanged.

Local files survive discarding a field draft. Access, named exceptions, individual direction overrides, inventories, energy, checkpoint rules and size stay with the destination. If a saved sensor output would conflict with the input face, the current output is kept.

## Where to make changes

| Page | Controls |
|---|---|
| **Overview** | Enable the network, see energy and operating status, and set the redstone input. |
| **Field** | Set tower shape and radius or rail orientation. Turn on **Keep rain out** to block rain and prevent snow buildup below a fully formed dome, sphere or horizontal rail field. Existing snow stays in place. |
| **Blocking** | Choose which categories the field stops. |
| **Sensor** | Set **Redstone signal**, **Signal side**, stack counting and pulse length. A pulse requires a complete crossing. Queue a counter reset in **Exceptions & age**. |
| **Damage** | Choose targets, enable contact damage, and set the amount and interval. The HP shortcuts change only the amount. Two HP equal one heart. |
| **Sounds** | Choose a sound set, enable events and audition individual sounds. Passage sound requires the passage effect in **Appearance → Response**. |
| **Connections** | Open the link map and choose a single connection to give it its own rules. |
| **Access** | Open Field management, Access cards or Inventory checkpoint. Management actions and issuing or revoking cards take effect separately from the draft. |

## Filter details

Blocking, Sensor and Damage have independent filters. They start with one set of rules for all directions. Click **Rules for** to pick one direction, then **Set own rules** to change only that direction. **Active directions** selects the directions the rules cover. **Exceptions & age** opens the exception lists, the age setting and **One entity or label**. Choose **+** to add an entry, including a sampled mob or player. See [Blocking filters](Filters.md).

Click a numeric value to enter an exact amount, hit interval or pulse length. Hold Shift while stepping to change it faster. Pulse length is available in pulse mode.

### Appearance

Drag the example to rotate it. Click the field to test an impact or choose **Replay** to watch it form. **Day** and **Night** affect only the preview background.

| Page | Controls |
|---|---|
| **Patterns** | Choose a pattern, color, intensity and formation animation. Aurora also offers palettes. |
| **Hardware** | Change the finish and compare folded and deployed hardware. **My default finish** applies locally to items and hardware using **Default finish**. |
| **Response** | Choose weather, biome, impact, approach and passage effects. Turn off **Impact effect** to hide the light and ripples where something hits the field; blocking, damage and sounds keep working. Rails also react to footsteps and landings. Rain effects alone leave the weather unchanged. |
| **Graphics** | Set local quality. **Custom** exposes rendering detail, weather effects per frame, refraction and moving hardware. |
| **Advanced** | Enter hex colors, set a separate effect color and control lighting, visibility and direction guides. |

Hold the tuner near a tower to see the radius marks. Gold marks along walls and rails identify occupied cells, such as an open gate, where the field still blocks movement.

Inventory checkpoint separates **Players & directions** from **When contraband is found**. Storage controls appear when confiscation is set to send items to adjacent storage.

## Networks and individual connections

Connected emitters share settings. A newly linked emitter inherits the network's settings, even when the field is off.

Use **Overview → Link map** to select a numbered endpoint, then choose **Edit link**. The map shows links from this emitter. Coordinates include height.

In **Connections**, open the **Link map** and pick a connection to give it its own Blocking, Sensor and Damage rules. **Use network rules** removes them again. **Edit whole network** goes back to the settings every connection shares. Appearance, power and redstone settings apply to the network.

Settings survive world reloads. If two networks reconnect, the most recently edited settings are used. Connection-specific filters remain attached to their connections.

## The Field Tuner

- **Right-click an emitter** to open its controls.
- **Right-click the air** to open the Field Manager. Select a loaded field to rename it or open its controls remotely.
- **Sneak-right-click a mob or player** to sample it, or sneak-right-click the air to sample yourself. Then press **+** on a filter list and choose **Add sampled individual** for that entity or **Add sampled type** for its type.
- **Sneak-right-click an emitter** to cycle its color.

Set an **Open Field Tuner** key in Minecraft's Controls menu to open it from your inventory. With Curios installed on a supported loader, you can also equip it in a Curios slot.

While holding the tuner, arrows show the blocked and allowed travel directions. Amber means blocking is enabled; green means it is disabled. The filters still decide which entities are affected. Turn the arrows off with **Direction guides** under Appearance → Advanced.

## Editing together

Managers can edit different settings at the same time. If someone changes the same setting while you are editing it, the tuner refreshes it and asks you to retry. A player, mob or item list is saved as one setting, so two edits to the same list cannot be combined automatically.

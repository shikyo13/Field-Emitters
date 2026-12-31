# Field Emitters localization and tutorial playback

NeoForge ab96b8a5. The client package is `src/main/java/com/zerotheabsolute/fieldemitters/client`. Language files live under `src/main/resources/assets/fieldemitters/lang`. Paths below are relative to those two directories.

## From a rule to its help text

A sensor that inherits the shared filter needs different wording from a sensor with a private direction. Both also need different wording from a wall that blocks passage. The client selects the relationship first and the purpose second.

1. In `SetupScreen.rules` (394-418), all directions share the base filter until a direction gets its own copy. Selecting an inherited direction leaves the filter read-only. Creating a rule copies the base through save and load. Removing the copy requires confirmation. A relative enclosure disables the direction selector.
2. `SetupScreen.scopeNote` (472-477, displayed at 709) first checks relative enclosure, then the shared selection, then whether the effective filter is the base. The four results are `enclosed`, `allDirections`, `sameAsAll` and `oneDirection`. Only the last takes the world direction as an argument.
3. `SetupScreen.pageText` (466-469) uses `ControlTab.wordingKey` (31-46). The suffix is the root-locale lower-case purpose. Only blocking, sensor and damage are valid here. Passing another tab throws. For an inherited sensor the full key is `screen.fieldemitters.setup.sameAsAll.sensor`.
4. `UiText.text` (9-11) resolves the component to a string on the client. No branch in these methods retries the former generic key. A stale translation can therefore exist on disk and still never supply the requested wording. The final on-screen fallback depends on the loaded language resources.

| English key family after `screen.fieldemitters.` | Selection in the client | English reference |
|---|---|---|
| `targets.category_help` | Exception list heading explanation in `ControlScreen.categoryListControls` 598-606 and `FilterListPanel.text` 32-34. The winning exclusion is named separately for each purpose. | `en_us.json` 729-731 |
| `pages.directions_note`, `pages.direction_note` | `ControlScreen.filterControls` 565-575 clears the direction on a relative enclosure, then chooses plural for no selected direction or singular otherwise. Prefix added at 724-726. | 769-774 |
| `setup.advancedHelp`, `setup.travelHelp`, `setup.scopeHelp` | `SetupScreen` 329, 407-417, 425-430, 712. A direction can be active and still inherit the rule. | 980-982, 986-991 |
| `setup.inheritSide` | `SetupScreen` 414-417 asks before removing a custom rule. | 1040-1042 |
| `setup.allDirections`, `setup.sameAsAll`, `setup.oneDirection`, `setup.enclosed` | `SetupScreen.scopeNote` 472-477. | 1065-1076 |

All twelve NeoForge catalogues in this revision have 1,112 distinct keys. The string argument positions agree with English, including the two Chinese damage summaries that use reordered indexed placeholders for amount and interval. The earlier b4df36bd English file already had 1,112 entries. Its eleven translations each had 1,091, with 33 missing and 12 obsolete keys. That mismatch is historical. The four other loader revisions use a different set of 1,091 keys across all twelve languages. Their call sites still use the generic wording. Key parity cannot establish translation quality or fit.

**Reset confirmation.** The section reset at `SetupScreen.java:323-326` asks only when the page precedes Sound and the draft contains details. It passes the current title and resets that page on acceptance. Otherwise the reset is immediate. The current translated setup.resetHelpRule strings retain the title argument. The earlier eleven translations dropped that argument. The Forge and Fabric implementations instead call the generic reset message with no argument. The caller and language files must change together.

## From the Guide button to a checkpoint lesson

`ControlScreen.guide` (227-255) flushes pending text into the draft and cancels polling (`applyPending`, 1013-1033). It does not invoke the separate Apply action at 1039. The directions detail page always opens Directions. Overview and Field choose the tower lesson, corner or straight rail lesson, or initial setup according to the block. Access opens Cards. All lessons opens `LessonIndex`, which permits choosing a different subject.

`tutorial/FieldTutorial.open` (26-30, 66-76) rejects an unknown chapter before replacing the current screen. It builds all 23 chapters with one renderer and gives the parent screen, localized title and keys, initial chapter index and version 1 lesson to the Core tutorial screen. Each chapter has four illustrated steps except Checkpoint, which has five. The constructor inserts a controls preview before the third step of Setup and Rails, before the second of Towers, or before the first of the subjects listed at 38-39. Cards adds an Apply preview before its third step. Checkpoint puts both its controls and Apply previews before its first step (34-42, 89-108).

The checkpoint lesson illustrates denial with three TNT and six bread, a permitted crossing with bread alone, transfer to a chest, a full chest holding the visitor, and dropping the refused items on the entry side (`pl_pl.json` under screen.fieldemitters.guide). `tutorial/FieldTutorialScenes.AccessFrame.at` (379-390) derives contact from the local playhead and the visitor's arrival time. Zero-based steps 0 and 3 stop the visitor. Step 2 transfers at contact and step 4 drops at contact. `accessScene` (393-412) draws the held stack, chest, impact or falling item. Seeking backwards recomputes the frame. No server inventory operation is exercised by that scene. Actual transfer and failure handling belong to [Checkpoint behavior](Checkpoints.md).

## Timing and failed highlights

`FieldTutorial.readingSeconds` (16-23, 48-64, 102-116) counts whitespace-separated tokens containing Latin or Cyrillic letters at 3.1 per second and Han, Hiragana, Katakana and Hangul code points at 6.5 per second. It adds half a second and a quarter second per recognized punctuation mark after the first, capped at one second of punctuation delay. The greater of that estimate, four seconds and the animation minimum is rounded up to a half second. A new script outside those groups may get only the minimum and punctuation allowance. A mixed token can contribute to both terms.

`Chapter.segment` and `render` (119-145) advance at the segment end and retain the last segment past the end. Captions and images use the same time. Controls and sound scenes bypass the ordinary progress markers. `TutorialTunerPreview` 50-71 chooses Apply, a panel target, the item-add button or a control. If no widget is selected, including before the tab opens, it resolves the tab caption and takes the first child widget whose rendered label exactly matches. Duplicate labels can select another widget. No match throws at line 70. Reopening the lesson can reproduce the same lookup. A retained tab reference avoids dependence on translated copy.

## Maintenance and verification

| Change | Related change | Focused acceptance case |
|---|---|---|
| Rule vocabulary in `ControlTab.wordingKey` | The eleven key families above, including the direction argument | Exercise all three purposes with shared, inherited, custom and enclosed rules. Verify the winning exception in each. |
| Section reset in `SetupScreen` | `setup.resetHelpRule` in every catalogue | Add an exception, open each confirmation, verify the correct localized title and cancel. Reopen and confirm only that section resets. |
| Lesson or caption in `FieldTutorial` | Chapter routing, preview control identity and `FieldTutorialScenes` | Reopen after the language resource reload, resize during the tab transition and seek across the contact frame in both directions. |
| Unit terminology | `pl_pl.json` damage labels and summaries | Compare the same hit in the input, summary and preset card. HP and PŻ need a consistent convention. |

Existing `docs/LOCALIZATION.md` 10-26 remains useful for resource packs, preserving identifiers and resolving text on the client. Its rule against using visible labels for identity needs the preview caveat above. `ControlScreen.edited` 1035-1037 also clears a notice by comparing it with the translated applied message. A change to display text should leave navigation and state independent of these comparisons.

[Documentation index](index.md) · [Editor behavior](Editor.md)

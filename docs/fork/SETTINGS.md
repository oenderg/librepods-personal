# Settings in the New UI

Every setting of the shared pages in `:ui` is defined once, in `SettingSpecs.kt`. Its row takes the texts from there. Search finds it by the same texts, shows where it is, scrolls to its row and lights it up.

## Add a setting

1. Add the texts to `android/ui/src/main/res/values/strings.xml`. Keywords are more words to find it by, separated by commas.

   ```xml
   <string name="lpui_wind_reduction">Wind Reduction</string>
   <string name="lpui_wind_reduction_description">Reduce wind noise during calls</string>
   <string name="lpui_wind_reduction_keywords">storm, outdoors</string>
   ```

2. Define it in `SettingSpecs.kt`, next to the others on its page.

   ```kotlin
   val WindReduction = setting(
       key = "wind_reduction",
       title = R.string.lpui_wind_reduction,
       page = SubRoute.Microphone,
       description = R.string.lpui_wind_reduction_description,
       keywords = R.string.lpui_wind_reduction_keywords,
   )
   ```

3. Give it a row on that page.

   ```kotlin
   SwitchRow(
       setting = SettingSpecs.WindReduction,
       checked = state.windReduction,
       onCheckedChange = { state.windReduction = it },
       dark = dark,
   )
   ```

   Put the rows into a `SettingGroup`, each in `row(SettingSpecs.…) { … }`. It draws the dividers and leaves out what isn't available, along with the group if nothing is left.

   A setting of the AirPods themselves belongs to `DeviceSettings` instead of `LibrePodsUiState`: add its value there, a `SettingChange` for it, and call `actions.change(…)`. The demo then keeps it by itself.

`SwitchRow`, `DropdownRow` and `NavRow` take a definition. Anything else, such as a slider or a whole group of options, goes into `SettingSlot(SettingSpecs.WindReduction, dark) { … }` and uses the definition's `title` itself.

## Add a page

Add it to `SubRoute`, with its title and the page it's opened from. Then add a `link(…)` to `SettingSpecs.kt` and a `NavRow` for it. The compiler points out the other places. Search opens the page itself, not the row.

## When a setting is missing

These decide both about the row and about search:

- `supportedBy`: whether the AirPods have it, such as `{ it.equalizer != null }`.
- `demoOnly`: it doesn't do anything real yet. Only the demo has it. Remove this once it's connected in LibrePods.
- `notReady`: like `demoOnly`, but LibrePods lists it too, greyed out with "Not available yet". Remove this once it works there.
- `reveal`: another setting has to be changed first. Use `SettingSpecs.WindReduction.isShown(state)` for the row. Search still lists it, and leads to the other setting while it's hidden.
- An empty page: a row that opens a page with nothing on it is left out. The host's own links to old pages (`hostRows`, at the end of a page) count as something.

A row that isn't available leaves itself out, and `SettingGroup` takes care of its divider.

Settings that need connected AirPods are listed either way, greyed out while the AirPods are away. That's the default for everything behind the AirPods tab; `needsConnection = false` turns it off.

## Connect a setting to real AirPods

`presentation/airpods/AirPodsSettings.kt` in `:app` holds both directions: `deviceSettings()` reads the values, `toControlChange()` says what to send, `savedIn()` what LibrePods keeps itself. Leave a value null if the model doesn't have it. Settings the AirPods never report go into `NeverReported`, so that LibrePods remembers what it sent. Then remove the old page from `oldPagesFor` and add the new one to `ConnectedPages`, both in `AirPodsPage.kt`.

## Languages

Search matches the title and keywords of the app's language, and the English ones too. Case and accents don't matter. The texts are looked up once when search opens. The app is English only so far.

## Tests

`SettingSpecsTest` fails if a definition has no row, can't be found, shares its key, or is on a page that nothing opens. It also fails for a text that isn't in the string resources. `SettingRowsTest` opens every page on a device or emulator and checks the rows themselves, see [`BUILDING.md`](BUILDING.md).

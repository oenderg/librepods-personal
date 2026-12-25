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

   One choice with long options or a note, such as Incoming Calls, opens a bottom sheet from a `NavRow` with `opensChoices`. Keep the sheet outside of `SubPageScaffold`, so that it isn't greyed out, and remember whether it's open by the pair's ID.

   Put the rows into a `SettingGroup`, each in `row(SettingSpecs.…) { … }`. It draws the dividers and leaves out what isn't available, along with the group if nothing is left.

   A setting of the AirPods themselves belongs to `DeviceSettings` instead of `LibrePodsUiState`: add its value there, a `SettingChange` for it, and call `actions.change(…)`. The demo then keeps it by itself.

`SwitchRow`, `DropdownRow` and `NavRow` take a definition. Anything else, such as a slider or a whole group of options, goes into `SettingSlot(SettingSpecs.WindReduction, dark) { … }` and uses the definition's `title` itself.

## Add a page

Add it to `SubRoute`, with its title and the page it's opened from. Then add a `link(…)` to `SettingSpecs.kt` and a `NavRow` for it. The compiler points out the other places. Search opens the page itself, not the row.

## When a setting is missing

These decide both about the row and about search:

- `supportedBy`: whether the AirPods have it, such as `{ it.equalizer != null }`.
- `demoOnly`: it doesn't do anything real yet. Only the demo has it. Remove this once it's connected in LibrePods.
- `notReady`: it doesn't work yet. LibrePods and the demo list it greyed out with "Not available yet". Remove this once it works in LibrePods.
- `reveal`: another setting has to be changed first. Use `SettingSpecs.WindReduction.isShown(state)` for the row. Search still lists it, and leads to the other setting while it's hidden.
- `offeredBy`: whether this app has it at all.
- An empty page: a row that opens a page with nothing on it is left out. The host's own links to old pages (`hostRows`, at the end of a page) count as something.

A row that isn't available leaves itself out, and `SettingGroup` takes care of its divider.

Settings that need connected AirPods are listed either way, greyed out while the AirPods are away. That's the default for everything behind the AirPods tab. Set `needsConnection = false` for what the host app keeps itself, and for every row that leads there: `SettingSlot` then keeps the row usable on a page that is greyed out.

A switch that needs something on the phone, such as LSPosed, is a `NeedingSwitchRow`. Without it, the switch says what is missing and can only be turned off.

## Connect a setting to real AirPods

`presentation/airpods/AirPodsSettings.kt` in `:app` holds both directions: `deviceSettings()` reads the values, `toControlChange()` says what to send, `savedIn()` what LibrePods keeps itself. Leave a value null if the model doesn't have it. Settings the AirPods never report go into `NeverReported`, so that LibrePods remembers what it sent. If the AirPods can be asked for it, as in `HearingSettings.kt`, ask when its page opens: null then means unknown, and its row is greyed out instead of left out, so `supportedBy` has to go by the model. Then remove the old page from `oldPagesFor` and add the new one to `ConnectedPages`, both in `OldPages.kt`.

## Connect a setting of the app

What LibrePods itself reads belongs to `AppSettings` in `:ui`. `presentation/main/LibrePodsAppSettings.kt` in `:app` reads and writes it where the service and the old design keep it, and only writes what was changed. Add it to `reset()` there too. How the new design looks belongs to `LibrePodsUiState` and its `reset()`; `ResetTest` fails if one is missing.

## Connect a setting for all AirPods

Settings behind the AirPods tab that LibrePods keeps itself for every pair, such as the hi-res microphone, belong to `CommonSettings` in `:ui`. `presentation/main/LibrePodsCommonSettings.kt` in `:app` reads and writes them where the service and the old pages keep them. New ones go into `AirPodsPreferences` (`services/`), which the service reads. A changed database would lock out older versions. "Reset App Settings" leaves them alone.

## Settings that need a permission

Set `permission` in `SettingSpecs.kt`. Its switch then only shows on if the setting is on and the permission is granted. Otherwise it has a red hint, and a tap asks for the permission. New ones go into `AppPermission` in `:ui` and `Permissions.kt` in `:app`.

## Live values

What only matters while a page is visible is a `Flow` in `DeviceActions`, such as `heartRate(…)`. The page collects it with `collectAsStateWithLifecycle`, and the host app only does the work while it's collected.

## Languages

Search matches the title and keywords of the app's language, and the English ones too. Case and accents don't matter. The texts are looked up once when search opens. The app is English only so far.

## Previews

`PagePreviews.kt` in the debug sources of `:ui` shows pages with made-up values. Render them without a phone, from `android/`: `android preview render :ui -o <dir> --fqn <name>`. COUI-Kit's glass crashes the renderer, so previews use the plain buttons (`supportsGlass`).

## Tests

`SettingSpecsTest` fails if a definition has no row, can't be found, shares its key, or is on a page that nothing opens. It also fails for a text that isn't in the string resources. `SettingRowsTest` opens every page on a device or emulator and checks the rows themselves, see [`BUILDING.md`](BUILDING.md).

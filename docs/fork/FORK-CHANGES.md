# Fork Changes (`fork` vs. `upstream/android/rewrite`)

Base: `upstream/android/rewrite` (`2e244d3`, `2.0.0-alpha.4`).
This document summarizes the fixes and features carried on `oenderg/librepods-personal` (`fork`).

## What needs root, LSPosed or ColorOS
These parts need more than [LibrePods itself does](../../android/README.md#root-requirement). The fork is tested on a OnePlus 13 (ColorOS 17) with AirPods Pro 3.

| Needs | For |
|---|---|
| LibrePods installed as a privileged system app (root module) | *Disconnect When Not Wearing*, taking the phone's place back after a break, connecting only LibrePods' link when the case opens, the hi-res mic, ColorOS native battery |
| LSPosed, scope Bluetooth | *Act as an Apple Device* (needed for multi-device use, Loud Sound Reduction and customized Transparency), staying away while both buds are out, *Use These Rules When Bluetooth Turns On*, the hi-res mic for assistants, ColorOS native battery |
| LSPosed, scope System Framework | App calls on the hi-res mic |
| ColorOS | Native battery in the status bar and Bluetooth settings, the first-squeeze fix (both also need LSPosed) |

## Multi-Device Handoff & Apple Smart Routing
- **Active-A2DP handoff & Apple Smart Routing handshake (`ac2a1c9`, `8e596a1`):**
  - Reverses little-endian MAC bytes in `AudioSourcePacket` and fixes the OPACK length byte for `"YES"` in `AACPManager.sendMediaInformataion()` (upstream `#943`).
  - Releases the ACL/AACP link on Android Bluetooth Settings → Disconnect after a 3 s grace window (only when LibrePods didn't release audio itself), and only attaches AACP in the background when A2DP/HFP is connected or connecting (upstream `#921`).
  - Guards `alwaysConnectWhenAccessoryDisconnected` to require `AccessoryState.Disconnected` (upstream `#942`).
  - Yields audio to other Apple hosts via `AudioManager.setPreferredDeviceForStrategy(TYPE_BUILTIN_SPEAKER)` on non-call strategies when `MODIFY_AUDIO_ROUTING` is granted (keeping A2DP attached in `AudioPolicyManager` to shave ~300–440 ms off takeover latency, with automatic fallback to `removeActiveDevice(0)`), silently mutes phone speaker `STREAM_MUSIC` once `AudioPolicyManager` routes to `TYPE_BUILTIN_SPEAKER` (preventing ~45 ms speaker bleed on takeover; restored safely on disconnect/stop/unwear), and claims ownership / clears strategies on phone playback.
  - Implements the Smart Routing handshake (TiPi/MediaInfo registration, `OWNS_CONNECTION`, `sendSmartRoutingShowUI` for macOS *"Moved to iPhone"* banner, `sendHijackRequest`, and `OwnershipToFalseRequest` yield + pause).
  - Doesn't trust a stale audio-source report (`c4dca0c`): right after the phone starts media or A2DP connects, the AirPods can still name the device they were on before. While the phone is playing, within 5 s of media starting or 10 s of A2DP connecting, LibrePods claims the AirPods instead of yielding. A real yield now pauses phone playback and mutes the speaker until the claim back.
  - Ear detection plays or pauses the phone only while it has the AirPods' audio, or is reconnecting them for that put-in. It used to press play half an hour after the AirPods had moved to a Mac.
  - When LibrePods connects the AirPods for the phone's own media, it now also claims them once they've listed their other devices; before, the stem controls stayed with the Mac.
  - After a break long enough for the AirPods to drop it, a bud going in takes the phone's place back, also while another device is connected: only after a link timeout or the AirPods' own drop as a bud goes in, only when the AirPods have a place free, and quietly if the other device is playing. Needs `BLUETOOTH_PRIVILEGED`.
  - While another device has the AirPods, taking the buds out and putting them back releases and connects nothing, so the phone's next notification sound no longer takes them. When Android makes them the active headset by itself right after connecting, the handover stays.
  - A bud going in or out is no longer missed when the same update also changes something else, such as the lid or the battery.
  - With both buds out, the phone no longer reconnects by itself, whatever ended the link: *Disconnect When Not Wearing*'s audio settings go back on without connecting. Needs the LSPosed module for Bluetooth.
  - With an AirPod lying out of the case and none in an ear, the audio settings stay off for a while after the link ends: the AirPods can connect again by themselves and got the phone's sound on the table. They go back on when one goes in, Connect is pressed, both are in the case, or after a minute without a link. Until then a tap in Android's Bluetooth menu connects nothing.
  - With both buds out, ear detection resumes only within 15 s, as on the Mac.
  - With *Connect when no other device is connected*, opening the case connects LibrePods' own link only; the audio stays where it is until a bud is used.
  - The other devices now get what the phone plays (media, call or nothing) and an intact takeover banner message; both arrived broken before, and the Mac could refuse to play its own sounds after a takeover.
  - The speaker mute and the Conversation Awareness volume also work while LibrePods isn't on screen: ColorOS ignores `AudioManager.setStreamVolume` from such an app, without an error. Both now use Android 17's per-device call (`AudioDeviceVolumeManager.setVolumeForDevice`, needs `MODIFY_AUDIO_ROUTING`) and read the volume back. Sound the phone doesn't take the AirPods over for, such as spoken directions, opens the speaker while it plays. Conversation Awareness only changes the volume of the AirPods that report the talking, and puts it back when they disconnect, leave or move to another device meanwhile. On older Android, `setStreamVolume` as before.
  - Details in [`SMART-ROUTING.md`](SMART-ROUTING.md).
- **Non-MediaSession audio takeover toggle (`56121a4`):**
  - Adds *Include Games & Social Apps* under *Connect to This Phone* (previous design: *Settings → Interaction → Switch audio for games & social apps*) (`takeover_non_media_session_audio`, **off by default**).
  - When disabled, requires an active `STATE_PLAYING` `MediaSession` (via `LibrePodsNotificationListener`), preventing muted YouTube home-feed previews or games from stealing audio.
- **No AirPods takeover after a reboot (`7f9b9b4`, `90a6016`):**
  - When Bluetooth turns on, Android's `PhonePolicy.autoConnect()` reconnects the last used audio device before LibrePods starts, which took the AirPods from a Mac that was playing. *Connect to This Phone → Use These Rules When Bluetooth Turns On* (*Only connect by these rules* in the previous design; off by default, needs the LSPosed module for Bluetooth) makes the `com.android.bluetooth` hook skip that reconnect for AirPods within 10 s of Bluetooth turning on (ColorOS runs part of it later on another thread), so LibrePods' connection rules decide.
  - LibrePods' first ear reading after starting no longer counts as a bud going in, and a bud going in reconnects the phone only if the phone had the AirPods before they came out (or they're connected to no device and *Connect when no other device is connected* is on). The "connected" island shows only when the phone keeps or reconnects them.

## Stability, BLE & Protocol Fixes
- **The first squeeze works again on ColorOS:** ColorOS throws away a play key that is the first key after the AirPods connect, so after a sleep pause, or a pause made on the phone, the first squeeze did nothing. The LSPosed module in `com.android.bluetooth` hooks ColorOS's exception check (`interop_oplus_match_addr_name`, in `fluoride_hooks.cpp`) and answers it for paired AirPods, only for the name `OplusDisableDropAutoPlay`. Nothing is written to ColorOS's own exception list, and other headsets keep the rule. The same exception also lifts ColorOS's drop of a play key within `persist.bluetooth.rc.drop_auto_play_duration` of the connect (unset on the OnePlus 13, so within the same second). On other ROMs, or if an update renames the function, the module logs one line and changes nothing. Needs a Bluetooth restart after installing.
- **BLE scanner & battery-drain fixes (`076130e`, upstream `#911`):**
  - Unified `lastSeenMap` and timeouts on monotonic `SystemClock.elapsedRealtime()`.
  - Made `start()`/`stop()` idempotent and restarted `connectionTimeoutJob` cleanly.
  - Guarded `flushPendingScanResults` behind `reportDelay > 0L`.
  - Added a 128-entry LRU case-advert decryption cache, caps on `rejectedRandomMac` (512) and `rpasByPublicMac` (16/device), and a `data.size < 16` bounds check.
- **Which AirPod is in an ear (from the advert) was swapped** (also in upstream's Android app): the ear bits of the status byte were read the wrong way round, so with one AirPod worn and one in the case the advert showed the one in the case as worn. It now follows LibrePods' Linux code (`wornBuds`), and an AirPod that charges is never taken as worn.
- **The case lid is noticed at once (screen on):**
  - Each scan result comes on its own instead of in bundles, which Android handed over only about every 3 s. *Report Delay* starts at 0; a saved value up to 250 ms counts as 0.
  - The scan is passive (`SCAN_TYPE_PASSIVE`, Android 17 and later): with an active scan and no bundles, Android skips scannable adverts and hands over only their scan response, so no AirPod was heard. The case's adverts aren't scannable and got through.
  - The lid byte has bit 3 set while closed and counts the openings in bits 0 to 2. Each AirPod counts for itself and takes new addresses on its own, so `LidOrder` keeps one order per sender address: only a step forward, or a sender's first value, sets the lid. An advert with no AirPod charging says closed, but not within 3 s after one in the case said open (one AirPod taken out). With the screen off the scan is bundled as before.
- **Slower BLE scan while the screen is off:**
  - The always-on scan used to run in `BALANCED` mode nonstop, overnight included. 30 s after the screen turns off it now switches to `LOW_POWER` and batches results for at least 5 s (`BLEManager.setScreenOff()`), and switches back as soon as the screen turns on. A user choice of `LOW_POWER` or lower is left as is.
  - While the slower scan runs (and for 10 s after), a device stays "nearby" for 15 s without adverts instead of 5 s, so it doesn't flicker away between scan windows and trigger reconnect logic.
  - The saved scan mode and report delay are now applied when the service starts, with a single scan restart. Before, the scanner kept its built-in defaults until a setting changed while the service was running.
  - Scan failures (`onScanFailed`) are logged.
- **Battery level no longer ticks back:**
  - BLE advert levels can lag behind AACP, and an advert reading used to replace the AACP one (91 → 92 → 91). While AACP is connected, buds it reports as present keep the AACP level (`withAdvertBatteries`); a bud in the closed case and the case still come from adverts.
- **Status bar battery with one bud in:**
  - ColorOS sets the system battery level to `min(left, right)` and only treats a missing bud as 0, so with one bud in and the other unknown (-1) it cleared the status bar level. The `com.android.bluetooth` hook now sets the level itself through `AdapterService.setBatteryLevel()` when only one bud is known.
- **The message list has a limit:** `AppleState.aacpPackets` kept every AACP message until the AirPods disconnected and was copied for each new one. It now keeps the newest 500, plus the first and last of each control command and of the equalizer (`AACPPacketLog`).
- **The link is set up as soon as the AirPods answer:** they ignore what reaches them before their answer to the handshake, and upstream sends the rest after a fixed 200 ms. With another device playing on them, the answer often takes longer, so the settings and the list of connected devices came only with the second setup, about 4 s later. LibrePods now waits for the answer, sends the handshake again after 1 s without one, and goes on without after another second.
- **AACP link can't go silent (`03593ee`):**
  - Two concurrent `AACPManager.connect()` calls opened two L2CAP channels; the AirPods answer only on the first, and the second was kept, so LibrePods looked connected with no ear detection, battery or Smart Routing. `connect()` now runs one at a time, and if the AirPods send nothing within 10 s of connecting it reconnects (at most twice per 5 minutes).
- **"Pause media when falling asleep" pauses only when asleep (`6d4f912`, replacing the log-only stopgap `7f50e29`):**
  - The AirPods also send `0x57` as a general state report (pod-in, while awake), so pausing on every one paused media by mistake. The payload is `07 00 02 SS ?? LL RR ?? FL`, with `SS` = `00` none (pod in/out), `01` asleep, `02` awake (decoded from two nights of captures on AirPods Pro 3), and LibrePods now pauses only on `01`. On the second night it paused YouTube about 8.5 minutes after each time the wearer restarted it at night and never while they were awake.
  - The AirPods report sleep with AACP opcode `0x57` and leave pausing to the host. LibrePods now handles it: it pauses media when the setting is on, the AirPods are connected and media is playing on them (not on another output), at most once per 5 minutes, and nothing resumes playback afterwards. Payload format from CAPod (`d4rken-org/capod#547`).
- **AACP / `AppleDevice` lifecycle hardening (`065fe28`):**
  - Serialized `AACPManager` socket teardown and guarded immediate EOF vs. `CONNECTED`.
  - Scoped ATT reads/polling in `AppleDevice` to a per-connection `CoroutineScope`.
  - Added AACP-only teardown in `LibrePodsService.onDestroy()`, `STATE_DISCONNECTING` guard during external disconnects, and pending A2DP receiver cleanup.
  - Fixed ear-detection / A2DP reconnect race when buds are re-inserted within 3 s of LibrePods releasing audio (`audioReleasedByLibrePods` no longer schedules `pendingAudioReleaseChecks`), plus a media-start A2DP recovery safety net in `restoreYieldedAudioDevice()`.
- **No speaker blip when inserting one bud:**
  - With *disconnect when not wearing* on, putting one bud back in sent `KEYCODE_MEDIA_PLAY` before A2DP had reconnected, so playback resumed on the phone speaker for several seconds (upstream behavior too).
  - Play is now sent immediately only if A2DP is already connected; otherwise it waits for the `waitForA2dpConnection` callback, then for media to leave `TYPE_BUILTIN_SPEAKER` (up to 1.5 s).
- **Manual disconnects are respected:**
  - Disconnecting the AirPods from Android's Bluetooth menu (or LibrePods' own Disconnect) was undone within ~10 s by auto-connect (*connect on media*, *always connect when nearby*), because the only guard was a 5 s window after `lastDisconnected`.
  - When A2DP goes through `STATE_DISCONNECTING` (this phone asked for the disconnect) and LibrePods didn't release the audio itself, the device is added to `manuallyDisconnected`. Remote drops (case, out of range) go straight to `DISCONNECTED` and aren't flagged.
  - A drop by the AirPods themselves (e.g. a firmware crash) can still show `STATE_DISCONNECTING`, but only after the ACL is already down. A `DISCONNECTING` within 5 s of the ACL dropping isn't flagged, so auto-connect brings them back.
  - While flagged, the media/call takeover, nearby auto-connect, media-start A2DP recovery and ear-detection reconnect skip the device. The flag clears when its audio connects again, the case lid closes, or Bluetooth turns off.
- **Media audio / Phone calls no longer stay off:**
  - With *disconnect when not wearing*, taking both buds out turns the AirPods' A2DP/HFP off (connection policy `FORBIDDEN`), and only a "not worn → worn" change turned them back on. After a restart the cached ear state could already say "worn", so they stayed off: Android's Bluetooth menu couldn't connect the AirPods and LibrePods didn't attach either.
  - They're now turned back on when the AirPods disconnect (if LibrePods turned them off), at startup if they were left off, and a few seconds after connecting while the buds are worn (unless disconnected manually).
- **`RenamePacket` & `RenameScreen` fix (`4ca583a`):**
  - Fixed 16-bit LE length and UTF-8 byte-length encoding in `RenamePacket` (prevented AirPods firmware crashes/reboots when opening the Rename screen).
  - Skipped sending on screen open/unchanged text and debounced typing by 400 ms.
- **Second AirPods channel (ATT, PSM 31) works again:**
  - Loud Sound Reduction and customized Transparency are on it. It goes through Android's own GATT client. A raw socket takes PSM 31 away from Android until Bluetooth restarts, and the AirPods then disconnect about 55 s after it closes.
  - It's opened for each read or write and closed again. Never when the AirPods connect. The hearing aid value isn't read or written.
- **Immediate audio-profile connect (`ce0b447`):**
  - `AppleDevice.connect()` proactively connects audio profiles in parallel with AACP.
- **Bluetooth toggle recovery (`96258bd`):**
  - Listens to `BluetoothAdapter.ACTION_STATE_CHANGED` (`STATE_ON` / `STATE_OFF`) in `LibrePodsService` to re-register audio profile proxies and restart BLE scanning after toggling Bluetooth.

## AirPods Hi-Res Mic (AACP `0x58`, experimental, off by default)
- **System-wide hi-res AirPods mic without the call link:**
  - *Microphone → Research → Hi-res mic (test)* turns it on. While the AirPods are worn, LibrePods starts the AirPods' AAC-ELD mic stream (64 kHz mono, same as iOS's studio mic stream) when an app records, decodes it with MediaCodec and injects it at 48 kHz through a remote-submix `AudioMix`, so recorders get it as their mic and music keeps playing in stereo over A2DP (no HFP/SCO).
  - *Only apps that ask for the Bluetooth mic* (on by default): other apps keep the phone mic. Assistants that would open the Bluetooth call link (`startVoiceRecognition`) get the hi-res mic instead, through the LSPosed hook in `com.android.bluetooth`, which needs a Bluetooth restart to load.
  - Plain recordings (voice messages, recorder apps; with *Only apps that ask for the Bluetooth mic* off) start the stream right away (`2935e53`). *Start on the AirPods mic* (on by default) feeds silence until the AirPods' audio arrives, so the recording never switches mics mid-sentence; the first 0.2–0.5 s is silent, as on an iPhone.
  - *Wait until audio stops* (on by default, `b730445`): after the last recorder stops, the stream stops once no app has played audio for 1 s (*Stop anyway after*, 5–60 s, caps it), so the short A2DP restart after STOP doesn't cut an assistant's spoken reply. Android closes its own Bluetooth call link the same way, with no linger. With it off, *Keep the mic on after recording* (0–60 s, default 0) decides.
  - *Noise reduction* (off by default, `bc90932`): DeepFilterNet3 (KaleyraVideo's `android-deepfilternet`, Apache-2.0) on the 48 kHz stream, ~20 ms of delay.
  - Starting the stream while another device has the AirPods takes them over like starting playback (`faf2ae6`): the AirPods make the phone their audio source on START anyway, and the Mac pauses; LibrePods now claims them so the phone's sound (an assistant's reply) plays in the AirPods instead of on the muted speaker.
  - The on/off state reaches the LSPosed module by broadcast, not only through remote preferences, so turning the mic off takes effect in the Bluetooth process and `system_server` right away (`113572d`).
- **App calls on the hi-res mic (experimental, off by default; `629e664`, `a8c73d3`, `84df03b`, `4aa2c88`, `54d7e77`):**
  - *App calls on the hi-res mic* keeps WhatsApp/Telegram/Discord-style calls on the AirPods' A2DP link with the hi-res mic instead of the Bluetooth call link. Needs the LSPosed module with System Framework in its scope; phone (Telecom) calls are untouched.
  - `system_server` hooks: a blocked SCO request clears the app's communication route, `AudioSystemAdapter.setPhoneState` reports `MODE_NORMAL` to the native policy for app calls while the AirPods are on A2DP (so call audio follows the media route; earpiece/speaker stay selectable), and app-call volume drives the AirPods like a Bluetooth call.
  - Every recorder in the call gets the hi-res mic (unmuting keeps it), the stream runs through mutes until the call ends, and Conversation Awareness stays off for the call.
  - Echo: tested at 31 % and 75 % volume with the raw hi-res mic; nothing measurable at 31 %, ~25 dB under the wearer's voice at 75 %, before the calling app's own echo canceller. No echo reports in 7 real calls.
  - The `system_server` hooks hot-reload when LibrePods is updated (`c85fd98`); the Bluetooth process still needs a Bluetooth restart.
  - Conversation Awareness is turned off while an app records and restored as soon as the last recording ends (not after the linger) (also on the next connect if the app died mid-stream). It reacted to the wearer's own voice and kept taking the AirPods out of ANC; iPadOS stays in ANC while recording.
- **Safety:** the stream stays off while any call or Bluetooth call link is active or opening (sending `0x58` during SCO setup crashed the AirPods). After STOP, a short AVDTP suspend/start (`A2dpSuspended`) fixes the quiet right bud instead of upstream's A2DP reconnect, which paused media apps.
- **Audio quality fixes:** short START/STOP replies are skipped instead of hitting the frame parser (`560a3b5`). Frames are delivered in arrival order (upstream sent 5–9 % out of order, which sounded robotic; upstream PR `#957`). Injection runs at 48 kHz because the remote submix falls back to 8 kHz at 64 kHz. A queue with blocking writes stops audio from being dropped, and the playback rate is steered by the queue level so clock drift neither drains nor overfills it.
- Debug (adb only, needs `DUMP`): `debug.HIRES_ENABLE`, `debug.HIRES_VOIP`, `debug.AACP_CONTROL`, `debug.DUMP_STATE`, `debug.A2DP_SUSPEND_CYCLE` broadcasts; `cacheDir/hires_dump_on` saves every audio stage of a session.

## ColorOS 17 Native Battery Integration
- **Native Status Bar & Bluetooth Settings battery injection (`96258bd`):**
  - Hooks `RemoteDevices` → `OplusRemoteDevicesExtImpl` inside `com.android.bluetooth` via LSPosed to feed live AirPods battery into ColorOS's native Status Bar Bluetooth battery bar and `In use. Battery: XX %` subtitle in Bluetooth Settings.
  - Guards `broadcastColorOsBattery()` on `ConnectionState.CONNECTED` (and broadcasts disconnected on leaving `CONNECTED`) so BLE case adverts don't show a status bar battery icon while AirPods are in the case.
  - Safely no-ops on AOSP and non-ColorOS OEMs. Details in [`COLOROS-BATTERY.md`](COLOROS-BATTERY.md).

## Heart Rate
- **One owner for measuring:** `HrmSessionCoordinator` starts and stops it for the heart rate page, the background (*Every 5 Minutes* or *Always*, only with an AirPod in an ear) and other apps. It runs while anyone wants it. If it ends by itself, for example because LibrePods reopened its control channel, it starts again after a pause that grows from 5 s to 5 minutes.
  - *Every 5 Minutes* takes five valid values, about 14 s, and stops. The control channel stays open, or the AirPods would ignore the sensors for about 30 s. An inexact alarm wakes the phone for a round, so rounds can be further apart while it sleeps.
  - **With a second device connected, LibrePods only gets sensor data while the phone owns the AirPods.** That's what LibrePods manages today. It may not be a limit of the AirPods: [Apple says](https://support.apple.com/en-us/123184) that an iPhone still gets the heart rate while they are connected to another Apple device for audio. How is unknown. In two weeks of logs with AirPods Pro 3 they answered 18 of 18 sensor messages while they reported the phone as the owner (it was playing media), 0 of 6 while they reported it wasn't, and 8 of 128 without a report; alone with the phone 87 of 98. In the background LibrePods never takes them over to measure. It waits instead (`AppleState.sensorAccess`) and starts as soon as the phone owns them or is alone, with one round at most. A measurement that runs when another device connects goes on until it ends. If LibrePods learns how iPhones do it, `sensorAccess` is the one place to change: always returning `Yes` turns all of this off.
  - **The open heart rate page claims the AirPods** with `OWNS_CONNECTION` = 1, nothing else: no hijack request, no change of the audio route and no Island. It does so by itself once no other device played for 10 s, and only once each time it's opened. While another device plays, or after it took them back, the page says so and *Use Here* claims them. The AirPods name the device they play from (`AppleState.isAnotherDevicePlaying`); the owner alone doesn't tell, since it stays with the last device that played, and nobody is the owner until one does. Tested with AirPods Pro 3 and an iPad: values about 7 s after the claim, a playing iPad pauses on *Use Here*, and pressing play on it brings the AirPods back.
  - LibrePods's question for the sensor numbers stays unanswered then, too, so it's asked again at every start. AirPods Pro 3 use number 20 for heart rate, which the fallback numbers don't include.
  - `adb logcat -s HeartRate` shows when measuring started and stopped, for whom, the time to the first value and how many records were written. Never the values.
- **Other apps can ask for it (PR #2 by Gab4545):** see [`EXTERNAL_HRM_API.md`](../EXTERNAL_HRM_API.md). Off by default; until the user allows it, apps only get `not_allowed`.
- **Alert:** once each time the average of five values goes above the limit, instead of a new notification for every value. It starts nothing itself. Where it was on, *Measure Heart Rate* and *Always* are turned on once.
- **Health Connect:** one record per minute instead of one per second, updated about every 12 s while an app measures. Refused records are kept in memory and tried again.
- LibrePods doesn't fill its own table (`HeartRateSampleEntity`) anymore. The table and its rows are still there.

## Batteries
- **Old levels turn gray:** a level nothing confirmed for 3 minutes is shown like one of a part that is away, with the last known number and no charging bolt. The closed case's signal keeps a pair that isn't connected in color. Levels the AirPods report over the AACP link don't age while it is up, since they are only sent on change; after it ends they have 3 minutes. Turning Bluetooth off grays all levels right away. Batched scan results can't replace a level with an older one, and an unknown level (`0x7F`) is no longer read as 127%.
- **Levels survive a restart:** the last level of each part is saved outside the database (`SavedBatteryLevels`) and loaded as one that isn't current. The page dims those; the widget dims them without a ring, and the Island, LibrePods's notification and the listening mode dialog leave them out.
- **Charging notifications:** AirPods in an ear at 20% and 10%, the case at 20%, and both AirPods full or at the optimized limit. The rules are in `ChargingNotifications`. Low battery is an alert around the camera (below); *Fully Charged* is a silent notification. They depend on the signals LibrePods receives anyway: the scan rate didn't change.

## Alerts: Live Alerts or Island & Card
- **What they are:** Android live updates (`android.requestPromotedOngoing`, permission `POST_PROMOTED_NOTIFICATIONS`) with ColorOS's extras, drawn around the camera without root or hooks. `ui/alerts/LiveAlertPoster.kt` is the one place with ColorOS's undocumented part; elsewhere the plain live update remains (see *Without Fluid Cloud*). They are the default on every phone.
- **Style:** *Overlays & Live Alerts* starts with the choice between Live Alerts and Island & Card, LibrePods' own windows over other apps. It only changes who draws an alert (`shapeOf`, `AlertWindows`, `LibrePodsAlertWindows`): what is shown and when stays with the same rules and queue. With Island & Card, "Connected" and "Moved" use the Island (expanded or compact; Undo in the expanded one), the open case uses the card, a mode change on the AirPods shows nothing and low battery stays a live alert. It needs "Display over other apps", asked for under the choice; without it nothing is shown. No accessibility service is asked for. Switching takes down what is showing. The old design has a row to this page.
- **Alerts:** connected, taken over from another device, moved to another device (with Undo), listening mode changed on the AirPods, low battery, and opening the case. Which show and how is under *Overlays & Live Alerts*; `LibrePodsAlerts` feeds them from what the service already sees and decides nothing about connecting.
- **Listening mode changes** count only when they were made on the AirPods (`ListeningModeChangeRule`): not right after connecting, not after LibrePods sent a mode, not together with an AirPod going in or out, not while another device has them or owns them (only the owner is told about talking, so this phone couldn't tell that from a squeeze). The pill is posted at once; when the AirPod's report comes just after the mode's, it is taken back before Android has shown it.
- **Low battery** is a pill only. It shows with the screen on, unlocked, upright and with the status bar visible, is kept until then, and counts as said only once shown.
- **Opening the case:** banner or off; card or off with Island & Card. A saved "Card" from before the banner reads as Banner. ColorOS overwrites an app's card options and closes a card after 3 s; the extra `oplusLiveAlertAppConfig` with `remindType` 13 keeps the case banner open. A redraw reopens a folded one, so it redraws only when something visible changes.
- **The card** is back as a window of LibrePods' own, with its size, position and appearance pages. It follows the case banner's rules (`CaseBannerRule`), closes with its X, a swipe down or the screen going off, and grows by its Connect button's height while it shows, so the picture keeps its size. It has no listening mode buttons.
- **Connect takes the sound too:** every Connect in LibrePods (case banner, AirPods page, device list, tile, shortcut) takes the AirPods over from another device, also with nothing playing here (`ConnectPressRule`). Connecting by itself, and from Android's Bluetooth menu, is as before.
- **A failed Connect ends completely:** pressed while the AirPods are out of reach, such as in a closed case, Android's second try (A2DP) and ColorOS's own retry (HFP, 2.5 s later) used to reach them once the case opened, with both buds still inside. LibrePods now stops both if it heard nothing from the AirPods since the press.
- **The case banner** stays while the lid is open (`CaseBannerRule`). It has a Connect button when an AirPod is out and the phone won't get the audio by itself, and the listening mode buttons once it has it, an AirPod is in an ear and the mode is known ("Connecting…" waits up to 3 s for that); meanwhile "Connected" and mode pills aren't shown. A swipe up closes it until the lid is closed and opened again (`cancelPanelActionConfig` 2, and the app hears of it through the delete intent). With both AirPods out nothing says whether the lid is open: it closes after 5 s (10 s while there is something to press) and comes back once both are in again. After 30 s of that the case counts as closed, so an earlier swipe no longer counts. It reads the lid from `AppleState.caseLidSeen`, which only an AirPod in the case changes.

### Without Fluid Cloud
Told apart in one place, `AlertPlatform`: a phone whose boot classpath has `com.oplus.os.OplusBuild` (ColorOS, OxygenOS, realme UI) draws Fluid Cloud and gets the notifications unchanged. Elsewhere the notification says what ColorOS's cards show:

- **Listening modes:** Android 17 draws the buttons as symbols with the active one filled; the text names it too when it fits one line. Android 16 and older have the other modes as name buttons, and the text always names the active one.
- **Open case:** the levels in the text ("Ⓛ 94%  Ⓡ 96%  Case 80%"), "Connecting…" while connecting, and a picture of the parts over their rings that works on light and dark.
- **Levels** in the text are bold, and red at 20% or less (Android 16 and later). Android 17 keeps only some text styles in a live update: red is its semantic "danger" annotation, own colors are dropped.
- **Screen readers:** the circled letters are said as "Left" and "Right". Android 17 drops the span for that, so there the words are written out while a screen reader is on.
- **Low battery** pops up (it would only be a chip) and says "AirPods" or "Case".
- **Mode changes** have the mode's symbol as the status bar and chip icon.
- **Android 13–15** have no live update chip: "Connected" and "Moved" offer Banner and Off (a saved Pill acts as Banner), and mode changes aren't offered.
- *Symbols in Pills* is hidden, as only Fluid Cloud has them.

## Quick Settings, Shortcuts, Widgets & Dynamic Island
- **Quick Settings tile (`49ea47d`, `36cb4f3`, `ef5c55d`):**
  - Wired `AirPodsQSService` to `LibrePodsService` with tap-to-reconnect when disconnected and a `TileService.showDialog()` popup when connected.
  - The popup is a bottom sheet in the new design, also while the old design is on (`TilePopup` in `:ui`): name, battery of the buds and the case, a *Connect* button when disconnected (without a Disconnect button), listening modes with the Adaptive slider, Conversation Awareness and a button that opens LibrePods. It follows the app's theme, drags down to close, and follows the AirPods while open.
  - Battery ring icon on the tile (`BatteryTile.kt`): 3-part ring for buds + case (keeping fixed 3-part positions when only one bud + case are known), left/right halves for buds only, and a full 360° ring for a single part or AirPods Max, with a hollow-tip charging dot (*Charging Indicator*), live preview strip, and configurable *Inside the Ring* (`AirPods` / `L and R` / `Listening Mode` / `Nothing`), *Disconnected Symbol* fallback, *Symbol Size*, and plain uncolored *Tile Name* (`AirPods Name` / `Model Name` / `Listening Mode` / `Battery Levels`, falling back to `AirPods` and showing *Reconnecting…* on ColorOS).
  - Replaced the tap behavior radio list with *When Tapped* (`Open Sheet` / `Cycle Modes` / `Connect / Disconnect` / `Open App`), *When Disconnected* (`Connect` / `Same as Tap`, greyed out when inapplicable), and *When Held* (`Open Sheet` via translucent `TileSheetActivity` / `Connect / Disconnect` / `Open App`, preserving open pages), with unified listening mode icons in *Modes to Cycle*.
  - Fixed Apple-theme Adaptive mode label clipping in `NoiseControlSettings.kt`.
  - The disconnected tile uses a square copy of the AirPods icon (`ic_airpods_square`): ColorOS fits tile icons into a square without keeping their aspect ratio, which squeezed the wide original sideways.
- **Dynamic app-icon shortcuts (`30ff029`, `57c2c53`, `ce0b447`, `3910e55`, `ef5c55d`):**
  - Live launcher shortcuts reflecting connection state & model capabilities (supported listening modes including **Off** when `ALLOW_OFF_OPTION` is enabled, plus Connect/Disconnect).
  - Uniform white tint on `#1C222A` adaptive badges via `Icon.createWithAdaptiveBitmap()`.
- **Notification & Widget improvements (`ef5c55d`):**
  - Added *Battery Notification* and *Notification Mode Buttons* toggles (*Settings → Notification & Quick Settings*; disabling *Battery Notification* cancels only the per-device battery notification and disables *Notification Mode Buttons*).
  - Fixed `NoiseControlWidget` (`LibrePodsIntents` action/extra, active-mode highlight, `ALLOW_OFF_OPTION` visibility, live updates) and `BatteryWidget.onUpdate()`.
- **Dynamic Island & overlay lifecycle polish (`bebd347`, `ba7115b`, overlay lifecycle fix):**
  - Preserves BLE-advertised battery across `loadInitialState()`, fixes single-bud `0%` flash, and hides battery ring/text until a `> 0` level is known.
  - Wires `IslandType.MOVED_TO_OTHER_DEVICE` (with circular iOS-blue undo button calling `sendHijackReversed` to reclaim audio) and `IslandType.TAKING_OVER`.
  - Fixes `ComposeView` / `LifecycleRegistry` crash in `IslandWindow` (`updateContext()` no longer adds a closed island overlay, tears down with the old `WindowManager` via `removeViewImmediate()`, and guards `start()`/`stop()`).

## New Design (on by default)
- The Settings tab only has rows that open a page: Appearance, Overlays & Live Alerts and Notification & Quick Settings, then Advanced (Act as an Apple Device, BLE Scanning Settings, New Design, Reset App Settings) and About LibrePods (with the licenses). Debug Mode only changes the previous design and isn't offered.
- No privacy policy page, in either design. Android gives the heart rate permission only to an app that answers Health Connect's two intents, and takes it back on an update that doesn't, so `HealthPermissionsActivity` answers them and opens the heart rate settings (`HealthPermissionsManifestTest`).
- *Settings → Advanced → New Design* switches the whole app between the shared COUI pages (`:ui`) and the previous design. Main screen: Devices, AirPods and Settings tabs with search. Pages that aren't finished open the previous ones.
- *Customize Island* and *Customize Card* now open native COUI pages in `:ui` (`OverlayPages.kt`) with live on-screen preview and Room schema unchanged at v3, fixing the old pages' inverted Compact tap-action labels, broken per-page Reset, and missing Island `endPreview()` cleanup. In `:demo`, `LiveAlertTestGroup` now lives under *Overlays & Live Alerts* with a live *Platform* switcher.
- *Heart rate* has its page there, under *Privacy & Sensors*, and *Charging Notifications* a switch under *Battery*.
- *Connect to This Phone* and *Hi-Res Microphone* have pages of their own there. They read and write the same values as the previous pages; how LibrePods connects and records didn't change.
- Devices lists all paired AirPods (`presentation/airpods/AllAirPods.kt`). A settings page stays with the pair it was opened for. The AirPods tab waits 5 s before it moves on from a pair that dropped.
- No onboarding: LibrePods asks for Bluetooth on the main screen and for other permissions where they are needed. A switch only shows on with its permission. `LibrePodsService` doesn't start without the Bluetooth permission.
- One setting for the alerts and the case, for all AirPods. The switches saved for each pair never worked and aren't read anymore.
- Opening the case is noticed also when the lid opens together with a new connection state.
- Paired AirPods are loaded when Bluetooth turns on later, and leave the list when they are unpaired.
- The FOSS build has everything unlocked.

- The AirPods tab has battery, listening mode, Adaptive slider, Off setting, Conversation Awareness, name, equalizer, connect and disconnect. Behind it: audio and microphone settings, press and hold, call controls, head gestures, accessibility, charge limit and EN 352.
- A picked listening mode counts once the AirPods report it; without an answer the page goes back to the real one.
- Everything it doesn't have yet opens the existing pages.
- Settings that don't work in LibrePods yet are listed there, greyed out with "Not available yet".
- When the AirPods drop out, LibrePods waits 5 s before it leaves their pages (old and new). A reconnect before that keeps the page open.
- The volume swipe wait time uses the values AirPods and Apple devices use (0 Default, 1 Longer, 2 Longest). The previous page sends one more, so it names the same value one step shorter.
- The microphone and the listening modes for press and hold survive a disconnect: the AirPods never report them.
- The head gestures switch works: off means no head tracking during a call.
- A setting goes back if its value couldn't be sent.
- *Loud Sound Reduction* and *Transparency Customization* work, with Own Voice Amplification and Conversation Boost. The AirPods don't report them, so LibrePods reads them when one of the Hearing Health pages opens and greys them out until it has. They need *Act as an Apple Device*. An iPad that takes over the audio can replace the customized Transparency with its own; LibrePods doesn't write it back.

## Upstream PRs Integrated
- `#850` (`30ff029`) — Toggle listening mode app shortcut
- `#855` (`41da501`) — Prevent Conversation Awareness volume overshoot & stale ramp
- `#875` (`72bfa27`) — Stop AACP reader loop spinning on peer disconnect
- `#881` (`bebd347`) — iOS-style AirPods card for Dynamic Island
- `#883` (`49ea47d`) — Wire Quick Settings tile to `LibrePodsService`
- `#914` (`5b8146f`) — Harden AirPods Pro 3 heart rate monitoring
- `#930`, `#931` (`6571b22`) — Preserve connected device types and guard short AACP packets

## Tooling / CI
- **`upstream-watch.yml` (`3121e2b`):** Daily GitHub Actions workflow mirroring `upstream/main` and `upstream/android/rewrite` and opening/updating a tracking issue when upstream advances.

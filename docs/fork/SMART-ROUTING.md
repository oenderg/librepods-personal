# Smart Routing, Multi-Device Handoff & Link Release

Commits: `8e596a1`, `ac2a1c9`, `56121a4`, `065fe28`, `ba7115b`.

## Background
Upstream `android/rewrite` parses incoming `OWNS_CONNECTION` and `SetOwnershipToFalse` AACP packets, but does not actively send Apple Smart Routing packets or release the ACL link when the user disconnects from Android Bluetooth Settings. On multi-device setups (Mac + iPad + Android), this causes two main issues:

1. **Ghost reconnects after Settings → Disconnect (upstream `#921`):** Android's Disconnect only tears down A2DP and HFP; LibrePods's open AACP L2CAP socket keeps the ACL alive, so the AirPods reconnect A2DP/HFP to Android ~40 s later and steal audio from the Mac.
2. **Broken handoff & ownership signaling (upstream `#942`, `#943`):**
   - `AudioSourcePacket` didn't reverse little-endian MAC bytes.
   - `sendMediaInformataion()` had a hardcoded `0x42` length byte for 3-byte `"YES"`.
   - `alwaysConnectWhenAccessoryDisconnected` could fire even when the AirPods were not disconnected.

## Fork Behavior
- **Release-link on external Disconnect (`#921`):** When A2DP/HFP transitions to `STATE_DISCONNECTED` (and LibrePods did not drop audio itself for ear-detection), LibrePods waits a 3 s grace window. If neither profile is connected/connecting (and `STATE_DISCONNECTING` isn't fighting an intentional disconnect), it closes AACP and drops the ACL link. Background AACP attachment only happens when A2DP or HFP is connected/connecting.
- **Active-A2DP yield & restore:** When another Apple host takes ownership (`OWNS_CONNECTION -> false` or `OwnershipToFalseRequest`), LibrePods calls `removeActiveDevice(0)` and pauses local playback. When local media starts, it restores `setActiveDevice(dev, 0)`.
- **Smart Routing handshake:** Registers TiPi / MediaInfo, sends `OWNS_CONNECTION`, `sendSmartRoutingShowUI` (triggering the macOS *"Moved to iPhone"* banner), `sendHijackRequest`, and supports reclaiming audio via `sendHijackReversed` from the `MOVED_TO_OTHER_DEVICE` Dynamic Island banner.
- **Ear detection only with the audio here (`EarDetectionRule.kt`):** A bud going in or out plays or pauses only while A2DP or HFP is connected to this phone (an unknown state counts as connected), and while LibrePods is still reconnecting it for a put-in only the play after A2DP connects follows. Otherwise ear detection over BLE pressed play on the phone, or paused its speaker, while a Mac had the AirPods. AirPods that are still connected but yielded to another device count as not here: that device has the audio, and the phone's speaker is muted. When another device has them, the pause ear detection made earlier is forgotten, so it isn't resumed hours later. Losing the link alone doesn't forget it (the AirPods drop it ~40 s after both come out), so putting them back in still resumes when this phone reconnects.
- **Buds out and in while handed over (`HandoverRule.kt`):** While another device has the AirPods, taking them out releases nothing and putting them back reconnects nothing: no "connected" island, and the handover and the speaker routing stay. Before, *Disconnect When Not Wearing* released the phone's unused audio and dropped the handover, the put-in connected it again, Android made the AirPods active, and the next notification sound took them from the Mac. Playing on the phone claims them as before. If the other device has left by the time the buds go in (the AirPods no longer list it), the handover ends and the phone's sound goes back to them.
- **Taking the phone's place back after a break (`OwnSpotRule.kt`):** The AirPods hold two devices and drop a phone whose buds stay out for about 3 minutes. With another device connected they then advertise "in use", and a put-in no longer reconnected. Now, if this phone had the audio and the link ended in a timeout, a bud going in connects again. The same goes for a link the AirPods end themselves within 5 s of a bud going in (HCI `0x15`, seen as the buds went in on 2026-12-29); the put-in is then handled once the link is torn down. It does so only for those reasons (`BluetoothConnectionCallback`, needs `BLUETOOTH_PRIVILEGED`): after a manual disconnect, or after another device pushed the phone out, it stays away until you play on the phone or connect. The advert decides how:
  - Idle: as any put-in.
  - Music: the other device keeps playing and the phone's sound stays off the AirPods, as after a handover. No island.
  - Disconnected: as any put-in, if *Connect when no other device is connected* is on.
  - Anything else: both places are taken, so the phone stays away.
  If the phone's media was paused for the buds, no other device used the AirPods since and the break was too long to resume, an Idle or Disconnected rejoin still claims the AirPods (only `OWNS_CONNECTION` = 1), so one squeeze continues on the phone. The place is kept in memory: restarting the phone, LibrePods or Bluetooth forgets it.
- **No reconnect while both buds are out (`LinkEndReasons.kt`, `QuietConnects.kt`):** With *Disconnect When Not Wearing*, LibrePods turns Media audio / Phone calls off while the buds are out and back on once the link ends. Turning a profile on makes Android connect it, so after the AirPods dropped the phone it came straight back while they lay on the table, and they then dropped it again as a bud went in (2026-12-29). Now, if the link ended in a timeout with both buds out, LibrePods turns them on through an attribution context (`no_reconnect`), and the LSPosed module in `com.android.bluetooth` refuses the connect that this one call makes. The setting stays on, so the Bluetooth menu still connects, and the next put-in connects as described above. A menu tap, the AirPods connecting and every other app's calls are untouched, and nothing is remembered in the Bluetooth app. The reason can arrive just after the app sees the link gone, so LibrePods waits up to 2 s for it. It needs the module (restart Bluetooth after installing); without it Android reconnects at once, as before. *Connect when no other device is connected* also waits while both buds still lie outside the case.
- **Resume limit after both buds were out (`RESUME_WITHIN_MS`):** What ear detection paused resumes only if a bud goes back in within 15 seconds, whether the AirPods stayed connected or not; later the audio reconnects without pressing play. 15 s is what macOS does; change the constant to taste. With one bud still in there is no limit. The pause is forgotten at the first bud, so the second one doesn't count as "one stayed in".
- **Android's own activation after a handover:** Android makes a headset active as each audio profile finishes connecting, which can be seconds after the AirPods named another device and LibrePods cleared them. That used to end the handover. An activation within 10 s of LibrePods asking for the audio (or of a profile connecting within 10 s of that) is now cleared again and the handover stays. Any other activation is the user picking the AirPods (media output, Bluetooth menu) and ends the handover, as before. So a pick in the media output within those seconds is undone once; picking again later works. Connects the user starts, also from LibrePods itself, don't count as LibrePods asking.
- **Claim after connecting for media (`PendingClaimRule.kt`):** When LibrePods connects the AirPods because this phone plays media, the takeover (`OWNS_CONNECTION` = 1 and the hijack request) goes out once the AirPods have listed their other devices, within 15 s and only while the phone is still playing. Before, the phone connected but never claimed, and volume swipes and stem presses kept going to the Mac. If the AirPods are still marked as handed over to another device, the claim also brings the phone's audio back to them. Connecting for a call doesn't claim this way.
- **Takeover gating (`56121a4`):** *Settings → Interaction → Switch audio for games & social apps* (`takeover_non_media_session_audio`) defaults to **off**. When off, audio takeover requires an active `STATE_PLAYING` `MediaSession` (observed via `LibrePodsNotificationListener` + `MediaSessionManager`), preventing muted YouTube feed previews or games from hijacking the AirPods.

## Messages to the other devices (`SmartRoutingPayloads.kt`)
The AirPods pass them on (AACP `0x10`). Each is the target's address, the length of the rest, `0x01` and an OPACK dictionary; the tests decode them by their length bytes, as the receiver has to. Key names are the ones macOS uses (`playingApp`, `hostStreamingState`, …).

Two never arrived as meant: the one saying what the phone plays missed a length byte (the Mac logged "Unable to decode"), and the takeover banner's `localscore` was cut off, with `hijackv2` where Apple writes `Hijackv2`.

**What the phone says it plays (`AudioCategoryRule.kt`):** 100 nothing, 301 media, 501 a phone or internet call. 100 once the AirPods are handed to another device or released because the buds came out. Another device takes them over only for the same value or higher, so a stale 301 keeps the Mac from playing its own sounds. It is sent when it changes (looked at 1 s after playback or the audio mode changes), to every other listed device, with each takeover, and to a device that just joined.

## The advert's state byte
A bit field: bits 2 and 3 count the connected devices, bits 0 and 1 say what plays (silent, media, call, other call audio). As AirPods Pro 3 send it (proven from Apple's programs, observed 2026-12-29):

| Byte | `AccessoryState` | Meaning |
|---|---|---|
| `0x00` | Disconnected | No device connected |
| `0x04` | Idle | One device, nothing playing |
| `0x05` | Music | One device, playing |
| `0x06`, `0x07` | Call, Ringing | One device, call or other call audio (not observed) |
| `0x08` | Unknown | Two devices, nothing playing |
| `0x09` | HangingUp | Two devices, media playing; not a call ending |

The enum keeps its upstream names.

## Known Platform Edge Cases
- **YouTube Shorts:** Leaves its `MediaSession` in `STATE_NONE`, so AVRCP `KEYCODE_MEDIA_PAUSE` from the AirPods may not pause the video when the Mac takes over (audio still moves cleanly to the Mac).
- **Mac → Android → Mac without pausing Mac:** If macOS was never paused when Android took over, macOS may not emit a fresh `AVDTP_START` until you pause/play or trigger a new sound on the Mac.
- **Post-reboot reconnect:** Android's Bluetooth stack may reconnect the last audio device once right after a reboot; this happens outside LibrePods.

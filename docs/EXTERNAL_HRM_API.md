# External heart rate control API (Android)

Lets another app on the same phone start and stop AirPods heart rate monitoring (AirPods Pro 3) without
the user opening LibrePods. Everything is local: no network, no root, no new permission for the caller.
Heart rate readings still flow only through the existing LibrePods → Health Connect path; this API
carries **no heart rate data**, only start/stop requests and a coarse state.

> Requires the heart rate feature, which currently lives in the `android/rewrite` branch.

## The user has to allow it

Off by default. LibrePods only accepts requests while **Measure Heart Rate** and **Allow Apps to Measure** are both on
(AirPods → Privacy & Sensors). Until then every message is answered with `error = not_allowed` and nothing else, so a
caller can't tell whether AirPods are connected either. When the user turns one of them off, running requests end and
their holders are sent the same error. They don't come back by themselves: ask again later, for example when your app is
opened.

## Mechanism

A bound service using a `Messenger`.

| | |
|---|---|
| Package | `me.kavishdevar.librepods` |
| Service | `me.kavishdevar.librepods.external.HrmControlService` |
| Bind action | `me.kavishdevar.librepods.action.HEART_RATE_CONTROL` |

The caller must declare `<queries><package android:name="me.kavishdevar.librepods"/></queries>` (Android 11+
package visibility) and bind with the **application** context so the connection outlives any activity.

Why a bound service rather than a broadcast: Android gives LibrePods the caller's uid on every message, and
tells LibrePods when the caller unbinds or its process dies. A crashed client therefore can never leave
monitoring running.

## Messages (client → LibrePods)

| `what` | Name | Meaning |
|---|---|---|
| 1 | `MSG_REQUEST_START` | Hold a request for monitoring. **`replyTo` is required.** Idempotent. |
| 2 | `MSG_RELEASE` | Drop your request. |
| 3 | `MSG_GET_STATE` | Ask for the current state. |

Every message gets one reply (`what = 100`, `MSG_STATE`) with a `Bundle`:

| Key | Type | Meaning |
|---|---|---|
| `state` | String | `INACTIVE`, `NO_DEVICE`, `WAITING`, `ACTIVE` |
| `external_session` | Boolean | LibrePods only measures because external apps asked for it, and will stop afterwards |
| `holds_request` | Boolean | the caller currently holds a request |
| `error` | String | instead of the above: `not_allowed` (see above), `librepods_service_unavailable`, or `session_expired` (your request was dropped) |

## Rules

* Requests are keyed by the caller's uid (taken from the uid Android attaches to each message), so apps never mix
  up their requests, and two apps sharing one uid count as one caller.
* Monitoring runs while anyone wants it: an app that holds a request, the heart rate page, or the user's setting for
  the background. It stops when nobody does. Releasing never takes it away from someone else.
* A caller that holds no request cannot stop anything.
* If monitoring ends without a reading, for example because no AirPod is in an ear, LibrePods starts it again after a
  pause of 5 seconds that grows to 5 minutes, and right away when an AirPod is put in. `state` is `INACTIVE` in between.
* A request made while no compatible AirPods is connected (`NO_DEVICE`) is remembered and applied when the
  device connects; after a Bluetooth drop, or if LibrePods' main service restarts, it is re-applied on
  reconnection.
* **Send `MSG_RELEASE` before you unbind.** Android only tells LibrePods when the *last* client unbinds, so while another
  app is bound, your request would stay until its deadline. The last unbind and the death of your process release it
  automatically.
* Each caller has one deadline of 8 hours, set when it first asks, counted while the phone sleeps too. Asking again
  does not move it. When it passes, the request is dropped and the client is sent `MSG_STATE` with `error = session_expired`.
* A client that is already dead when it asks is ignored, so it can never become an owner nobody can release.

## Client sketch

```kotlin
val intent = Intent(ExternalHrmApi.ACTION_BIND).setPackage("me.kavishdevar.librepods")
context.applicationContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
// onServiceConnected(binder): service = Messenger(binder)
service.send(Message.obtain(null, 1).also { it.replyTo = myMessenger })   // start
service.send(Message.obtain(null, 2).also { it.replyTo = myMessenger })   // release
```

## Limitations

* While another device, such as a Mac, is connected to the AirPods as well, LibrePods currently gets readings only if the
  phone owns them, for example while it plays media. iPhones manage without that, but it isn't known how. LibrePods
  doesn't take the AirPods over to measure. It keeps your request, `state` is `INACTIVE`, and it starts as soon as the
  phone has them again.
* If LibrePods' foreground service is not running, Android may refuse to start it from the background; the
  reply is then `librepods_service_unavailable`. LibrePods normally runs from boot.
* The permission counts for all apps at once: LibrePods doesn't ask for each one.
* Health Connect gets a record per minute. While an app holds a request, the record of the current minute is updated
  about every 12 seconds. The user can turn this off with "Save to Health Connect".

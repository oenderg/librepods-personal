/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.external

import android.os.SystemClock
import android.util.Log
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.core.devices.Device
import me.kavishdevar.librepods.core.devices.isAnotherDevicePlaying
import me.kavishdevar.librepods.core.devices.sensorAccess
import me.kavishdevar.librepods.services.AirPodsPreferences

/** Wire constants of the external heart rate control API. See docs/EXTERNAL_HRM_API.md. */
object ExternalHrmApi {
    const val ACTION_BIND = "me.kavishdevar.librepods.action.HEART_RATE_CONTROL"

    const val MSG_REQUEST_START = 1
    const val MSG_RELEASE = 2
    const val MSG_GET_STATE = 3
    const val MSG_STATE = 100

    const val KEY_STATE = "state"
    const val KEY_EXTERNAL_SESSION = "external_session"
    const val KEY_HOLDS_REQUEST = "holds_request"
    const val KEY_ERROR = "error"

    const val ERROR_SERVICE_UNAVAILABLE = "librepods_service_unavailable"
    const val ERROR_SESSION_EXPIRED = "session_expired"

    /** The user doesn't let apps measure. Says nothing about the AirPods. */
    const val ERROR_NOT_ALLOWED = "not_allowed"
}

/** Reads a value that may not be there yet until it is, and then keeps it. */
internal class OnceKnown<T : Any>(private val read: () -> T?) {
    @Volatile
    private var known: T? = null

    fun get(): T? = known ?: read()?.also { known = it }
}

/**
 * Process-wide glue between LibrePodsService (which owns the devices) and the bound
 * [HrmControlService] / the heart rate pages. The service attaches itself once it has started up.
 */
internal object ExternalHrm {
    @Volatile
    private var provider: (() -> Iterable<Device<*, *, *>>)? = null

    /** Set when the app starts. External apps can ask before LibrePodsService runs. */
    @Volatile
    var preferences: () -> AirPodsPreferences = { AirPodsPreferences() }

    val coordinator = HrmSessionCoordinator(
        targetProvider = { currentTarget() },
        preferences = { preferences() },
        clockMs = SystemClock::elapsedRealtime,
        log = { Log.i("HeartRate", it) },
    )

    val isAttached: Boolean get() = provider != null

    @Volatile
    private var phoneAddress = OnceKnown<String> { null }

    /** [readPhoneAddress] gives this phone's Bluetooth address, or null while it can't be read, as with Bluetooth off. */
    fun attach(readPhoneAddress: () -> String?, devices: () -> Iterable<Device<*, *, *>>) {
        phoneAddress = OnceKnown(readPhoneAddress)
        provider = devices
    }

    fun isOtherPlaying(state: AppleState) = state.isAnotherDevicePlaying(phoneAddress.get()?.let(::MacAddress))

    fun detach() {
        provider = null
    }

    private fun currentTarget(): HrmTarget? =
        provider?.invoke()
            ?.filterIsInstance<AppleDevice>()
            ?.firstOrNull {
                it.connectionState.value == ConnectionState.CONNECTED &&
                    AirPodsSpecs.getSpec(it.metadata.value.model).baseCapabilities
                        .contains(BaseCapability.HRM)
            }
            ?.let(::AppleHrmTarget)

    private class AppleHrmTarget(private val device: AppleDevice) : HrmTarget {
        override val id get() = device
        override val isConnected get() = device.connectionState.value == ConnectionState.CONNECTED
        override val hrmState get() = device.state.value.hrmState
        override val isWorn get() = device.state.value.componentState.any { it.status == ComponentStatus.IN_EAR }
        override val access get() = device.state.value.sensorAccess
        override val isOtherPlaying get() = isOtherPlaying(device.state.value)
        override fun startHr() = device.startHr()
        override fun stopHr() = device.stopHr()
        override fun claim() = device.setControlCommand(ControlCommandIdentifier.OWNS_CONNECTION, true)
    }
}

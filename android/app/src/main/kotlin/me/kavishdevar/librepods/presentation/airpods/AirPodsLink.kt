package me.kavishdevar.librepods.presentation.airpods

import kotlinx.coroutines.flow.StateFlow
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.AppleMetadata
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.ConnectionState

/** One pair of AirPods, as far as the shared pages need it. The calls can block. */
internal interface AirPodsLink {
    val macAddress: MacAddress
    val state: StateFlow<AppleState>
    val settings: StateFlow<AppleSettings>
    val metadata: StateFlow<AppleMetadata>
    val connectionState: StateFlow<ConnectionState>

    fun connect()
    fun disconnect()
    fun rename(name: String)

    /** False if it couldn't be sent. */
    fun send(change: ControlChange): Boolean
    fun sendEqualizer(low: Int, mid: Int, high: Int)
    fun turnOnEqualizer(on: Boolean)
    fun updateSettings(change: (AppleSettings) -> AppleSettings)
}

/** Equal for the same device object: LibrePodsService makes a new one when it restarts. */
internal data class AppleDeviceLink(private val device: AppleDevice) : AirPodsLink {
    override val macAddress get() = device.macAddress
    override val state get() = device.state
    override val settings get() = device.settings
    override val metadata get() = device.metadata
    override val connectionState get() = device.connectionState

    override fun connect() {
        device.connect()
    }

    override fun disconnect() = device.disconnect()

    override fun rename(name: String) {
        device.renameDevice(name)
    }

    override fun send(change: ControlChange) = device.setControlCommand(change.identifier, change.value)

    override fun sendEqualizer(low: Int, mid: Int, high: Int) {
        device.setCustomEq(low, mid, high)
    }

    override fun turnOnEqualizer(on: Boolean) {
        device.setCustomEqEnabled(on)
    }

    override fun updateSettings(change: (AppleSettings) -> AppleSettings) = device.updateSettings(change)
}

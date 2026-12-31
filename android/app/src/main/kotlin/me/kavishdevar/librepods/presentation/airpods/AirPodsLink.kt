package me.kavishdevar.librepods.presentation.airpods

import kotlinx.coroutines.flow.StateFlow
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.att.ATTHandle
import me.kavishdevar.librepods.core.bluetooth.att.ATTManager
import me.kavishdevar.librepods.core.bluetooth.att.types.TransparencyBlock
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.AppleMetadata
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.services.connectByUser
import me.kavishdevar.librepods.services.disconnectByUser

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

    /** Opens the second channel for [block]. One at a time. */
    suspend fun openHearing(block: suspend HearingChannel.() -> Unit)
}

/** Equal for the same device object: LibrePodsService makes a new one when it restarts. */
internal data class AppleDeviceLink(private val device: AppleDevice) : AirPodsLink {
    override val macAddress get() = device.macAddress
    override val state get() = device.state
    override val settings get() = device.settings
    override val metadata get() = device.metadata
    override val connectionState get() = device.connectionState

    override fun connect() = device.connectByUser()

    override fun disconnect() = device.disconnectByUser()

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

    override suspend fun openHearing(block: suspend HearingChannel.() -> Unit) = device.att.session { AttHearingChannel(this).block() }
}

private class AttHearingChannel(private val session: ATTManager.Session) : HearingChannel {
    override suspend fun readLoudSoundReduction(): Boolean? =
        when (session.read(ATTHandle.LOUD_SOUND_REDUCTION).singleOrNull()?.toInt()) {
            0 -> false
            1 -> true
            else -> null
        }

    override suspend fun writeLoudSoundReduction(on: Boolean) =
        session.write(ATTHandle.LOUD_SOUND_REDUCTION, byteArrayOf(if (on) 1 else 0))

    override suspend fun readTransparency() = TransparencyBlock.parse(session.read(ATTHandle.TRANSPARENCY))

    override suspend fun writeTransparency(block: TransparencyBlock) = session.write(ATTHandle.TRANSPARENCY, block.toByteArray())
}

package me.kavishdevar.librepods.core.devices

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

// TODO: differentiate between bluetooth connected and oem-specific stuff connected. available is reserved for BLE based things, hence not used bluetooth connected
enum class ConnectionState {
    DISCONNECTED,
    DISCONNECTING,
    AVAILABLE,
    CONNECTING,
    CONNECTED,
}

enum class BatteryComponent {
    LEFT,
    RIGHT,
    CASE,
    HEADSET;

    companion object {
        fun fromAirPodsByte(value: Byte): BatteryComponent {
            return when (value.toInt()) {
                1 -> HEADSET
                4 -> LEFT
                2 -> RIGHT
                8 -> CASE
                else -> throw IllegalArgumentException("Unknown battery component value: $value")
            }
        }
    }
}

enum class BatteryStatus {
    UNKNOWN, // got this from pro 3 when one of the airpods had crashed and the other was still connected
    CHARGING,
    NOT_CHARGING,
    DISCONNECTED,
    OPTIMIZED_CHARGING;

    companion object {
        fun fromAirPodsByte(value: Byte): BatteryStatus {
            return when (value.toInt()) {
                0 -> UNKNOWN
                1 -> CHARGING
                2 -> NOT_CHARGING
                4 -> DISCONNECTED
                5 -> OPTIMIZED_CHARGING
                else -> throw IllegalArgumentException("Unknown battery status value: $value")
            }
        }
    }
}

enum class BatterySource {
    AACP,
    CASE_ADVERT,
    BUDS_ADVERT
}

@Parcelize
data class Battery(
    val component: BatteryComponent,
    val level: Int,
    val status: BatteryStatus,
    val source: BatterySource,
    /** When it was received, in `SystemClock.elapsedRealtime()` milliseconds. 0 for a saved level. */
    val timestamp: Long,
): Parcelable {
    override fun toString(): String {
        return "$component: $status at $level% from $source ($timestamp)"
    }
}

/** False for a part that is away. Its level is the last known one then, or 0 without one. */
val Battery.isCurrent: Boolean
    get() = status != BatteryStatus.DISCONNECTED && status != BatteryStatus.UNKNOWN

/** How long a level stays current without being received again. */
const val BATTERY_CURRENT_MS = 3 * 60_000L

private fun Battery.isOld(now: Long) = now - timestamp > BATTERY_CURRENT_MS

/**
 * A reading older than [BATTERY_CURRENT_MS] becomes one of a part that is away, which keeps its level. The AirPods send
 * a level over AACP only when it changes, so theirs don't age while that link is up ([aacpLinkUp]).
 */
fun Set<Battery>.expired(now: Long, aacpLinkUp: Boolean): Set<Battery> = map {
    val ages = it.isCurrent && !(aacpLinkUp && it.source == BatterySource.AACP)
    if (ages && it.isOld(now)) it.copy(status = BatteryStatus.DISCONNECTED) else it
}.toSet()

/** For the end of the AACP link: the age of the levels the AirPods reported over it counts from [now]. */
fun Set<Battery>.ageFromLinkEnd(now: Long): Set<Battery> = map {
    if (it.isCurrent && it.source == BatterySource.AACP) it.copy(timestamp = now) else it
}.toSet()

/** Every part as one that is away, which keeps its level: for when Bluetooth goes off and nothing can confirm them. */
fun Set<Battery>.allAway(): Set<Battery> = map {
    if (it.isCurrent) it.copy(status = BatteryStatus.DISCONNECTED) else it
}.toSet()

fun Set<Battery>.hasSameState(other: Set<Battery>): Boolean {
    val currentByComponent = associateBy { it.component }
    val otherByComponent = other.associateBy { it.component }

    return currentByComponent.keys == otherByComponent.keys && currentByComponent.all { (component, current) ->
        val otherBattery = otherByComponent[component] ?: return@all false
        current.level == otherBattery.level && current.status == otherBattery.status
    }
}

/**
 * Merges battery readings from a BLE advert into this set. While the AirPods' AACP link is up ([aacpConnected]), a
 * component AACP reports as present keeps its AACP reading: the AirPods send AACP battery updates on every change,
 * while advert levels can lag behind, which made the level tick back (91 -> 92 -> 91). Components AACP reports as
 * disconnected (a bud in the closed case, the case) still take the advert reading.
 *
 * Batched scan results aren't in time order, so a reading older than a current one is ignored. A part that is away
 * takes any: results can arrive seconds after the AirPods said so.
 */
fun Set<Battery>.withAdvertBatteries(updates: Collection<Battery>, aacpConnected: Boolean): Set<Battery> {
    val current = associateBy { it.component }
    val accepted = updates.filterNot { update ->
        val existing = current[update.component] ?: return@filterNot false
        aacpConnected && existing.source == BatterySource.AACP && existing.status != BatteryStatus.DISCONNECTED ||
            existing.isCurrent && update.timestamp < existing.timestamp
    }.associateBy { it.component }
    return (filterNot { it.component in accepted } + accepted.values).toSet()
}

/**
 * Merges a battery message from the AirPods into this set. A level over 100 means unknown and keeps the old reading.
 *
 * With [keepAway], parts the message leaves out stay, and one it reports as away keeps its last level. An advert reading
 * of such a part stays as it is while it is current, and ages on its own.
 */
fun Set<Battery>.withAacpBatteries(updates: Collection<Battery>, keepAway: Boolean): Set<Battery> {
    val current = associateBy { it.component }
    val merged = updates.mapNotNull { update ->
        val existing = current[update.component]
        val isAway = update.status == BatteryStatus.DISCONNECTED
        val isKnown = update.level in 0..100
        when {
            !isAway && !isKnown -> existing
            isAway && keepAway && existing != null -> {
                val isHeard = existing.source != BatterySource.AACP && existing.isCurrent && !existing.isOld(update.timestamp)
                if (isHeard) existing else update.copy(level = existing.level)
            }
            !isKnown -> update.copy(level = 0)
            else -> update
        }
    }
    val reported = updates.map { it.component }.toSet()
    val kept = if (keepAway) filterNot { it.component in reported } else emptyList()
    return (kept + merged).toSet()
}

fun Set<Battery>.format(): String {
    return this.joinToString(separator = "\n") { it.toString() }
}

// TODO: use this for battery too. BatteryComponent is very redundant
enum class DeviceComponent {
    LEFT,
    RIGHT,
    CASE,
    HEADSET
}

enum class ComponentStatus {
    IN_EAR,
    OUT_OF_EAR,
    IN_CASE,
    DISCONNECTED;

    companion object {
        fun fromAirPodsByte(value: Byte): ComponentStatus {
            return when (value.toInt()) {
                0 -> IN_EAR
                1 -> OUT_OF_EAR
                2 -> IN_CASE
                3 -> DISCONNECTED
                else -> throw IllegalArgumentException("Unknown device status value: $value")
            }
        }
    }

    fun toAirPodsByte(): Byte {
        return when (this) {
            IN_EAR -> 0
            OUT_OF_EAR -> 1
            IN_CASE -> 2
            DISCONNECTED -> 3
        }.toByte()
    }
}

data class DeviceComponentState(
    val component: DeviceComponent,
    val status: ComponentStatus
)

enum class PacketDestination {
    DEVICE,
    HOST;
}

enum class NoiseControlMode {
    OFF,  NOISE_CANCELLATION, TRANSPARENCY, ADAPTIVE
}

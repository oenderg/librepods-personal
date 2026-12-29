package me.kavishdevar.librepods.utils

/** Apple's accessory protocol, which AirPods list among their services. */
internal const val AACP_UUID = "74ec2172-0bad-4d01-8f77-997b2be0722a"

/** Whether a device with these service UUIDs is AirPods. */
internal fun hasAacpService(uuids: List<String>) = uuids.any { it.equals(AACP_UUID, ignoreCase = true) }

/** The AirPods among the paired devices, with the counts that tell why there are none. */
internal class PairedAirPods(val addresses: List<String>, val paired: Int, val withServices: Int) {
    /** For the log: no addresses or names. */
    override fun toString() = "$paired paired, $withServices with a service list, ${addresses.size} AirPods"
}

internal fun <T> pairedAirPods(paired: Collection<T>, address: (T) -> String, services: (T) -> List<String>?): PairedAirPods {
    val listed = paired.map { it to services(it).orEmpty() }
    return PairedAirPods(
        addresses = listed.filter { hasAacpService(it.second) }.map { address(it.first) },
        paired = listed.size,
        withServices = listed.count { it.second.isNotEmpty() }
    )
}

/**
 * Bluetooth addresses as libfluoride_hooks reads them: six bytes each, in the order they're written.
 * Anything that isn't an address is left out.
 */
internal fun packBluetoothAddresses(addresses: List<String>): ByteArray {
    val packed = addresses.mapNotNull { address ->
        val parts = address.split(':')
        val bytes = parts.mapNotNull { part -> part.takeIf { it.length == 2 }?.toIntOrNull(16)?.toByte() }
        bytes.takeIf { parts.size == 6 && it.size == 6 }
    }
    return packed.flatten().toByteArray()
}

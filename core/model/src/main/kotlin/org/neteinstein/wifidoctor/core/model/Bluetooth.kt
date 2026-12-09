package org.neteinstein.wifidoctor.core.model

/** Whether the phone can look for Bluetooth devices right now. */
enum class BluetoothStatus {
    /** No Bluetooth Low Energy radio. */
    UNSUPPORTED,

    /** Bluetooth is switched off. */
    OFF,

    /** Android needs the "Nearby devices" permission first. */
    NEEDS_PERMISSION,
    READY,
}

/**
 * One advertisement heard from a Bluetooth Low Energy device: headphones, watches, speakers, TVs,
 * trackers and phones send these several times a second.
 *
 * @property address its Bluetooth address. Phones and many accessories change it every few minutes
 *   for privacy, so the same device can reappear under a new address.
 * @property manufacturer the maker, from the company identifier in the advertisement, when known.
 */
data class BluetoothSighting(
    val address: String,
    val name: String?,
    val rssiDbm: Int,
    val timeMillis: Long,
    val manufacturer: String? = null,
)

/** A Bluetooth device heard recently, with its latest signal. */
data class NearbyBluetoothDevice(
    val address: String,
    val name: String?,
    val manufacturer: String?,
    val rssiDbm: Int,
    val lastSeenMillis: Long,
)

/** The live signal of one Bluetooth device ([address]) while the user walks around to find it. */
data class BluetoothTrack(
    val address: String,
    val device: NearbyBluetoothDevice? = null,
    override val readings: List<SignalReading> = emptyList(),
    override val peakDbm: Int? = null,
    override val isInRange: Boolean = true,
) : SignalSeries {
    override val proximity: Proximity? get() = currentDbm?.let { Proximity.ofBluetooth(it) }
}

package org.neteinstein.wifidoctor.core.data.mapper

/**
 * Makers of common consumer Bluetooth devices, by the company identifier the Bluetooth SIG assigned
 * them, which devices put in front of their manufacturer-specific advertisement data.
 */
object BluetoothCompanies {
    private val names = mapOf(
        0x0006 to "Microsoft",
        0x004C to "Apple",
        0x0057 to "Harman",
        0x0075 to "Samsung",
        0x0087 to "Garmin",
        0x009E to "Bose",
        0x00E0 to "Google",
        0x012D to "Sony",
        0x0171 to "Amazon",
        0x027D to "Huawei",
        0x038F to "Xiaomi",
    )

    fun name(companyId: Int): String? = names[companyId]
}

package com.alhikmah.smms.sync.provider.equran

/**
 * EQuran.id does not return a timezone field. Its prayer times are local wall-clock times for the
 * selected city, so we derive the zone from the province and require it to match the mosque profile
 * timezone before syncing.
 */
object EquranTimezones {
    const val WIB = "Asia/Jakarta"
    const val WITA = "Asia/Makassar"
    const val WIT = "Asia/Jayapura"

    private val zones: Map<String, String> = buildMap {
        // WIB
        listOf(
            "Aceh", "Sumatera Utara", "Sumatera Barat", "Riau", "Jambi",
            "Sumatera Selatan", "Bengkulu", "Lampung", "Kepulauan Bangka Belitung",
            "Kepulauan Riau", "Banten", "DKI Jakarta", "Jawa Barat", "Jawa Tengah",
            "D.I. Yogyakarta", "Jawa Timur", "Kalimantan Barat",
        ).forEach { put(it.lowercase(), WIB) }

        // WITA
        listOf(
            "Bali", "Nusa Tenggara Barat", "Nusa Tenggara Timur",
            "Kalimantan Tengah", "Kalimantan Selatan", "Kalimantan Timur",
            "Kalimantan Utara", "Sulawesi Utara", "Gorontalo", "Sulawesi Tengah",
            "Sulawesi Barat", "Sulawesi Selatan", "Sulawesi Tenggara",
        ).forEach { put(it.lowercase(), WITA) }

        // WIT
        listOf("Maluku", "Maluku Utara", "Papua", "Papua Barat")
            .forEach { put(it.lowercase(), WIT) }
    }

    fun forProvince(province: String): String? = zones[province.trim().lowercase()]

    fun supportedProvinces(): Set<String> = zones.keys
}

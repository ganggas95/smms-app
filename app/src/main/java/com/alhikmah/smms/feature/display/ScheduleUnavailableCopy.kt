package com.alhikmah.smms.feature.display

/**
 * Copy shown when the PRAYER slide has no usable times. Keep the trusted-data case separate from
 * the clock-problem case so the operator knows whether to add a schedule or fix the TV clock.
 */
internal fun scheduleUnavailableTitle(clockWarning: Boolean): String =
    if (clockWarning) {
        "Waktu perangkat belum benar"
    } else {
        "Jadwal shalat belum tersedia"
    }

internal fun scheduleUnavailableHint(clockWarning: Boolean): String =
    if (clockWarning) {
        "Sambungkan internet atau atur jam TV ke waktu otomatis."
    } else {
        "Tambahkan jadwal dari dashboard atau sinkronkan EQuran.id."
    }

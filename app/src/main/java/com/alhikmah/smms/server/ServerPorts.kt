package com.alhikmah.smms.server

/**
 * Pure port selection helper so the fallback policy can be unit tested without binding sockets.
 */
object ServerPorts {
    fun firstFreePort(range: IntRange, isFree: (Int) -> Boolean): Int? =
        range.firstOrNull(isFree)
}

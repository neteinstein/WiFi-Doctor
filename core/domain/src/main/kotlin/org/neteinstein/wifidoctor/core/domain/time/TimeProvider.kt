package org.neteinstein.wifidoctor.core.domain.time

/** Abstraction over the wall clock so time-dependent logic stays deterministic in tests. */
fun interface TimeProvider {
    fun currentTimeMillis(): Long

    companion object {
        val System: TimeProvider = TimeProvider { java.lang.System.currentTimeMillis() }
    }
}

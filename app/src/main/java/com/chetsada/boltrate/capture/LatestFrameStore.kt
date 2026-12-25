package com.chetsada.boltrate.capture

class LatestFrameStore<T>(private val release: (T) -> Unit) {
    private var latest: T? = null

    fun replace(value: T) {
        latest?.let(release)
        latest = value
    }

    fun snapshot(copy: (T) -> T): T? = latest?.let(copy)

    fun clear() {
        latest?.let(release)
        latest = null
    }
}

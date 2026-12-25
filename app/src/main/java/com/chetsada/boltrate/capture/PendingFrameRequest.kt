package com.chetsada.boltrate.capture

class PendingFrameRequest<T>(private val timeoutMillis: Long) {
    private var callback: ((T?) -> Unit)? = null
    private var deadlineMillis: Long = 0

    val isPending: Boolean get() = callback != null

    fun start(nowMillis: Long, callback: (T?) -> Unit): Boolean {
        if (isPending) return false
        this.callback = callback
        deadlineMillis = nowMillis + timeoutMillis
        return true
    }

    fun complete(): ((T?) -> Unit)? = takeCallback()

    fun deliverIfUsable(value: T, isUsable: (T) -> Boolean): Boolean {
        if (!isPending || !isUsable(value)) return false
        val delivery = takeCallback() ?: return false
        delivery(value)
        return true
    }

    fun expire(nowMillis: Long): ((T?) -> Unit)? =
        if (isPending && nowMillis >= deadlineMillis) takeCallback() else null

    fun cancel() {
        callback = null
        deadlineMillis = 0
    }

    private fun takeCallback(): ((T?) -> Unit)? {
        val result = callback
        callback = null
        deadlineMillis = 0
        return result
    }
}

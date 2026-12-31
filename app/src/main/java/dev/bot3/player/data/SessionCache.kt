package dev.bot3.player.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One instance per session. Concurrent readers of the same key share a load. */
internal class SessionCache<K, V : Any> {
    private class Entry<V> {
        val lock = Mutex()
        var value: V? = null
    }

    private val entries = mutableMapOf<K, Entry<V>>()

    suspend fun get(key: K, load: suspend () -> V): V {
        val entry = synchronized(entries) { entries.getOrPut(key) { Entry() } }
        return entry.lock.withLock {
            entry.value ?: load().also { entry.value = it }
        }
    }
}

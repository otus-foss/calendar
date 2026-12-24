package com.otusfoss.calendar.core.storage

import com.otusfoss.core.storage.StringMapStore

/**
 * One app-private store on the device: its [name], the text form of its [key]s and [value]s, and
 * whether each write [commit]s at once, so what waits for the server survives the app closing right
 * after. Renaming a store, or changing its text form, loses what users saved in it.
 */
abstract class StoreSpec<K, V>(
    val name: String,
    val key: TextCodec<K>,
    val value: TextCodec<V>,
    val commit: Boolean = false,
)

/** The values of [spec] kept in [map]. An entry whose key or value no longer reads counts as missing. */
class DeviceStore<K, V>(
    private val map: StringMapStore,
    private val spec: StoreSpec<K, V>,
) {
    fun read(): Map<K, V> =
        map
            .read()
            .mapNotNull { (key, value) -> decoded(key, value) }
            .toMap()

    /** Replaces every saved value with [values]. */
    fun write(values: Map<K, V>) = map.write(encoded(values))

    /** [write] that says whether [values] were stored; when not, the saved values stay. */
    fun commit(values: Map<K, V>): Boolean {
        val before = map.read()
        if (map.commit(encoded(values))) return true
        // What could not be stored may still show in this process, so the saved values go back.
        runCatching { map.write(before) }
        return false
    }

    private fun encoded(values: Map<K, V>): Map<String, String> =
        values.entries.associate { (key, value) -> spec.key.encode(key) to spec.value.encode(value) }

    private fun decoded(
        key: String,
        value: String,
    ): Pair<K, V>? {
        val decodedKey = spec.key.decode(key) ?: return null
        return spec.value.decode(value)?.let { decodedKey to it }
    }
}

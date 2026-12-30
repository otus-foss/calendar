package com.otusfoss.calendar.core.storage

import com.otusfoss.core.jmap.JmapJson
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer

/** How a stored key or value becomes text and back. [decode] gives null for text it cannot read. */
class TextCodec<T>(
    val encode: (T) -> String,
    val decode: (String) -> T?,
) {
    companion object {
        val Text = TextCodec<String>({ it }, { it })

        /** [serializer]'s JSON; text that no longer reads, as after a format change, is missing. */
        fun <T> json(serializer: KSerializer<T>): TextCodec<T> =
            TextCodec(
                { JmapJson.encodeToString(serializer, it) },
                { text -> text.decodedOrNull(serializer) },
            )
    }
}

/** This text decoded by [serializer]; null when it does not read as one. */
internal fun <T> String.decodedOrNull(serializer: DeserializationStrategy<T>): T? =
    try {
        JmapJson.decodeFromString(serializer, this)
    } catch (expected: IllegalArgumentException) {
        // Not JSON, or JSON that no longer fits the type; SerializationException is one of these.
        null
    }

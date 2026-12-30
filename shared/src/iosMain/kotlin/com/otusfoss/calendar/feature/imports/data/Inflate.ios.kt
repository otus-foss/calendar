package com.otusfoss.calendar.feature.imports.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.zlib.MAX_WBITS
import platform.zlib.Z_FINISH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2
import platform.zlib.z_stream

@OptIn(ExperimentalForeignApi::class)
internal actual fun inflate(
    data: ByteArray,
    size: Int,
): ByteArray? {
    // An empty array has no address to give zlib.
    if (size == 0 || data.isEmpty()) return ByteArray(0).takeIf { size == 0 }
    val output = ByteArray(size)
    val done =
        memScoped {
            val stream = alloc<z_stream>()
            // Negative window bits mean DEFLATE without a zlib header.
            if (inflateInit2(stream.ptr, -MAX_WBITS) != Z_OK) return@memScoped false
            data.usePinned { input ->
                output.usePinned { room ->
                    stream.next_in = input.addressOf(0).reinterpret()
                    stream.avail_in = data.size.convert()
                    stream.next_out = room.addressOf(0).reinterpret()
                    stream.avail_out = size.convert()
                    val result = platform.zlib.inflate(stream.ptr, Z_FINISH)
                    inflateEnd(stream.ptr)
                    result == Z_STREAM_END && stream.total_out.toLong() == size.toLong()
                }
            }
        }
    return output.takeIf { done }
}

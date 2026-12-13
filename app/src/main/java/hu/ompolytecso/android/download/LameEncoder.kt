package hu.ompolytecso.android.download

import java.io.Closeable

/** A LAME MP3-kodolo (libompolylame.so) vekony Kotlin-burka. */
class LameEncoder(sampleRate: Int, val channels: Int, bitrateKbps: Int) : Closeable {

    private val handle: Long = nativeInit(sampleRate, channels, bitrateKbps)

    init {
        require(handle != 0L) { "A LAME nem indult el ($sampleRate Hz, $channels csatorna)" }
    }

    /** [pcm]: 16 bites, valtott csatornas minta; [frames]: mintaszam csatornankent. */
    fun encode(pcm: ShortArray, frames: Int, out: ByteArray): Int = nativeEncode(handle, pcm, frames, channels, out)

    fun flush(out: ByteArray): Int = nativeFlush(handle, out)

    /** A vegleges Xing/LAME fejlec (a fajl elejen levo helyorzo helyere irando). */
    fun lameTag(out: ByteArray): Int = nativeLameTag(handle, out)

    override fun close() = nativeClose(handle)

    companion object {
        init {
            System.loadLibrary("ompolylame")
        }

        @JvmStatic private external fun nativeInit(sampleRate: Int, channels: Int, bitrateKbps: Int): Long
        @JvmStatic private external fun nativeEncode(handle: Long, pcm: ShortArray, frames: Int, channels: Int, out: ByteArray): Int
        @JvmStatic private external fun nativeFlush(handle: Long, out: ByteArray): Int
        @JvmStatic private external fun nativeLameTag(handle: Long, out: ByteArray): Int
        @JvmStatic private external fun nativeClose(handle: Long)
    }
}

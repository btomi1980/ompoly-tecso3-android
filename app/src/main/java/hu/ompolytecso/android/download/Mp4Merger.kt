package hu.ompolytecso.android.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Kep + hang osszefuzese MP4-be az Android sajat MediaMuxer-evel, a mintak eredeti
 * idobelyegeivel (semmi ujrakodolas).
 *
 * Miert nem a Media3 Transformer: annak MP4-iroja a 44,1 kHz-es AAC hangot 48 kHz-es
 * idoskalara irja, keretenkent felfele kerekitve (1115 a pontos 1114,56 helyett), igy a
 * hang hosszu videonal egyre jobban lemarad (84 percnel kb. 2 mp).
 */
object Mp4Merger {

    /** A muxer nem fogadja a formatumot (pl. regi telefon VP9/AV1-gyel): mehet a tartalek ut. */
    class UnsupportedException(cause: Throwable) : Exception(cause)

    /**
     * @param onProgress 0..1, a kep idobelyege szerint
     * @param isCancelled megszakitas ellenorzese a masolas kozben
     */
    fun merge(
        video: File,
        audio: File,
        out: File,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ) {
        val vEx = MediaExtractor().apply { setDataSource(video.absolutePath) }
        val aEx = MediaExtractor().apply { setDataSource(audio.absolutePath) }
        var muxer: MediaMuxer? = null
        var started = false
        try {
            val vTrack = findTrack(vEx, "video/") ?: throw IllegalStateException("Nincs kepsav")
            val aTrack = findTrack(aEx, "audio/") ?: throw IllegalStateException("Nincs hangsav")
            vEx.selectTrack(vTrack); aEx.selectTrack(aTrack)
            val vFormat = vEx.getTrackFormat(vTrack)
            val aFormat = aEx.getTrackFormat(aTrack)
            val durationUs = if (vFormat.containsKey(MediaFormat.KEY_DURATION)) vFormat.getLong(MediaFormat.KEY_DURATION) else 0L

            out.delete()
            val m = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = m
            val vOut: Int
            val aOut: Int
            try {
                vOut = m.addTrack(vFormat)
                aOut = m.addTrack(aFormat)
                m.start()
                started = true
            } catch (e: Exception) {
                throw UnsupportedException(e)
            }

            val bufSize = maxOf(maxInput(vFormat), maxInput(aFormat), 16 * 1024 * 1024)
            val buf = ByteBuffer.allocateDirect(bufSize)
            val info = MediaCodec.BufferInfo()
            var vDone = false
            var aDone = false
            var lastReport = -1
            // Idoben osszefesulve irjuk a ket savot, hogy a fajl jol tagolt legyen
            while (!vDone || !aDone) {
                if (isCancelled()) throw InterruptedException()
                val vt = if (vDone) Long.MAX_VALUE else vEx.sampleTime
                val at = if (aDone) Long.MAX_VALUE else aEx.sampleTime
                if (!vDone && vt < 0) { vDone = true; continue }
                if (!aDone && at < 0) { aDone = true; continue }
                val useVideo = vt <= at
                val ex = if (useVideo) vEx else aEx
                buf.clear()
                val size = ex.readSampleData(buf, 0)
                if (size < 0) {
                    if (useVideo) vDone = true else aDone = true
                    continue
                }
                info.offset = 0
                info.size = size
                info.presentationTimeUs = ex.sampleTime
                info.flags = if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                m.writeSampleData(if (useVideo) vOut else aOut, buf, info)
                ex.advance()
                if (useVideo && durationUs > 0) {
                    val pct = (info.presentationTimeUs * 100 / durationUs).toInt().coerceIn(0, 100)
                    if (pct != lastReport) { lastReport = pct; onProgress(pct / 100f) }
                }
            }
            m.stop()
            started = false
        } finally {
            runCatching { if (started) muxer?.stop() }
            runCatching { muxer?.release() }
            vEx.release(); aEx.release()
        }
    }

    private fun findTrack(ex: MediaExtractor, prefix: String): Int? =
        (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true
        }

    private fun maxInput(f: MediaFormat): Int =
        if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
}

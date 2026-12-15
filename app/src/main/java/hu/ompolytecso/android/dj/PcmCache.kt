package hu.ompolytecso.android.dj

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.channels.FileChannel

/**
 * A szam teljes, dekodolt hangja (PCM) a gyorsitotarban: 44 100 Hz, sztereo, 16 bit.
 * A deck-motor ebbol olvas mintara pontosan (hurok, SLICER, visszajatszas, fekezes),
 * ugy, ahogy a PC-s Web Audio is dekodolt pufferbol jatszik.
 */
object PcmCache {
    const val RATE = 44100

    fun fileFor(ctx: Context, key: String): File = File(DjCache.dir(ctx), "pcm_${key.hashCode().toUInt()}.raw")

    /** Dekodolas a fajlba (ha meg nincs meg). A haladast 0..1 kozott jelzi. */
    fun ensure(ctx: Context, uri: Uri, out: File, onProgress: (Float) -> Unit) {
        if (out.exists() && out.length() > 0) { DjCache.touch(out); return }
        val tmp = File(out.parentFile, out.name + ".part")
        decode(ctx, uri, tmp, onProgress)
        tmp.renameTo(out)
    }

    /** A fajl memoriaba kepezve, 16 bites mintakent (L, R, L, R, ...). */
    fun map(file: File): ShortBuffer {
        RandomAccessFile(file, "r").use { raf ->
            val mb = raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, raf.length())
            mb.order(ByteOrder.LITTLE_ENDIAN)
            return mb.asShortBuffer()
        }
    }

    private fun decode(ctx: Context, uri: Uri, dst: File, onProgress: (Float) -> Unit) {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, uri, null)
        val track = (0 until ex.trackCount).first {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        }
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L
        var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var isFloat = false
        val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(fmt, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        var inDone = false
        var outDone = false
        // linearis atmintavetelezes 44,1 kHz-re (a YouTube-hang mar eleve az)
        var step = rate.toDouble() / RATE
        var phase = 0.0
        var prevL = 0f; var prevR = 0f
        val sink = BufferedOutputStream(FileOutputStream(dst), 1 shl 16)
        val bytes = ByteArray(4)
        fun put(l: Float, r: Float) {
            val a = (l.coerceIn(-1f, 1f) * 32767).toInt(); val b = (r.coerceIn(-1f, 1f) * 32767).toInt()
            bytes[0] = a.toByte(); bytes[1] = (a shr 8).toByte(); bytes[2] = b.toByte(); bytes[3] = (b shr 8).toByte()
            sink.write(bytes)
        }
        try {
            while (!outDone) {
                if (!inDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val sz = ex.readSampleData(buf, 0)
                        if (sz < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { codec.queueInputBuffer(i, 0, sz, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = codec.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    step = rate.toDouble() / RATE
                } else if (o >= 0) {
                    if (info.size > 0) {
                        val buf = codec.getOutputBuffer(o)!!
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        buf.order(ByteOrder.LITTLE_ENDIAN)
                        val fb = if (isFloat) buf.asFloatBuffer() else null
                        val sb = if (isFloat) null else buf.asShortBuffer()
                        val frames = (fb?.remaining() ?: sb!!.remaining()) / ch
                        for (f in 0 until frames) {
                            val l = if (fb != null) fb.get(f * ch) else sb!!.get(f * ch) / 32768f
                            val r = if (ch > 1) (if (fb != null) fb.get(f * ch + 1) else sb!!.get(f * ch + 1) / 32768f) else l
                            if (rate == RATE) put(l, r)
                            else {
                                // a ket bemeneti minta kozott kiadjuk az osszes kimeneti mintat
                                while (phase < 1.0) {
                                    put(prevL + (l - prevL) * phase.toFloat(), prevR + (r - prevR) * phase.toFloat())
                                    phase += step
                                }
                                phase -= 1.0
                            }
                            prevL = l; prevR = r
                        }
                        if (durUs > 0) onProgress((info.presentationTimeUs.toFloat() / durUs).coerceIn(0f, 1f))
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                }
            }
        } finally {
            sink.close()
            runCatching { codec.stop() }; codec.release(); ex.release()
        }
    }
}

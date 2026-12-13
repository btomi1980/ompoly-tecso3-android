package hu.ompolytecso.android.dj

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Egy szam elemzese: tempo, hangnem, hangosság, a hangos resz eleje/vege. */
data class TrackAnalysis(
    val durationMs: Long,
    val bpm: Float,
    val keyName: String,     // pl. "Am", "C#m", "D"
    val camelot: String,     // pl. "8A"
    val keyIndex: Int,       // 0..11 = C..B, + 12 ha moll
    val lufs: Float,
    val startMs: Long,
    val endMs: Long
)

object TrackAnalyzer {
    private const val SR = 11025

    fun analyze(ctx: Context, uri: Uri, onProgress: (Float) -> Unit = {}): TrackAnalysis {
        val (mono, durationMs) = decodeMono(ctx, uri, onProgress)
        require(mono.size > SR * 5) { "Túl rövid vagy üres hangfájl" }
        val (startMs, endMs) = soundBounds(mono)
        return TrackAnalysis(
            durationMs = durationMs,
            bpm = detectBpm(mono),
            keyName = "", camelot = "", keyIndex = -1,
            lufs = loudness(mono),
            startMs = startMs, endMs = endMs
        ).let { a ->
            val k = detectKey(mono)
            a.copy(keyName = KEY_NAMES[k], camelot = CAMELOT[k], keyIndex = k)
        }
    }

    // ------------------------------------------------------------ dekodolas

    /** Mono, ~11 kHz-es minta (atlagolo leszabas). */
    private fun decodeMono(ctx: Context, uri: Uri, onProgress: (Float) -> Unit): Pair<FloatArray, Long> {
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

        var out = FloatArray(if (durUs > 0) (durUs / 1_000_000.0 * SR).toInt() + SR else SR * 600)
        var n = 0
        var acc = 0f
        var accCount = 0
        var step = rate.toDouble() / SR
        var phase = 0.0
        val info = MediaCodec.BufferInfo()
        var inDone = false
        var outDone = false
        try {
            while (!outDone) {
                if (!inDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val sz = ex.readSampleData(buf, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, sz, ex.sampleTime, 0); ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = codec.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    step = rate.toDouble() / SR
                } else if (o >= 0) {
                    if (info.size > 0) {
                        val buf = codec.getOutputBuffer(o)!!
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        buf.order(ByteOrder.LITTLE_ENDIAN)
                        val frames: Int
                        val get: (Int) -> Float
                        if (isFloat) {
                            val fb = buf.asFloatBuffer(); frames = fb.remaining() / ch
                            get = { idx -> fb.get(idx) }
                        } else {
                            val sb = buf.asShortBuffer(); frames = sb.remaining() / ch
                            get = { idx -> sb.get(idx) / 32768f }
                        }
                        for (f in 0 until frames) {
                            var s = 0f
                            for (c in 0 until ch) s += get(f * ch + c)
                            acc += s / ch; accCount++
                            phase += 1.0
                            if (phase >= step) {
                                phase -= step
                                if (n >= out.size) out = out.copyOf(out.size * 2)
                                out[n++] = acc / accCount
                                acc = 0f; accCount = 0
                            }
                        }
                        if (durUs > 0) onProgress((info.presentationTimeUs.toFloat() / durUs).coerceIn(0f, 1f))
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                }
            }
        } finally {
            runCatching { codec.stop() }; codec.release(); ex.release()
        }
        val durMs = if (durUs > 0) durUs / 1000 else n * 1000L / SR
        return out.copyOf(n) to durMs
    }

    // ------------------------------------------------------------ hangos resz

    private fun soundBounds(x: FloatArray): Pair<Long, Long> {
        val win = SR / 20   // 50 ms
        val thr = 10f.pow(-45f / 20f)
        fun rms(from: Int): Float {
            var s = 0.0
            val to = minOf(from + win, x.size)
            for (i in from until to) s += x[i] * x[i]
            return sqrt(s / max(1, to - from)).toFloat()
        }
        var start = 0
        while (start + win < x.size && rms(start) < thr) start += win
        var end = x.size - win
        while (end > start && rms(end) < thr) end -= win
        return (start * 1000L / SR) to ((end + win) * 1000L / SR)
    }

    // ------------------------------------------------------------ hangossag (EBU R128 kozelites)

    private fun loudness(x: FloatArray): Float {
        // K-sulyozas: magas polc (+4 dB, 1681 Hz) + felulatereszto (38 Hz)
        val y = biquad(x, highShelf(1681.97, 4.0, 0.7071), ) .let { biquad(it, highPass(38.13, 0.5003)) }
        val block = (0.4 * SR).toInt()
        val hop = block / 4
        val powers = ArrayList<Double>()
        var i = 0
        while (i + block <= y.size) {
            var s = 0.0
            for (k in i until i + block) s += y[k] * y[k]
            powers += s / block
            i += hop
        }
        if (powers.isEmpty()) return -23f
        fun lufsOf(p: Double) = -0.691 + 10 * log10(max(p, 1e-12))
        val abs = powers.filter { lufsOf(it) > -70 }
        if (abs.isEmpty()) return -70f
        val relThr = lufsOf(abs.average()) - 10
        val gated = abs.filter { lufsOf(it) > relThr }
        // mono osszeg -> sztereo becsles: +3 dB
        return (lufsOf(gated.average()) + 3.01).toFloat()
    }

    private class Coef(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double)

    private fun highShelf(f0: Double, gainDb: Double, q: Double): Coef {
        val a = 10.0.pow(gainDb / 40)
        val w = 2 * PI * f0 / SR
        val alpha = sin(w) / (2 * q)
        val c = cos(w)
        val sa = 2 * sqrt(a) * alpha
        val a0 = (a + 1) - (a - 1) * c + sa
        return Coef(
            a * ((a + 1) + (a - 1) * c + sa) / a0, -2 * a * ((a - 1) + (a + 1) * c) / a0,
            a * ((a + 1) + (a - 1) * c - sa) / a0, 2 * ((a - 1) - (a + 1) * c) / a0,
            ((a + 1) - (a - 1) * c - sa) / a0
        )
    }

    private fun highPass(f0: Double, q: Double): Coef {
        val w = 2 * PI * f0 / SR
        val alpha = sin(w) / (2 * q)
        val c = cos(w)
        val a0 = 1 + alpha
        return Coef((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
    }

    private fun biquad(x: FloatArray, k: Coef): FloatArray {
        val y = FloatArray(x.size)
        var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        for (i in x.indices) {
            val v = k.b0 * x[i] + k.b1 * x1 + k.b2 * x2 - k.a1 * y1 - k.a2 * y2
            x2 = x1; x1 = x[i].toDouble(); y2 = y1; y1 = v
            y[i] = v.toFloat()
        }
        return y
    }

    // ------------------------------------------------------------ tempo

    private fun detectBpm(x: FloatArray): Float {
        val n = 512
        val hop = 256
        val fps = SR.toDouble() / hop
        val frames = (x.size - n) / hop
        if (frames < 100) return 120f
        val win = hann(n)
        val re = DoubleArray(n); val im = DoubleArray(n)
        var prev = DoubleArray(n / 2)
        val env = DoubleArray(frames)
        for (f in 0 until frames) {
            val o = f * hop
            for (i in 0 until n) { re[i] = x[o + i] * win[i]; im[i] = 0.0 }
            fft(re, im)
            var flux = 0.0
            val mag = DoubleArray(n / 2)
            for (k in 1 until n / 2) {
                mag[k] = ln(1 + 100 * sqrt(re[k] * re[k] + im[k] * im[k]))
                val d = mag[k] - prev[k]
                if (d > 0) flux += d
            }
            prev = mag
            env[f] = flux
        }
        // atlag levonasa (lokalis)
        val mean = env.average()
        for (i in env.indices) env[i] = max(0.0, env[i] - mean)

        val minLag = (fps * 60 / 200).toInt()
        val maxLag = (fps * 60 / 60).toInt()
        var bestLag = minLag
        var best = -1.0
        val scores = DoubleArray(maxLag + 2)
        for (lag in minLag..maxLag) {
            var s = 0.0
            for (i in 0 until frames - lag) s += env[i] * env[i + lag]
            val bpm = fps * 60 / lag
            // eszlelt tempora (120 BPM kornyeke) eso enyhe sulyozas
            val w = exp(-0.5 * (log2(bpm / 120.0) / 0.9).let { it * it })
            scores[lag] = s * w
            if (scores[lag] > best) { best = scores[lag]; bestLag = lag }
        }
        // parabolikus finomitas
        var lag = bestLag.toDouble()
        if (bestLag in (minLag + 1) until maxLag) {
            val a = scores[bestLag - 1]; val b = scores[bestLag]; val c = scores[bestLag + 1]
            val d = a - 2 * b + c
            if (d != 0.0) lag += 0.5 * (a - c) / d
        }
        var bpm = fps * 60 / lag
        while (bpm < 70) bpm *= 2
        while (bpm > 180) bpm /= 2
        return ((bpm * 10).roundToInt() / 10.0).toFloat()
    }

    // ------------------------------------------------------------ hangnem (Krumhansl–Schmuckler)

    private val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
    private val NOTES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val KEY_NAMES = Array(24) { if (it < 12) NOTES[it] else NOTES[it - 12] + "m" }
    // Camelot: dur = B, moll = A
    private val CAMELOT_MAJOR = intArrayOf(8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1)
    private val CAMELOT_MINOR = intArrayOf(5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10)
    val CAMELOT = Array(24) { if (it < 12) "${CAMELOT_MAJOR[it]}B" else "${CAMELOT_MINOR[it - 12]}A" }

    private fun detectKey(x: FloatArray): Int {
        val n = 4096
        val hop = 2048
        val chroma = DoubleArray(12)
        val win = hann(n)
        val re = DoubleArray(n); val im = DoubleArray(n)
        var o = 0
        // bin -> hangosztaly elore
        val pc = IntArray(n / 2) { k ->
            val f = k * SR.toDouble() / n
            if (f < 60 || f > 2000) -1 else (((12 * log2(f / 440.0) + 69).roundToInt()) % 12 + 12) % 12
        }
        while (o + n <= x.size) {
            for (i in 0 until n) { re[i] = x[o + i] * win[i]; im[i] = 0.0 }
            fft(re, im)
            for (k in 1 until n / 2) {
                val p = pc[k]
                if (p >= 0) chroma[p] += sqrt(sqrt(re[k] * re[k] + im[k] * im[k]))
            }
            o += hop
        }
        var bestK = 0
        var best = -2.0
        for (k in 0 until 24) {
            val prof = if (k < 12) MAJOR else MINOR
            val root = k % 12
            val r = corr(DoubleArray(12) { chroma[(it + root) % 12] }, prof)
            if (r > best) { best = r; bestK = k }
        }
        return bestK
    }

    private fun corr(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average(); val mb = b.average()
        var s = 0.0; var sa = 0.0; var sb = 0.0
        for (i in a.indices) {
            s += (a[i] - ma) * (b[i] - mb); sa += (a[i] - ma) * (a[i] - ma); sb += (b[i] - mb) * (b[i] - mb)
        }
        return s / sqrt(sa * sb + 1e-12)
    }

    // ------------------------------------------------------------ seged

    private fun hann(n: Int) = DoubleArray(n) { 0.5 - 0.5 * cos(2 * PI * it / (n - 1)) }

    /** Helyben vegzett radix-2 FFT. */
    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
                for (k in 0 until len / 2) {
                    val ar = re[i + k + len / 2] * cr - im[i + k + len / 2] * ci
                    val ai = re[i + k + len / 2] * ci + im[i + k + len / 2] * cr
                    re[i + k + len / 2] = re[i + k] - ar; im[i + k + len / 2] = im[i + k] - ai
                    re[i + k] += ar; im[i + k] += ai
                    val ncr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun Double.pow(e: Double) = Math.pow(this, e)
    private fun Float.pow(e: Float) = Math.pow(this.toDouble(), e.toDouble()).toFloat()

    @Suppress("unused") private fun unusedTan(x: Double) = tan(x) + abs(x)
}

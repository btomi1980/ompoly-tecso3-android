package hu.ompolytecso.android.dj

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Egy deck hangfeldolgozasa a lejatszoban: HI/MID/LO EQ, erosites
 * (Auto Gain × fader × crossfader × MASTER), lagy limiter, es a VU-meroknek
 * a fader UTANI szint (L/R, valamint LO/MID/HI savszint).
 */
@OptIn(UnstableApi::class)
class DeckProcessor : BaseAudioProcessor() {

    // ---- beallitasok (barmely szalrol irhatok)
    @Volatile var lowDb = 0f
    @Volatile var midDb = 0f
    @Volatile var highDb = 0f
    @Volatile var gain = 1f

    // ---- merok (a felulet olvassa); 0..1 linearis RMS
    @Volatile var levelL = 0f
    @Volatile var levelR = 0f
    @Volatile var bandLow = 0f
    @Volatile var bandMid = 0f
    @Volatile var bandHigh = 0f

    private var rate = 44100
    private var channels = 2
    private var curGain = 1f
    private var appliedLow = Float.NaN
    private var appliedMid = Float.NaN
    private var appliedHigh = Float.NaN
    private val low = Array(2) { Biquad() }
    private val mid = Array(2) { Biquad() }
    private val high = Array(2) { Biquad() }
    // savmerok szuroi (mono)
    private val mLow = Biquad()
    private val mHigh = Biquad()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount > 2) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        rate = inputAudioFormat.sampleRate
        channels = inputAudioFormat.channelCount
        appliedLow = Float.NaN
        mLow.setLowPass(rate, 250.0)
        mHigh.setHighPass(rate, 4000.0)
        return inputAudioFormat
    }

    private fun updateFilters() {
        if (lowDb != appliedLow || midDb != appliedMid || highDb != appliedHigh) {
            appliedLow = lowDb; appliedMid = midDb; appliedHigh = highDb
            for (c in 0 until 2) {
                low[c].setLowShelf(rate, 250.0, lowDb.toDouble())
                mid[c].setPeak(rate, 1000.0, 0.8, midDb.toDouble())
                high[c].setHighShelf(rate, 4000.0, highDb.toDouble())
            }
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        updateFilters()
        val out = replaceOutputBuffer(bytes)
        val input = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val frames = bytes / (2 * channels)
        val target = gain
        val start = curGain
        val eqOn = lowDb != 0f || midDb != 0f || highDb != 0f
        var sumL = 0.0; var sumR = 0.0; var sLo = 0.0; var sMid = 0.0; var sHi = 0.0
        for (f in 0 until frames) {
            // erosites simitasa a pufferen belul (nincs pattogas)
            val g = start + (target - start) * (f + 1) / frames
            var mono = 0.0
            for (c in 0 until channels) {
                var x = input.short / 32768.0
                if (eqOn) x = high[c].process(mid[c].process(low[c].process(x)))
                x *= g
                // lagy limiter 0,9 felett
                if (abs(x) > 0.9) x = 0.9 * (if (x > 0) 1 else -1) + 0.1 * tanh((abs(x) - 0.9) / 0.1) * (if (x > 0) 1 else -1)
                val s = (x * 32767).coerceIn(-32768.0, 32767.0)
                out.putShort(s.toInt().toShort())
                if (c == 0) sumL += x * x else sumR += x * x
                mono += x
            }
            if (channels == 1) sumR = sumL
            mono /= channels
            val lo = mLow.process(mono)
            val hi = mHigh.process(mono)
            sLo += lo * lo; sHi += hi * hi
            val m = mono - lo - hi
            sMid += m * m
        }
        curGain = target
        inputBuffer.position(inputBuffer.limit())
        out.flip()
        if (frames > 0) {
            levelL = sqrt(sumL / frames).toFloat()
            levelR = sqrt(sumR / frames).toFloat()
            bandLow = sqrt(sLo / frames).toFloat()
            bandMid = sqrt(sMid / frames).toFloat()
            bandHigh = sqrt(sHi / frames).toFloat()
        }
    }

    override fun onFlush() {
        low.forEach { it.reset() }; mid.forEach { it.reset() }; high.forEach { it.reset() }
    }

    override fun onReset() {
        levelL = 0f; levelR = 0f; bandLow = 0f; bandMid = 0f; bandHigh = 0f
    }

    /** RBJ-fele biquad szuro. */
    private class Biquad {
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0
        private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0

        fun reset() { x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0 }

        fun process(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            return y
        }

        private fun set(nb0: Double, nb1: Double, nb2: Double, na0: Double, na1: Double, na2: Double) {
            b0 = nb0 / na0; b1 = nb1 / na0; b2 = nb2 / na0; a1 = na1 / na0; a2 = na2 / na0
        }

        fun setLowShelf(fs: Int, f0: Double, db: Double) {
            val a = 10.0.pow(db / 40); val w = 2 * PI * f0 / fs; val c = cos(w)
            val alpha = sin(w) / 2 * sqrt(2.0); val sa = 2 * sqrt(a) * alpha
            set(a * ((a + 1) - (a - 1) * c + sa), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - sa),
                (a + 1) + (a - 1) * c + sa, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - sa)
        }

        fun setHighShelf(fs: Int, f0: Double, db: Double) {
            val a = 10.0.pow(db / 40); val w = 2 * PI * f0 / fs; val c = cos(w)
            val alpha = sin(w) / 2 * sqrt(2.0); val sa = 2 * sqrt(a) * alpha
            set(a * ((a + 1) + (a - 1) * c + sa), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - sa),
                (a + 1) - (a - 1) * c + sa, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - sa)
        }

        fun setPeak(fs: Int, f0: Double, q: Double, db: Double) {
            val a = 10.0.pow(db / 40); val w = 2 * PI * f0 / fs; val alpha = sin(w) / (2 * q); val c = cos(w)
            set(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
        }

        fun setLowPass(fs: Int, f0: Double) {
            val w = 2 * PI * f0 / fs; val alpha = sin(w) / (2 * 0.7071); val c = cos(w)
            set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
        }

        fun setHighPass(fs: Int, f0: Double) {
            val w = 2 * PI * f0 / fs; val alpha = sin(w) / (2 * 0.7071); val c = cos(w)
            set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
        }
    }

    companion object {
        fun dbToLin(db: Float) = 10f.pow(db / 20f)
        @Suppress("unused") fun maxOf3(a: Float, b: Float, c: Float) = max(a, max(b, c))
    }
}

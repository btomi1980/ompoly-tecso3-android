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

    // ---- cut-effektek (FX ful). fxType: DjFx kod, 0 = nincs; fxPeriod: a valasztott hossz mp-ben
    @Volatile var fxType = 0
    /** DEPTH (PC: CUT FX melyseg), 0..1, alap 82%. */
    @Volatile var fxDepth = 0.82f
    @Volatile var fxPeriod = 0.5f
    /** Az utemracshoz igazitas: az effekt periodusan belul hol jar most a szam (mp). */
    @Volatile var fxOffset = 0f
    /** Minden fxOn noveli: a processzor ebbol tudja, hogy a fazist ujra kell igazitani (pl. hosszvaltasnal). */
    @Volatile var fxGen = 0
    private var fxGenSeen = 0
    /**
     * Visszajatszas: 0 = ki; > 0 = a mar lejatszott hang visszafele, ekkora sebesseggel
     * (1 = valos ido, a backspinnel gyorsul). Az utolso ~12 mp-et folyamatosan felvesszuk.
     */
    @Volatile var reverseRate = 0f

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

    // ---- effekt-allapot
    private var fxCur = 0            // az eppen szolo (vagy kiuszo) effekt
    private var fxMix = 0.0          // 0..1 attunes a tiszta es az effektes hang kozott
    private var fxT = 0L             // az effekt kezdete ota eltelt mintak
    private val rnd = java.util.Random(7)
    private var dl = Array(2) { FloatArray(1) }   // kesleltetovonal (echo, flanger)
    private var dlPos = 0
    private val combs = Array(2) { c -> intArrayOf(1116, 1188, 1277, 1356).map { Comb(it + c * 23) } }
    private val aps = Array(2) { c -> intArrayOf(556, 441).map { Allpass(it + c * 23) } }
    private val svfLow = DoubleArray(2); private val svfBand = DoubleArray(2)
    private val ph = Array(2) { DoubleArray(4) }; private val phOut = DoubleArray(2)
    private val hold = DoubleArray(2); private var holdN = 0
    private val frameIn = DoubleArray(2)
    private var lastL = 0.0; private var lastR = 0.0
    // FILTER: RBJ alulatereszto, 16 mintankent ujraszamolt egyutthatokkal
    private val flX1 = DoubleArray(2); private val flX2 = DoubleArray(2)
    private val flY1 = DoubleArray(2); private val flY2 = DoubleArray(2)
    private var flB0 = 1.0; private var flB1 = 0.0; private var flB2 = 0.0; private var flA1 = 0.0; private var flA2 = 0.0
    private val vinLp = DoubleArray(2)
    // Lo-Fi alulatereszto (RBJ biquad) allapota csatornankent
    private val lfX1 = DoubleArray(2); private val lfX2 = DoubleArray(2)
    private val lfY1 = DoubleArray(2); private val lfY2 = DoubleArray(2)
    private var lfB0 = 1.0; private var lfB1 = 0.0; private var lfB2 = 0.0; private var lfA1 = 0.0; private var lfA2 = 0.0
    private var lfDepth = -1f
    private var echoTail = 0L
    // visszajatszas: korkoros "felvetel" a mar lejatszott hangrol (EQ utan, erosites elott)
    private var hist = FloatArray(0)
    private var histFrames = 0
    private var histPos = 0          // a kovetkezo irando keret
    private var histFill = 0
    private var revRead = -1.0       // olvaso-pozicio keretben (visszafele halad); < 0: nem fut
    private var revMix = 0.0
    private var revLeft = 0.0        // ennyi keret van meg a felvetelben visszafele

    private fun ensureDelay() {
        val need = (rate * 3.9).toInt()   // az ECHO a PC-n 3,8 mp-ig kesleltet
        if (dl[0].size != need) { dl = Array(2) { FloatArray(need) }; dlPos = 0 }
    }

    private fun resetFx() {
        fxT = (fxOffset * rate).toLong().coerceAtLeast(0)
        dl.forEach { it.fill(0f) }
        combs.forEach { l -> l.forEach { it.clear() } }; aps.forEach { l -> l.forEach { it.clear() } }
        svfLow.fill(0.0); svfBand.fill(0.0); ph.forEach { it.fill(0.0) }; phOut.fill(0.0); vinLp.fill(0.0)
        lfX1.fill(0.0); lfX2.fill(0.0); lfY1.fill(0.0); lfY2.fill(0.0)
        flX1.fill(0.0); flX2.fill(0.0); flY1.fill(0.0); flY2.fill(0.0)
    }

    /** Egy minta az effekten at (c: csatorna, t: mp az effekt eleje ota, p: periodus mp). */
    private fun fx(type: Int, c: Int, x: Double, t: Double, p: Double): Double {
        val ph01 = (t / p) % 1.0
        return when (type) {
            // ---- kapuk: a PC cutFxGainAt gorbei (a DEPTH a tiszta-effektes keverekben: low = 1 - depth)
            FX_CHOPPA -> {
                val pattern = CHOPPA
                val scaled = ph01 * 8
                val idx = scaled.toInt() % 8
                val local = scaled - kotlin.math.floor(scaled)
                val cur = pattern[idx]; val next = pattern[(idx + 1) % 8]
                val blend = if (local > 0.84) smooth((local - 0.84) / 0.16) else 0.0
                x * (cur + (next - cur) * blend)
            }
            FX_CUT -> x * when {
                ph01 < 0.46 -> 1.0
                ph01 < 0.54 -> 1 - smooth((ph01 - 0.46) / 0.08)
                ph01 < 0.94 -> 0.0
                else -> smooth((ph01 - 0.94) / 0.06)
            }
            FX_PUMPER -> x * (if (ph01 < 0.12) 0.0 else smooth((ph01 - 0.12) / 0.68))
            // PC: StereoPanner, pan = sin(2*pi*fazis) * DEPTH (itt belul kezelve)
            FX_PAN -> {
                if (channels == 1) x else {
                    val pan = sin(2 * PI * ph01) * fxDepth
                    // a Web Audio StereoPanner sztereo jelre: a tulso oldal atfolyik
                    val l = lastL; val r = lastR
                    if (pan <= 0) {
                        val a = (pan + 1) * PI / 2
                        if (c == 0) l + r * cos(a) else r * sin(a)
                    } else {
                        val a = pan * PI / 2
                        if (c == 0) l * cos(a) else r + l * sin(a)
                    }
                }
            }
            FX_ECHO -> x + echo(c, x, p)
            FX_REVERB -> {
                var wet = 0.0
                for (cb in combs[c]) wet += cb.process(x * 0.25)
                for (ap in aps[c]) wet = ap.process(wet)
                // PC: tiszta 1 - 0,18*d, zengo 0,85*d (itt belul kezelve)
                x * (1 - 0.18 * fxDepth) + wet * 0.85 * fxDepth
            }
            FX_FILTER -> {
                // PC cutFxFilterFrequencyAt: koszinuszos soepres, a periodus elejen zart (260 Hz)
                if (c == 0 && (fxT and 15L) == 0L) {
                    val sweep = (1 - cos(ph01 * PI * 2)) / 2
                    val f0 = 20000.0 * (260.0 / 20000.0).pow(fxDepth * (1 - sweep))
                    val w = 2 * PI * (f0 / rate).coerceAtMost(0.45)
                    val al = sin(w) / (2 * 0.9)
                    val cw = cos(w)
                    val a0 = 1 + al
                    flB0 = (1 - cw) / 2 / a0; flB1 = (1 - cw) / a0; flB2 = flB0
                    flA1 = -2 * cw / a0; flA2 = (1 - al) / a0
                }
                val y = flB0 * x + flB1 * flX1[c] + flB2 * flX2[c] - flA1 * flY1[c] - flA2 * flY2[c]
                flX2[c] = flX1[c]; flX1[c] = x; flY2[c] = flY1[c]; flY1[c] = y
                y
            }
            FX_FLANGER -> {
                // PC: 6 ms +- 4,5 ms * DEPTH kesleltetes, 1/periodus LFO, tiszta 0,72 + effekt 0,72 * DEPTH
                val d = (0.006 + 0.0045 * fxDepth * sin(2 * PI * t / p)) * rate
                val i = d.toInt(); val fr = d - i
                val sz = dl[c].size
                val a = dl[c][(dlPos - i + sz * 2) % sz]; val b = dl[c][(dlPos - i - 1 + sz * 2) % sz]
                val r = a + (b - a) * fr
                dl[c][dlPos] = x.toFloat()
                x * 0.72 + r * 0.72 * fxDepth
            }
            FX_PHASER -> {
                val lfo = 0.5 + 0.5 * sin(2 * PI * t / p)
                val fc = 300.0 + 2700.0 * lfo
                val tn = kotlin.math.tan(PI * fc / rate)
                val a = (tn - 1) / (tn + 1)
                var y = x + phOut[c] * 0.6
                for (k in 0 until 4) {
                    val z = ph[c][k]
                    val o = a * y + z
                    ph[c][k] = y - a * o
                    y = o
                }
                phOut[c] = y
                (x + y) * 0.6
            }
            FX_LOFI -> {
                // PC (cutFxLofiSample + lowpass): bitmelyseg 16 -> 2 bit a DEPTH szerint, utana
                // rezonans alulatereszto 20 kHz -> 1,4 kHz kozott - ettol lesz "telefonos", tompa
                val depth = fxDepth.toDouble().coerceIn(0.0, 1.0)
                val bits = maxOf(2, Math.round(16 - depth * 14).toInt())
                val levels = (1 shl bits).toDouble()
                val q = Math.round(x.coerceIn(-1.0, 1.0) * levels) / levels
                val y = lfB0 * q + lfB1 * lfX1[c] + lfB2 * lfX2[c] - lfA1 * lfY1[c] - lfA2 * lfY2[c]
                lfX2[c] = lfX1[c]; lfX1[c] = q; lfY2[c] = lfY1[c]; lfY1[c] = y
                y
            }
            FX_BACKSPIN -> {
                // PC (cutFxBackspinDelayAt): periodusonkent egyre nyulo kesleltetes (lefele csuszo,
                // "visszaporgo" hang), a periodus vegere halkulva; a tiszta jel 12%-on
                val depth = fxDepth.toDouble().coerceIn(0.0, 1.0)
                val maximum = minOf(0.72, maxOf(0.04, p) * 0.88)
                val delay = (0.002 + maximum * ph01 * ph01 * depth) * rate
                val sz = dl[c].size
                val i = delay.toInt(); val fr = delay - i
                val a = dl[c][(dlPos - i + sz * 2) % sz]; val b = dl[c][(dlPos - i - 1 + sz * 2) % sz]
                val r = a + (b - a) * fr
                dl[c][dlPos] = x.toFloat()
                x * 0.12 + r * depth * (0.18 + 0.82 * (1 - ph01))
            }
            FX_NOISE -> x * (1 - 0.3 * ph01) + (rnd.nextGaussian() * 0.09) * ph01
            FX_MUTE -> 0.0
            FX_VINYL -> {
                vinLp[c] += 0.22 * (x - vinLp[c])
                var y = vinLp[c] * 0.95 + rnd.nextGaussian() * 0.004
                if (rnd.nextInt(rate / 25) == 0) y += (rnd.nextDouble() - 0.5) * 0.5
                y
            }
            else -> x
        }
    }

    /** Utemre igazitott visszhang; a visszaadott ertek csak a visszhang (a tiszta jel nelkul). */
    private fun echo(c: Int, input: Double, p: Double): Double {
        // PC: kesleltetes = periodus (0,02..3,8 mp), visszacsatolas 0,12 + 0,7*d, effekt 0,78*d
        val d = fxDepth.toDouble()
        val n = (p.coerceIn(0.02, 3.8) * rate).toInt().coerceIn(1, dl[c].size - 1)
        val r = dl[c][(dlPos - n + dl[c].size) % dl[c].size].toDouble()
        dl[c][dlPos] = (input + r * (0.12 + 0.7 * d)).toFloat()
        return r * 0.78 * d
    }

    /** Lagy kapu: az ido elso feleben nyitva, 3 ms-os el. */
    private fun gate(frac: Double): Double {
        val e = 0.03
        return when {
            frac < e -> frac / e
            frac < 0.5 -> 1.0
            frac < 0.5 + e -> 1 - (frac - 0.5) / e
            else -> 0.0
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
        // effekt: uj effektnel tiszta lappal indulunk; kikapcsolaskor 10 ms alatt usztatunk vissza
        val want = fxType
        if (want != 0 && want != fxCur) {
            if (want == FX_ECHO || want == FX_FLANGER || want == FX_BACKSPIN) ensureDelay()
            resetFx(); fxCur = want; fxGenSeen = fxGen
        } else if (want != 0 && fxGen != fxGenSeen) {
            // ugyanaz az effekt uj hosszal / ujraigazitott fazissal: csak a fazis all at, a pufferek maradnak
            fxGenSeen = fxGen
            fxT = (fxOffset * rate).toLong().coerceAtLeast(0)
        }
        // az Echo elengedes utan lecsengeti a visszhangot (2,5 mp)
        if (want == 0 && fxCur == FX_ECHO && echoTail == 0L) echoTail = (rate * 2.5).toLong()
        val period = fxPeriod.toDouble().coerceAtLeast(0.02)
        val depth = fxDepth.toDouble().coerceIn(0.0, 1.0)
        if (fxCur == FX_LOFI && lfDepth != fxDepth) {
            // a Lo-Fi szuro a DEPTH szerint: 20000 * (1400/20000)^d Hz, Q = 0.7 + 1.6 d
            lfDepth = fxDepth
            val f0 = 20000.0 * (1400.0 / 20000.0).pow(depth)
            val w = 2 * PI * (f0 / rate).coerceAtMost(0.45)
            val al = sin(w) / (2 * (0.7 + 1.6 * depth))
            val cw = cos(w)
            val a0 = 1 + al
            lfB0 = (1 - cw) / 2 / a0; lfB1 = (1 - cw) / a0; lfB2 = lfB0
            lfA1 = -2 * cw / a0; lfA2 = (1 - al) / a0
        }
        if (histFrames != rate * 12 || hist.size != rate * 12 * 2) {
            histFrames = rate * 12; hist = FloatArray(histFrames * 2); histPos = 0; histFill = 0
        }
        val revRate = reverseRate.toDouble()
        if (revRate > 0 && revRead < 0) {
            revRead = (histPos - 1 + histFrames) % histFrames.toDouble(); revMix = 0.0; revLeft = histFill.toDouble()
        }
        val mixStep = 1.0 / (rate * 0.01)
        var sumL = 0.0; var sumR = 0.0; var sLo = 0.0; var sMid = 0.0; var sHi = 0.0
        for (f in 0 until frames) {
            // erosites simitasa a pufferen belul (nincs pattogas)
            val g = start + (target - start) * (f + 1) / frames
            var mono = 0.0
            // a keret mindket csatornaja elore (EQ utan) - a PAN-nak egyszerre kell a bal es a jobb
            for (c in 0 until channels) {
                var v = input.short / 32768.0
                if (eqOn) v = high[c].process(mid[c].process(low[c].process(v)))
                frameIn[c] = v
            }
            lastL = frameIn[0]; lastR = if (channels > 1) frameIn[1] else frameIn[0]
            for (c in 0 until channels) {
                var x = frameIn[c]
                if (fxCur == FX_ECHO) {
                    x += echo(c, if (want == FX_ECHO) x else 0.0, period)
                } else if (fxCur != 0) {
                    val wet = fx(fxCur, c, x, fxT.toDouble() / rate, period)
                    // a kapuknal es a Lo-Fi-nal a DEPTH a tiszta es az effektes hang aranya (PC: low = 1 - d);
                    // a tobbi effekt a PC-s kepletek szerint maga kezeli
                    val amt = if (fxCur in SELF_DEPTH) fxMix else fxMix * depth
                    x = x + (wet - x) * amt
                }
                // felvetel (csak elore jatszaskor), illetve visszafele olvasas a felvetelbol
                if (revRate <= 0 && revRead < 0) {
                    hist[histPos * 2 + c] = x.toFloat()
                    if (channels == 1) hist[histPos * 2 + 1] = x.toFloat()
                } else {
                    val i0 = revRead.toInt()
                    val fr = revRead - i0
                    val i1 = (i0 - 1 + histFrames) % histFrames
                    val back = if (revLeft > 0) hist[i0 * 2 + c] * (1 - fr) + hist[i1 * 2 + c] * fr else 0.0
                    x = x * (1 - revMix) + back * revMix
                }
                x *= g
                // lagy limiter 0,9 felett
                if (abs(x) > 0.9) x = 0.9 * (if (x > 0) 1 else -1) + 0.1 * tanh((abs(x) - 0.9) / 0.1) * (if (x > 0) 1 else -1)
                val s = (x * 32767).coerceIn(-32768.0, 32767.0)
                out.putShort(s.toInt().toShort())
                if (c == 0) sumL += x * x else sumR += x * x
                mono += x
            }
            if (revRate <= 0 && revRead < 0) {
                histPos = (histPos + 1) % histFrames
                if (histFill < histFrames) histFill++
            } else if (revRate > 0) {
                // 5 ms-os bevezetes, aztan a felvetel visszafele, a kert sebesseggel
                revMix = (revMix + 1.0 / (rate * 0.005)).coerceAtMost(1.0)
                revRead -= revRate
                revLeft -= revRate
                if (revRead < 0) revRead += histFrames
            } else {
                // elengedve: 5 ms alatt vissza az elore szolo hangra, a felvetel ujraindul
                revMix -= 1.0 / (rate * 0.005)
                if (revMix <= 0.0) { revMix = 0.0; revRead = -1.0; histFill = 0 }
            }
            if (fxCur != 0) {
                fxMix = if (want != 0) (fxMix + mixStep).coerceAtMost(1.0) else (fxMix - mixStep).coerceAtLeast(0.0)
                fxT++; holdN++
                if (dl[0].size > 1) dlPos = (dlPos + 1) % dl[0].size
                if (fxCur == FX_ECHO) {
                    if (want == FX_ECHO) echoTail = 0L
                    else if (--echoTail <= 0L) { fxCur = 0; echoTail = 0L }
                } else if (want == 0 && fxMix <= 0.0) fxCur = 0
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

    /** Freeverb-fele fesus szuro. */
    private class Comb(size: Int) {
        private val buf = DoubleArray(size); private var i = 0; private var store = 0.0
        fun clear() { buf.fill(0.0); store = 0.0 }
        fun process(x: Double): Double {
            val o = buf[i]
            store = o * 0.8 + store * 0.2
            buf[i] = x + store * 0.84
            i = (i + 1) % buf.size
            return o
        }
    }

    private class Allpass(size: Int) {
        private val buf = DoubleArray(size); private var i = 0
        fun clear() { buf.fill(0.0) }
        fun process(x: Double): Double {
            val b = buf[i]
            buf[i] = x + b * 0.5
            i = (i + 1) % buf.size
            return b - x
        }
    }

    override fun onFlush() {
        // ugras utan a regi felvetel mar nem a lemez "mogotti" resze
        histFill = 0; histPos = 0; revRead = -1.0; revMix = 0.0; revLeft = 0.0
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
        const val FX_CHOPPA = 1; const val FX_CUT = 2; const val FX_PAN = 3; const val FX_PUMPER = 4
        const val FX_ECHO = 5; const val FX_REVERB = 6; const val FX_FILTER = 7; const val FX_FLANGER = 8
        const val FX_LOFI = 9; const val FX_PHASER = 10; const val FX_NOISE = 11; const val FX_BACKSPIN = 12
        const val FX_MUTE = 13; const val FX_VINYL = 14
        /** A PC-s sorrend es feliratok. */
        val FX_LIST = listOf(
            FX_CHOPPA to "CHOPPA", FX_CUT to "CUT", FX_PAN to "PAN", FX_PUMPER to "PUMPER",
            FX_ECHO to "ECHO", FX_REVERB to "REVERB", FX_FILTER to "FILTER", FX_FLANGER to "FLANGER",
            FX_LOFI to "LO-FI", FX_PHASER to "PHASER", FX_BACKSPIN to "BACKSPIN", FX_VINYL to "BAKELIT"
        )
        fun dbToLin(db: Float) = 10f.pow(db / 20f)
        private val CHOPPA = doubleArrayOf(1.0, 0.0, 1.0, 0.0, 1.0, 1.0, 0.0, 1.0)
        private val SELF_DEPTH = setOf(FX_PAN, FX_ECHO, FX_REVERB, FX_FILTER, FX_FLANGER, FX_BACKSPIN)
        private fun smooth(v: Double): Double { val x = v.coerceIn(0.0, 1.0); return x * x * (3 - 2 * x) }
        @Suppress("unused") fun maxOf3(a: Float, b: Float, c: Float) = max(a, max(b, c))
    }
}

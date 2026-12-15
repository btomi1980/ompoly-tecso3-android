package hu.ompolytecso.android.dj

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.abs

/**
 * Egy deck lejatszoja a dekodolt PCM-bol (a PC-s Web Audio mintajara, a Google OboeDJ elvevel):
 * a lejatszofej mintara pontosan mozog, igy a hurok, a SLICER, a visszajatszas, a fekezes
 * es a backspin ugras es puffer-urites nelkul, szakadasmentesen szol.
 *
 * Sebesseg: [rateMul] = 1 normal, 0..1 fekezes, negativ visszafele (a hangmagassag vele mozog,
 * mint a bakeliten). A tempo / KEY a [playbackParameters]-szel: ha a hangmagassag a tempoval
 * egyutt mozog, egyszeru atmintavetelezes; ha tartani kell (KEY), a Sonic idonyujto.
 *
 * A metodusok nevei a korabbi ExoPlayer-hasznalatot kovetik, hogy a motor tobbi resze valtozatlan maradjon.
 */
@OptIn(UnstableApi::class)
class DeckPlayer(val proc: DeckProcessor) {
    private val main = Handler(Looper.getMainLooper())

    // ---- a lemez
    @Volatile private var pcm: ShortBuffer? = null
    @Volatile private var frames = 0
    /** A lejatszofej, keretben (a hangkimeneti szal irja). */
    @Volatile private var head = 0.0
    @Volatile private var pendingSeek = -1.0

    // ---- allapot
    @Volatile var playWhenReady = false
        set(v) { field = v; notifyPlaying() }
    @Volatile var volume = 1f
    @Volatile var rateMul = 1f
    @Volatile var playbackParameters = PlaybackParameters.DEFAULT
    @Volatile private var loopStart = -1.0
    @Volatile private var loopEnd = -1.0

    var onPlayingChanged: (Boolean) -> Unit = {}
    var onEnded: () -> Unit = {}
    private var lastNotified = false

    val isLoaded: Boolean get() = pcm != null
    val duration: Long get() = frames * 1000L / PcmCache.RATE
    val currentPosition: Long
        get() {
            val p = if (pendingSeek >= 0) pendingSeek else head
            return (p * 1000.0 / PcmCache.RATE).toLong()
        }
    val isPlaying: Boolean get() = playWhenReady && pcm != null
    /** A lejatszofej helye tort ms-ban (az utemracs-szamitasokhoz; nincs kerekites). */
    val positionExact: Double
        get() {
            val p = if (pendingSeek >= 0) pendingSeek else head
            return p * 1000.0 / PcmCache.RATE
        }
    fun seekToExact(ms: Double) {
        pendingSeek = (ms.coerceAtLeast(0.0) * PcmCache.RATE / 1000.0).coerceAtMost(frames.toDouble())
    }

    // ------------------------------------------------------------ szkreccs (a PC-s scratch-worklet.js atirata)
    /** Szkreccs-karakter: "feszes", "ringo" vagy "furge" (a PC harom tanyermodellje). */
    @Volatile var scratchMode = "feszes"
    /** A lemez latszo sebessege szkreccs kozben es utana (1 = normal), a forgo kephez. */
    @Volatile var scratchRateNow = 0f
    @Volatile var scratchEngineOn = false
        private set
    private val handQ = java.util.concurrent.ConcurrentLinkedQueue<DoubleArray>()
    @Volatile private var scratchCmd = 0     // 1 = megfog, 2 = elenged

    /** A kez rafogott a lemezre (ott veszi at, ahol a tu tart). */
    fun scratchStart() { scratchCmd = 1 }
    /** A kez elengedte: a slipmat visszaporgeti a tanyer sebessegere. */
    fun scratchEnd() { scratchCmd = 2 }
    /** A kez elmozdulasa: [deltaSec] a lemezen (masodperc hanganyag), [dt] eltelt ido (mp). */
    fun hand(deltaSec: Double, dt: Double) { handQ.add(doubleArrayOf(deltaSec, dt)) }

    fun load(file: File) {
        val buf = PcmCache.map(file)
        pcm = buf
        frames = buf.limit() / 2
        head = 0.0
        pendingSeek = -1.0
        clearLoop()
        resetDsp = true
    }

    fun seekTo(ms: Long) {
        pendingSeek = (ms.coerceAtLeast(0L) * PcmCache.RATE / 1000.0).coerceAtMost(frames.toDouble())
    }

    fun play() { playWhenReady = true }
    fun pause() { playWhenReady = false }
    fun stop() { playWhenReady = false }
    fun prepare() {}
    fun clearMediaItems() { pcm = null; frames = 0; head = 0.0; clearLoop() }
    fun release() { clearMediaItems() }

    /** Mintara pontos hurok (ms-ban, a szam idejeben). */
    fun setLoop(startMs: Double, endMs: Double) {
        val ls = startMs * PcmCache.RATE / 1000.0
        val le = endMs * PcmCache.RATE / 1000.0
        // a varrat attunese (PC: slicerFadeDuration): min(14 ms, max(1 ms, 4%), 10%) a hurokhosszbol
        val periodS = (le - ls) / PcmCache.RATE
        seamFrames = (minOf(0.014, maxOf(0.001, periodS * 0.04), periodS * 0.1) * PcmCache.RATE)
        loopStart = ls
        loopEnd = le
    }
    @Volatile private var seamFrames = 0.0

    fun clearLoop() { loopStart = -1.0; loopEnd = -1.0 }

    private fun notifyPlaying() {
        val now = isPlaying
        if (now != lastNotified) {
            lastNotified = now
            main.post { onPlayingChanged(now) }
        }
    }

    // ------------------------------------------------------------ hangkimeneti szal

    @Volatile private var resetDsp = true
    private val sonic = SonicAudioProcessor()
    private var sonicSpeed = 1f
    private var sonicPitch = 1f
    private var sonicOn = false
    private val fmt = AudioProcessor.AudioFormat(PcmCache.RATE, 2, C.ENCODING_PCM_16BIT)
    private var procReady = false
    private var srcBuf = ShortArray(0)
    private var sonicIn: ByteBuffer = ByteBuffer.allocateDirect(0)
    private var procIn: ByteBuffer = ByteBuffer.allocateDirect(0)
    private val fifo = ShortArray(PcmCache.RATE * 2)   // Sonic-kimenet tarolo (max ~0,5 mp)
    private var fifoLen = 0
    private var curVol = 1f

    /** Egy minta a fej adott pontjan (linearis interpolacio), a hurok szelen 3 ms-os attunessel. */
    private fun sample(buf: ShortBuffer, pos: Double, c: Int): Float {
        // hurok-varrat: a hurok vegenek utolso par ms-aban attununk a hurok ELEJE elotti anyagba,
        // igy az ugras pillanataban a hang folytonos (nincs kattanas) - mint a PC-n
        val ls = loopStart; val le = loopEnd; val sf = seamFrames
        if (le > ls && ls >= 0 && sf > 0 && pos >= le - sf && pos < le) {
            val back = pos - (le - ls)
            if (back >= 0) {
                val w = ((pos - (le - sf)) / sf).toFloat()
                return raw(buf, pos, c) * (1f - w) + raw(buf, back, c) * w
            }
        }
        return raw(buf, pos, c)
    }

    private fun raw(buf: ShortBuffer, pos: Double, c: Int): Float {
        if (pos < 0 || pos >= frames - 1) return 0f
        val i = pos.toInt()
        val f = (pos - i).toFloat()
        val a = buf.get(i * 2 + c).toFloat()
        val b = buf.get(i * 2 + 2 + c).toFloat()
        return a + (b - a) * f
    }

    /** A fej leptetese a hurok es a szam vege figyelesevel. Vissza: false, ha a szam vegere ert. */
    private fun advance(step: Double): Boolean {
        var h = head + step
        val ls = loopStart; val le = loopEnd
        if (le > ls && ls >= 0) {
            val len = le - ls
            if (step > 0 && h >= le) h -= len * kotlin.math.floor((h - ls) / len)
            if (step < 0 && h < ls && head >= ls) h += len
        }
        if (h < 0) { head = 0.0; return true }
        head = h
        return h < frames - 1
    }

    /**
     * A deck kovetkezo [n] kerete (sztereo, 16 bit) az [out] tombbe, a deck hangfeldolgozojan
     * (EQ, FX, Auto Gain) at. Csendes decknel is lefut, hogy az effektek (pl. Echo) lecsengjenek.
     */
    fun render(out: ShortArray, n: Int) {
        if (!procReady) { proc.configure(fmt); proc.flush(); procReady = true }
        if (resetDsp) { resetDsp = false; fifoLen = 0; sonic.flush(); proc.flush() }
        val ps = pendingSeek
        if (ps >= 0) { head = ps; pendingSeek = -1.0; fifoLen = 0; if (sonicOn) sonic.flush() }

        val buf = pcm
        var ended = false
        if (srcBuf.size < n * 2) srcBuf = ShortArray(n * 2)
        val cmd = scratchCmd
        if (cmd != 0) {
            scratchCmd = 0
            if (cmd == 1 && buf != null) scratchBegin() else if (cmd == 2) { scratching = false; handRate = 0.0; tailLeft = tailFrames() }
        }
        if (scratchEngineOn && buf != null) {
            ended = renderScratch(buf, n)
        } else if (buf == null || !playWhenReady) {
            java.util.Arrays.fill(srcBuf, 0, n * 2, 0)
        } else {
            val pp = playbackParameters
            val mul = rateMul
            // KEY: a hangmagassag nem a tempoval mozog -> Sonic; egyebkent sima atmintavetelezes
            val needSonic = mul == 1f && abs(pp.pitch - pp.speed) > 0.0005f
            if (needSonic) {
                ended = renderSonic(buf, n, pp)
            } else {
                if (sonicOn) { sonicOn = false; fifoLen = 0 }
                val step = pp.speed.toDouble() * mul
                for (i in 0 until n) {
                    srcBuf[i * 2] = sample(buf, head, 0).toInt().toShort()
                    srcBuf[i * 2 + 1] = sample(buf, head, 1).toInt().toShort()
                    if (!advance(step)) { ended = true; java.util.Arrays.fill(srcBuf, (i + 1) * 2, n * 2, 0); break }
                }
            }
        }
        // a deck hangfeldolgozoja (EQ, FX, erosites)
        if (procIn.capacity() < n * 4) procIn = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.LITTLE_ENDIAN)
        val bb = procIn
        bb.clear()
        bb.asShortBuffer().put(srcBuf, 0, n * 2)
        bb.limit(n * 4)
        proc.queueInput(bb)
        val o = proc.output.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val got = minOf(o.remaining(), n * 2)
        o.get(out, 0, got)
        if (got < n * 2) java.util.Arrays.fill(out, got, n * 2, 0)
        // hangero (fader x crossfader x MASTER), a blokkon belul simitva
        val target = volume
        val start = curVol
        for (i in 0 until n) {
            val g = start + (target - start) * (i + 1) / n
            out[i * 2] = (out[i * 2] * g).toInt().toShort()
            out[i * 2 + 1] = (out[i * 2 + 1] * g).toInt().toShort()
        }
        curVol = target
        if (ended) {
            playWhenReady = false
            main.post { onEnded() }
        }
    }

    // ---- a tanyer es a lemez fizikai modellje (PC: MODES)
    private class Mode(val grip: Double, val slip: Double, val motor: Double, val brake: Double,
                       val wowDepth: Double, val wowHz: Double, val flutterDepth: Double, val flutterHz: Double, val tailMs: Int)
    private val modes = mapOf(
        "feszes" to Mode(0.0020, 0.070, 0.110, 0.130, 0.0006, 0.75, 0.0003, 7.3, 140),
        "ringo" to Mode(0.0120, 0.300, 0.650, 0.700, 0.0042, 0.62, 0.0016, 5.9, 900),
        "furge" to Mode(0.0035, 0.045, 0.055, 0.065, 0.0002, 0.9, 0.0001, 8.1, 90)
    )
    private fun coef(tau: Double) = if (tau > 0) 1 - kotlin.math.exp(-1 / (tau * PcmCache.RATE)) else 1.0
    private var scratching = false
    private var recordRate = 0.0
    private var platterRate = 0.0
    private var handTarget = 0.0
    private var handPosition = 0.0
    private var handSnap = 0.0
    private var handRate = 0.0
    private var wowPh = 0.0
    private var flutterPh = 0.0
    private var tailLeft = 0
    private val dcIn = DoubleArray(2)
    private val dcOut = DoubleArray(2)
    private val aa = DoubleArray(2)
    private val dcPole = 1 - (2 * Math.PI * 14.0) / PcmCache.RATE
    private val snapCoef = coef(0.035)
    private val posGain = 1.0 / (0.15 * PcmCache.RATE)

    private fun tailFrames() = (modes[scratchMode] ?: modes.getValue("feszes")).tailMs * PcmCache.RATE / 1000

    private fun scratchBegin() {
        val running = playWhenReady
        val now = if (running) playbackParameters.speed.toDouble() * rateMul else 0.0
        if (!scratchEngineOn) { recordRate = now; platterRate = now; dcIn.fill(0.0); dcOut.fill(0.0); aa.fill(0.0) }
        scratching = true
        handTarget = head; handPosition = head; handSnap = 0.0; handRate = recordRate
        handQ.clear()
        scratchEngineOn = true
    }

    /** Hermite-interpolacio (a PC sampleLevel-je), a szam hataran csenddel. */
    private fun hermite(buf: ShortBuffer, pos: Double, c: Int): Double {
        val i = kotlin.math.floor(pos).toInt()
        if (i < 1 || i + 2 >= frames) return 0.0
        val f = pos - i
        val p0 = buf.get((i - 1) * 2 + c).toDouble(); val p1 = buf.get(i * 2 + c).toDouble()
        val p2 = buf.get((i + 1) * 2 + c).toDouble(); val p3 = buf.get((i + 2) * 2 + c).toDouble()
        val c1 = 0.5 * (p2 - p0)
        val c2 = p0 - 2.5 * p1 + 2 * p2 - 0.5 * p3
        val c3 = 0.5 * (p3 - p0) + 1.5 * (p1 - p2)
        return ((c3 * f + c2) * f + c1) * f + p1
    }

    private fun renderScratch(buf: ShortBuffer, n: Int): Boolean {
        val m = modes[scratchMode] ?: modes.getValue("feszes")
        val grip = coef(m.grip); val slip = coef(m.slip); val motor = coef(m.motor); val brake = coef(m.brake)
        val wowInc = 2 * Math.PI * m.wowHz / PcmCache.RATE
        val flutInc = 2 * Math.PI * m.flutterHz / PcmCache.RATE
        // a kez esemenyei (ugyanazokbol a deltakbol, mint a lemez kepe)
        while (true) {
            val e = handQ.poll() ?: break
            val delta = e[0]; val dt = e[1]
            if (dt <= 0) continue
            val raw = (delta / dt).coerceIn(-8.0, 8.0)
            val alpha = 1 - kotlin.math.exp(-dt / 0.022)
            handRate += (raw - handRate) * alpha
            handTarget = (handTarget + delta * PcmCache.RATE).coerceIn(0.0, (frames - 1).toDouble())
            handSnap += handTarget - handPosition - handSnap
        }
        val running = playWhenReady
        val motorBase = playbackParameters.speed.toDouble()
        var ended = false
        for (i in 0 until n) {
            wowPh += wowInc; if (wowPh > 2 * Math.PI) wowPh -= 2 * Math.PI
            flutterPh += flutInc; if (flutterPh > 2 * Math.PI) flutterPh -= 2 * Math.PI
            val wobble = 1 + m.wowDepth * kotlin.math.sin(wowPh) + m.flutterDepth * kotlin.math.sin(flutterPh)
            val target = if (running) motorBase * wobble else 0.0
            platterRate += (target - platterRate) * (if (running) motor else brake)
            if (scratching) {
                val pull = handSnap * snapCoef
                handSnap -= pull
                handPosition = (handPosition + handRate + pull).coerceIn(0.0, (frames - 1).toDouble())
                val corr = ((handPosition - head) * posGain).coerceIn(-4.0, 4.0)
                recordRate += (handRate + corr - recordRate) * grip
            } else {
                recordRate += (platterRate - recordRate) * slip
            }
            recordRate = recordRate.coerceIn(-8.0, 8.0)
            val step = recordRate
            // gyors forgatasnal alulatereszto (a PC mipmap-jenek egyszerusitett megfeleloje)
            val a = if (kotlin.math.abs(step) > 1) 1.0 / kotlin.math.abs(step) else 1.0
            for (c in 0 until 2) {
                val v = hermite(buf, head, c)
                aa[c] += (v - aa[c]) * a
                val filtered = aa[c] - dcIn[c] + dcPole * dcOut[c]
                dcIn[c] = aa[c]; dcOut[c] = filtered
                srcBuf[i * 2 + c] = filtered.coerceIn(-32768.0, 32767.0).toInt().toShort()
            }
            head += step
            if (head < 0) { head = 0.0; recordRate = 0.0 }
            if (head >= frames - 2) { head = (frames - 2).toDouble(); ended = !scratching; recordRate = 0.0 }
        }
        scratchRateNow = recordRate.toFloat()
        // elengedes utan, ha a lemez mar a tanyer sebessegen jar (vagy all), visszaadjuk a normal motornak
        if (!scratching) {
            tailLeft -= n
            val settled = kotlin.math.abs(recordRate - (if (running) motorBase else 0.0)) < 0.004
            if (tailLeft <= 0 && settled) {
                scratchEngineOn = false
                scratchRateNow = 0f
            }
        }
        return ended
    }

    private fun renderSonic(buf: ShortBuffer, n: Int, pp: PlaybackParameters): Boolean {
        if (!sonicOn || pp.speed != sonicSpeed || pp.pitch != sonicPitch) {
            sonic.setSpeed(pp.speed); sonic.setPitch(pp.pitch)
            sonicSpeed = pp.speed; sonicPitch = pp.pitch
            sonic.configure(fmt); sonic.flush()
            sonicOn = true
        }
        var ended = false
        var guard = 0
        while (fifoLen < n * 2 && guard++ < 64) {
            // forras 1x-es sebesseggel, a hurok figyelesevel; a Sonic nyujtja / tolja el
            val chunk = 512
            if (sonicIn.capacity() < chunk * 4) sonicIn = ByteBuffer.allocateDirect(chunk * 4).order(ByteOrder.LITTLE_ENDIAN)
            sonicIn.clear()
            for (i in 0 until chunk) {
                sonicIn.putShort(sample(buf, head, 0).toInt().toShort())
                sonicIn.putShort(sample(buf, head, 1).toInt().toShort())
                if (!advance(1.0)) { ended = true; break }
            }
            sonicIn.flip()
            sonic.queueInput(sonicIn)
            val so = sonic.output.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val take = minOf(so.remaining(), fifo.size - fifoLen)
            so.get(fifo, fifoLen, take)
            fifoLen += take
            if (ended) break
        }
        val use = minOf(fifoLen, n * 2)
        System.arraycopy(fifo, 0, srcBuf, 0, use)
        if (use < n * 2) java.util.Arrays.fill(srcBuf, use, n * 2, 0)
        System.arraycopy(fifo, use, fifo, 0, fifoLen - use)
        fifoLen -= use
        return ended && fifoLen == 0
    }
}

/**
 * A ket deck kozos, alacsony kesleltetesu hangkimenete: egy AudioTrack, sajat szalon keverve.
 * A kimeneti puffer ~45 ms-rol indul; ha a hangkimenet kimaradast jelez (lassabb telefon,
 * terheles), magatol novekszik, legfeljebb ~190 ms-ig, igy nincs recsegés es nem kell beallitas.
 */
object DjMixer {
    private const val BLOCK = 256
    @Volatile private var running = false
    private var thread: Thread? = null
    private val decks = mutableListOf<DeckPlayer>()

    fun attach(p: DeckPlayer) { synchronized(decks) { decks += p } }

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "DjMixer").apply { start() }
    }

    fun stop() { running = false; thread?.join(500); thread = null }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val minBytes = AudioTrack.getMinBufferSize(PcmCache.RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(PcmCache.RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(minBytes * 2, 8192 * 4))
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        var bufFrames = 2048
        runCatching { track.setBufferSizeInFrames(bufFrames) }
        var underruns = runCatching { track.underrunCount }.getOrDefault(0)
        var blocks = 0
        track.play()
        val mix = IntArray(BLOCK * 2)
        val one = ShortArray(BLOCK * 2)
        val out = ShortArray(BLOCK * 2)
        try {
            while (running) {
                java.util.Arrays.fill(mix, 0)
                val list = synchronized(decks) { decks.toList() }
                for (d in list) {
                    d.render(one, BLOCK)
                    for (i in 0 until BLOCK * 2) mix[i] += one[i]
                }
                for (i in 0 until BLOCK * 2) out[i] = mix[i].coerceIn(-32768, 32767).toShort()
                track.write(out, 0, BLOCK * 2)
                // kb. masodpercenkent: ha kimaradas volt, nagyobb puffer (lassabb telefonon se recsegjen)
                if (++blocks >= 172) {
                    blocks = 0
                    val u = runCatching { track.underrunCount }.getOrDefault(underruns)
                    if (u > underruns && bufFrames < 8192) {
                        bufFrames = minOf(8192, bufFrames + 1024)
                        runCatching { track.setBufferSizeInFrames(bufFrames) }
                    }
                    underruns = u
                }
            }
        } finally {
            runCatching { track.stop() }; track.release()
        }
    }
}

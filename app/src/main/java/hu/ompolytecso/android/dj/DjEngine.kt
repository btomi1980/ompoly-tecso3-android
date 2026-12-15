package hu.ompolytecso.android.dj

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import hu.ompolytecso.android.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

// ============================================================ szam a sorban

sealed class DjSource {
    data class YouTube(val url: String) : DjSource()
    data class Local(val uri: Uri) : DjSource()
}

enum class DjState { PREPARING, READY, ERROR }

class DjTrack(
    val id: String,
    val title: String,
    artist: String,
    thumbnail: String?,
    val source: DjSource
) {
    /** Borito: YouTube-nal a video kepe, helyi fajlnal a beagyazott (ID3) kep, ha van. */
    var thumbnail by mutableStateOf(thumbnail)
    var artist by mutableStateOf(artist)
    var state by mutableStateOf(DjState.PREPARING)
    var progress by mutableFloatStateOf(0f)
    var stage by mutableStateOf("Várakozik")
    var error by mutableStateOf<String?>(null)
    var analysis by mutableStateOf<TrackAnalysis?>(null)
    var localUri: Uri? = null
    /** A dekodolt hang (PCM) a gyorsitotarban; ebbol jatszik a deck. */
    var pcmFile: java.io.File? = null

    val cacheKey: String
        get() = when (source) {
            is DjSource.YouTube -> "yt:" + source.url
            is DjSource.Local -> "uri:" + source.uri
        }
}

// ============================================================ deck

@OptIn(UnstableApi::class)
class Deck(val name: Char, ctx: Context) {
    /** A lemez kepi szoge (csak a feluletnek), hogy kepernyovaltaskor ne nullazodjon. */
    var uiAngle = 0f
    /** Folyamatban levo lemez-repules (felulet): feltetel a sorbol, illetve levetel a resbe. */
    var arrive by mutableStateOf<VinylArrive?>(null)
    var depart by mutableStateOf<VinylDepart?>(null)
    /** Amig a levett lemez meg nem fordult az elere (illetve nem ert a reshez), uj lemez nem kerulhet fel. */
    var holdLoad by mutableStateOf(false)
    var holdSince = 0L
    /** A tartas alatt kezzel kert lemez: a tartas vegen kerul fel. */
    var pendingLoad: DjTrack? = null
    /** Felulet: a nyitott pad-ful (SLICER, JUMP, LOOP, CUE-HOT, FX) es a hossz-valasztok. */
    var padTab by mutableStateOf<String?>(null)
    var padSliceLen by mutableFloatStateOf(1f)
    var padFxLen by mutableFloatStateOf(1f)
    val proc = DeckProcessor()

    /** A deck sajat, PCM-bol jatszo lejatszoja (mintara pontos hurok, SLICER, visszajatszas). */
    val player = DeckPlayer(proc).also { DjMixer.attach(it) }

    var track by mutableStateOf<DjTrack?>(null)
    var playing by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    /** Tempo-allitas szazalekban (pl. +2,5). */
    var tempo by mutableFloatStateOf(0f)
    /** Hangnem-eltolas felhangokban (KEY SYNC). */
    var keyShift by mutableIntStateOf(0)
    var fader by mutableFloatStateOf(1f)
    var eqLow by mutableFloatStateOf(0f)
    var eqMid by mutableFloatStateOf(0f)
    var eqHigh by mutableFloatStateOf(0f)
    /** A kar a lemezen van (lejatszas elott raereszkedik). */
    var armOn by mutableStateOf(false)
    /** Melyik eXpert-lemez van a tanyeron (a lemezlista indexe). */
    var record by mutableIntStateOf(0)
    // hurok es hot cue-k (a szam idejeben, ms)
    var loopStart by mutableLongStateOf(-1L)
    var loopEnd by mutableLongStateOf(-1L)
    var loopBeats by mutableIntStateOf(0)
    val hotCues = androidx.compose.runtime.mutableStateListOf<Long?>(null, null, null, null)
    /** Az eppen nyomott effekt (DeckProcessor.FX_*), 0 = nincs. */
    var fxActive by mutableIntStateOf(0)
    /** Fekezett megallas folyamatban (a PC-s sarga ❚❚). */
    var braking by mutableStateOf(false)
    /** A kar uton van vissza a helyere (a PC-s piros ■). */
    var armReturning by mutableStateOf(false)
    /** A ▶ nyomva tartasa lejatszas kozben: visszafele szol. */
    var reverse by mutableStateOf(false)
    /** KEY (keylock) decken kent: tempovaltasnal a hangmagassag marad. Alapja a beallitas. */
    var keylock by mutableStateOf(Settings.current.djKeylock)
    /** A lemez forgasanak szorzoja (fekezeskor 1 -> 0, visszafele -1). */
    var spinFactor by mutableFloatStateOf(1f)
    var transportJob: kotlinx.coroutines.Job? = null
    /** Backspin kozben a lemez visszafele porog. */
    var backspin by mutableStateOf(false)
    var spinJob: kotlinx.coroutines.Job? = null
    /** SLICER: a nyomott szelet (0..7), -1 = nincs; es honnan / mikor indult a nyomas. */
    var slicerSlot by mutableIntStateOf(-1)
    var slicerFrom: Pair<Long, Long>? = null
    /** Visszaterites ide (szam-ido, valos ido) a backspin vegen. */
    var spinFrom: Pair<Long, Long>? = null

    /** Hurok be: a lejatszo pontosan a hurok vegen ugrik vissza (sajat uzenettel, nem figyelessel). */
    fun setLoop(start: Double, end: Double, beats: Int) {
        clearLoop()
        loopStart = start.toLong(); loopEnd = end.toLong(); loopBeats = beats
        // a hurok a lejatszofejben, mintara pontosan (tort ms, nincs kerekites; a varraton rovid attunes)
        player.setLoop(start, end)
        val p = player.positionExact
        if (p < start || p >= end) player.seekToExact(start)
    }

    fun clearLoop() {
        player.clearLoop()
        loopStart = -1L; loopEnd = -1L; loopBeats = 0
    }
    var lastSpeed = -1f
    private var lastPitch = -1f

    val speed: Float get() = 1f + tempo / 100f
    val bpmNow: Float? get() = track?.analysis?.bpm?.let { it * speed }

    /** Az aktualisan szolo hangnem (0..23), az eltolassal es – keylock nelkul – a tempo hatasaval. */
    val keyNow: Int?
        get() {
            val k = track?.analysis?.keyIndex ?: return null
            if (k < 0) return null
            val tempoSemis = if (keylock) 0 else (12 * log2(speed.toDouble())).roundToInt()
            val root = ((k % 12) + keyShift + tempoSemis + 120) % 12
            return root + (if (k >= 12) 12 else 0)
        }

    val endMs: Long get() = track?.analysis?.endMs?.takeIf { it > 0 } ?: durationMs

    init {
        player.onPlayingChanged = { playing = it }
        player.onEnded = { DjEngine.onDeckEnded(this@Deck) }
    }

    fun applyParams() {
        val keyFactor = 2.0.pow(keyShift / 12.0).toFloat()
        val pitch = if (keylock) keyFactor else speed * keyFactor
        // csak valodi valtozasnal allitjuk (huzas kozben nem araszt el kerest)
        if (abs(speed - lastSpeed) > 0.0005f || abs(pitch - lastPitch) > 0.0005f) {
            lastSpeed = speed; lastPitch = pitch
            player.playbackParameters = PlaybackParameters(speed, pitch)
        }
        proc.lowDb = eqLow; proc.midDb = eqMid; proc.highDb = eqHigh
        player.scratchMode = Settings.current.djScratchMode
    }

    /** Egy utem (negyed) hossza a szam idejeben. */
    val beatMs: Long get() = beatD.toLong()
    /** Egy utes pontos hossza (tort ms) - a hurok, a slicer, az FX es az atvezetes ezzel szamol. */
    val beatD: Double get() = 60_000.0 / (track?.analysis?.bpm?.takeIf { it > 0 } ?: 120f)
    /** Az utemracs kezdopontja: az elso utes helye (a PC-s elemzes beatOffset-je). */
    val gridMs: Double get() = track?.analysis?.beatOffsetMs ?: 0.0

    fun load(t: DjTrack, recordIndex: Int) {
        track = t
        record = recordIndex
        armOn = false
        clearLoop()
        proc.fxType = 0; fxActive = 0; slicerSlot = -1; slicerFrom = null
        for (i in hotCues.indices) hotCues[i] = null
        tempo = 0f; keyShift = 0
        eqLow = 0f; eqMid = 0f; eqHigh = 0f
        applyParams()
        // cim / eloado / borito a mediavezerlonek (ertesites, zarolt kepernyo)
        // az uj lemez all: csak play-re (vagy az automix atvezetesere) indul
        player.playWhenReady = false
        player.load(t.pcmFile!!)
        player.seekTo(t.analysis?.startMs ?: 0L)
        positionMs = t.analysis?.startMs ?: 0L
        durationMs = player.duration.takeIf { it > 0 } ?: (t.analysis?.durationMs ?: 0L)
    }

    fun eject() {
        val t = track
        val r = VinylAnchors.decks[name]
        if (t != null && r != null) {
            // fekvo nezetben a res a lejatszasi lista aljan van: a nyitott pad-panelek bezarulnak, hogy latsszon
            if (!VinylAnchors.slotVertical) { DjEngine.a.padTab = null; DjEngine.b.padTab = null }
            arrive = null; depart = VinylDepart(record, r, uiAngle)
            holdLoad = true; holdSince = System.currentTimeMillis()
        }
        armOn = false
        clearLoop()
        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()
        track = null
        playing = false
        positionMs = 0L
    }

    fun release() = player.release()
}

// ============================================================ motor

/**
 * Az Android eXpert miXer motorja: ket deck, sor, elokeszites (letoltes + elemzes),
 * automix (atvezetes, BPM-illesztes, visszakuszas, KEY SYNC, Auto Gain).
 */
@SuppressLint("StaticFieldLeak")
object DjEngine {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ticker: Job? = null
    private val prepQueue = Channel<DjTrack>(Channel.UNLIMITED)

    lateinit var a: Deck; private set
    lateinit var b: Deck; private set
    val decks get() = listOf(a, b)
    val queue = mutableStateListOf<DjTrack>()

    /** 0 = csak A, 1 = csak B. */
    var crossfader by mutableFloatStateOf(0f)
    var master by mutableFloatStateOf(0.85f)
    val automix: Boolean get() = Settings.current.djAutomix

    // atvezetes allapota
    private var transitionFrom: Deck? = null
    private var transitionStart = 0L
    private var transitionDur = 0L
    /** A folyamatban levo atvezetes kezi (A/B gombbal inditott). */
    private var transitionManual = false
    /** A kezi atvezetes celoldala (a crossfader A/B gombjainak LED-je). */
    var manualTarget by mutableStateOf<Deck?>(null)
    private var xfFrom = 0f
    private var xfTo = 0f
    // visszakuszas az eredeti tempora
    private var returnDeck: Deck? = null
    private var returnStart = 0L
    private var returnDur = 0L
    private var returnFrom = 0f

    var initialized = false; private set

    const val RECORD_COUNT = 23
    private const val ARM_DROP_MS = 380L

    fun init(ctx: Context) {
        if (initialized) return
        app = ctx.applicationContext
        a = Deck('A', app)
        b = Deck('B', app)
        initialized = true
        scope.launch { prepWorker() }
        scope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { DjCache.trim(app) } }
        ticker = scope.launch {
            while (isActive) {
                tick()
                delay(50)
            }
        }
    }

    // ------------------------------------------------------------ sor

    fun addYouTube(url: String, title: String, artist: String, thumb: String?) {
        enqueue(DjTrack("yt-${url.hashCode()}-${System.nanoTime()}", title, artist, thumb, DjSource.YouTube(url)))
    }

    fun addLocal(uri: Uri, title: String, artist: String = "") {
        val t = DjTrack("loc-${uri.hashCode()}-${System.nanoTime()}", title, artist, null, DjSource.Local(uri))
        enqueue(t)
        // a fajlba agyazott borito (az MP3-letoltesek is tartalmazzak) es eloado kiolvasasa
        scope.launch(Dispatchers.IO) {
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(app, uri)
                if (t.artist.isBlank()) r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let {
                    withContext(Dispatchers.Main) { t.artist = it }
                }
                val pic = r.embeddedPicture ?: return@launch
                val f = java.io.File(DjCache.dir(app), "cover_${uri.toString().hashCode()}.jpg")
                if (!f.exists()) f.writeBytes(pic)
                withContext(Dispatchers.Main) { t.thumbnail = android.net.Uri.fromFile(f).toString() }
            } catch (_: Exception) {
            } finally { runCatching { r.release() } }
        }
    }

    private fun enqueue(t: DjTrack) {
        queue.add(t)
        prepQueue.trySend(t)
    }

    fun remove(t: DjTrack) { queue.remove(t) }
    fun clearQueue() { queue.clear() }
    fun shuffle() {
        val s = queue.shuffled()
        queue.clear(); queue.addAll(s)
    }

    fun loadTo(deck: Deck, t: DjTrack) {
        if (t.state != DjState.READY || t.pcmFile == null) return
        if (deck.playing) return
        // a regi lemez meg uton van a res fele: a kert lemez utana kerul fel
        if (deck.holdLoad) { deck.pendingLoad = t; return }
        val from = VinylAnchors.covers[t.id]
        queue.remove(t)
        deck.load(t, pickRecord(deck))
        deck.arrive = from?.let { VinylArrive(deck.record, it, t.thumbnail) }
    }

    /** A levett lemez elere fordult: mehet fel a kovetkezo (ha kezzel kertek, az). */
    fun releaseHold(d: Deck) {
        if (!d.holdLoad) return
        d.holdLoad = false
        val p = d.pendingLoad
        d.pendingLoad = null
        if (p != null && queue.contains(p) && d.track == null) loadTo(d, p)
    }

    /** Lemez a tanyerra: a beallitott, vagy veletlen (de nem ugyanaz, mint a masik decken). */
    private fun pickRecord(d: Deck): Int {
        val fixed = Settings.current.djVinyl
        if (fixed >= 0) return fixed.coerceIn(0, RECORD_COUNT - 1)
        val other = if (d === a) b else a
        var r: Int
        do { r = (0 until RECORD_COUNT).random() } while (RECORD_COUNT > 1 && other.track != null && r == other.record)
        return r
    }

    private suspend fun prepWorker() {
        for (t in prepQueue) {
            if (!queue.contains(t)) continue
            try {
                DjPrep.prepare(app, t)
                t.state = DjState.READY
                t.stage = "Kész"
            } catch (e: Exception) {
                t.state = DjState.ERROR
                t.error = e.message ?: e.javaClass.simpleName
            }
        }
    }

    // ------------------------------------------------------------ vezerles

    fun play(d: Deck) {
        if (d.track == null) return
        DjService.ensureRunning(app)
        DjMixer.start()
        d.applyParams()
        if (d.armOn) {
            d.player.play()
        } else {
            // a kar gyorsan raereszkedik, a zene akkor indul, amikor a tu leert
            d.armOn = true
            scope.launch {
                delay(ARM_DROP_MS)
                if (d.armOn) d.player.play()
            }
        }
    }

    // ---- JUMP / LOOP / CUE-HOT
    fun jump(d: Deck, beats: Int) {
        if (d.track == null) return
        val to = (d.player.positionExact + beats * d.beatD).coerceIn(0.0, d.durationMs.toDouble())
        d.player.seekToExact(to)
    }

    /** Utemre igazitott hurok (PC: loopStartForPosition - az elemzett utemracshoz); ujra megnyomva kikapcsol. */
    fun loop(d: Deck, beats: Int) {
        if (d.track == null) return
        if (d.loopBeats == beats) { d.clearLoop(); return }
        val beat = d.beatD
        val size = beat * beats
        val grid = beat * minOf(1, beats)
        val pos = d.player.positionExact
        val start = (d.gridMs + kotlin.math.floor((pos - d.gridMs) / grid) * grid)
            .coerceIn(0.0, maxOf(0.0, d.durationMs - size))
        d.setLoop(start, start + size, beats)
    }

    fun hotCue(d: Deck, i: Int) {
        if (d.track == null) return
        val c = d.hotCues[i]
        if (c == null) d.hotCues[i] = d.player.currentPosition else d.player.seekTo(c)
    }

    fun clearHotCue(d: Deck, i: Int) { d.hotCues[i] = null }

    // ---- SLICER (a PC szerint): az aktualis 8 utemes szakasz 8 szelete; nyomva tartva
    // a szelet ismetlodik, elengedve a szam ott folytatodik, ahol kozben tartana.
    fun slicerCurrentSlot(d: Deck): Int {
        // PC: slicerSlotAt - a szelet hossza a valasztott hossz (1..4 utes), 8 szelet egy kor
        val step = d.beatD * d.padSliceLen
        // a felulet a deck allapot-valtozojat (positionMs) figyeli, igy a szamlalo-LED folyamatosan lep
        val cur = kotlin.math.floor((d.positionMs - d.gridMs) / step).toLong()
        return (((cur % 8) + 8) % 8).toInt()
    }

    fun slicerDown(d: Deck, slot: Int, sliceBeats: Float) {
        if (d.track == null || !d.playing) return
        // PC: slicerStartForSlot - a szeletek az utemracson, a hosszuk a valasztott hossz;
        // a kert szelet mindig a mar elhangzott (vagy eppen szolo) korbol jon
        val step = d.beatD * sliceBeats
        val offset = d.gridMs
        val pos = d.player.positionExact
        val current = kotlin.math.floor((pos - offset) / step).toLong()
        val cycle = current - (((current % 8) + 8) % 8)
        var start = offset + (cycle + slot.coerceIn(0, 7)) * step
        if (start > pos + 0.1) start -= step * 8
        start = start.coerceAtLeast(0.0)
        if (d.slicerFrom == null) d.slicerFrom = pos.toLong() to android.os.SystemClock.elapsedRealtime()
        d.slicerSlot = slot
        d.setLoop(start, start + step, 0)
        d.player.seekToExact(start)
    }

    fun slicerUp(d: Deck, slot: Int) {
        if (d.slicerSlot != slot) return
        val (p0, t0) = d.slicerFrom ?: return
        d.clearLoop()
        d.slicerSlot = -1
        d.slicerFrom = null
        val back = p0 + ((android.os.SystemClock.elapsedRealtime() - t0) * d.speed).toLong()
        d.player.seekTo(back.coerceIn(0L, d.durationMs))
    }

    // ---- FX: nyomva tartva szol; a hossz utemben (1/4 .. 4), az utemracshoz igazitva
    fun fxOn(d: Deck, type: Int, beats: Float) {
        if (d.track == null) return
        if (type == DeckProcessor.FX_BACKSPIN) { startBackspin(d, beats); return }
        val periodMs = (d.beatD * beats).coerceAtLeast(20.0)
        val rel = d.player.positionExact - d.gridMs
        val phaseMs = ((rel % periodMs) + periodMs) % periodMs
        d.proc.fxOffset = (phaseMs / 1000.0 / d.speed).toFloat()
        d.proc.fxPeriod = (periodMs / 1000.0 / d.speed).toFloat()
        d.proc.fxType = type
        d.fxActive = type
    }

    fun fxOff(d: Deck, type: Int) {
        if (type == DeckProcessor.FX_BACKSPIN) { stopBackspin(d); return }
        if (d.fxActive == type) { d.proc.fxType = 0; d.fxActive = 0 }
    }

    /** Backspin: a lemez gyorsulva visszapörög (a hang visszafele "szaggat"), a hossz utan elnemul. */
    private fun startBackspin(d: Deck, beats: Float) {
        if (!d.playing || d.backspin) return
        val p0 = d.player.currentPosition
        val t0 = android.os.SystemClock.elapsedRealtime()
        d.spinFrom = p0 to t0
        d.backspin = true
        d.fxActive = DeckProcessor.FX_BACKSPIN
        val lenMs = (d.beatMs * beats / d.speed).toLong().coerceAtLeast(150L)
        // a mar lejatszott hang visszafele, gyorsulva (1x -> 4x), a hossz vegen elnemul
        d.spinJob = scope.launch {
            var v = 1f
            d.player.rateMul = -v
            while (true) {
                delay(30)
                val el = android.os.SystemClock.elapsedRealtime() - t0
                if (el >= lenMs) { d.proc.fxType = DeckProcessor.FX_MUTE; d.player.rateMul = 0f; break }
                v = (v * 1.12f).coerceAtMost(4f)
                d.player.rateMul = -v
            }
        }
    }

    private fun stopBackspin(d: Deck) {
        if (!d.backspin) return
        d.spinJob?.cancel(); d.spinJob = null
        d.backspin = false
        d.player.rateMul = 1f
        d.proc.fxType = 0
        d.fxActive = 0
        val (p0, t0) = d.spinFrom ?: return
        d.spinFrom = null
        val back = p0 + ((android.os.SystemClock.elapsedRealtime() - t0) * d.speed).toLong()
        d.player.seekTo(back.coerceIn(0L, d.durationMs))
    }

    fun pause(d: Deck) {
        d.player.pause()
        if (transitionFrom != null) transitionFrom = null
    }

    // ---- a PC-s transport: ▶ (nyomva tartva visszafele), ❚❚/■ (fekezes / kar vissza), ⏏

    /** ▶ lenyomva: allo lemeznel indit (a megallas helyerol); szolo lemeznel kis kesleltetessel visszafele jatszik. */
    fun playPress(d: Deck) {
        if (d.track == null || d.braking || d.armReturning) return
        if (!d.playing) { play(d); return }
        d.transportJob?.cancel()
        d.transportJob = scope.launch {
            delay(220)
            // a lemez visszafele szol: a hangfeldolgozo a mar lejatszott hangot jatssza visszafele
            // (a lejatszo kozben nem ugral, igy nem szakad meg a hang)
            d.reverse = true
            d.spinFactor = -1f
            d.player.rateMul = -1f
        }
    }

    /** ▶ elengedve: a visszajatszas vege, elore megy tovabb onnan. */
    fun playRelease(d: Deck) {
        if (!d.reverse) { d.transportJob?.cancel(); d.transportJob = null; return }
        d.transportJob?.cancel(); d.transportJob = null
        d.reverse = false
        d.spinFactor = 1f
        // elore onnan megy tovabb, ameddig visszafele eljutott
        d.player.rateMul = 1f
    }

    /** ❚❚ / ■: szolo lemeznel fekezett megallas, allo lemeznel a kar visszamegy a helyere. */
    fun pauseStopPress(d: Deck) {
        if (d.track == null || d.braking || d.armReturning) return
        if (d.playing) scope.launch { brake(d) }
        else if (d.armOn) scope.launch {
            parkArm(d)
            // a tu felemelese utan a ▶ a szam elejerol indul (mint egy lemezjatszon); a szunet utan nem
            val start = d.track?.analysis?.startMs ?: 0L
            d.player.seekTo(start)
            d.positionMs = start
        }
    }

    /** A lemez lefekez (tempo es hangmagassag egyutt esik, mint a bakeliten), aztan all. */
    private suspend fun brake(d: Deck) {
        if (!d.playing) return
        if (transitionFrom != null) transitionFrom = null
        d.braking = true
        // a lejatszofej lassul (tempo es hangmagassag egyutt esik), mint a bakeliten
        val steps = 24
        for (i in 1..steps) {
            val f = 1f - i / steps.toFloat()
            d.player.rateMul = f * f
            d.spinFactor = f
            delay(30)
        }
        d.player.pause()
        d.player.rateMul = 1f
        d.spinFactor = 1f
        d.braking = false
    }

    /** A tu felemelkedik es visszamegy a helyere (1,9 mp, mint a PC-n). */
    private suspend fun parkArm(d: Deck) {
        if (!d.armOn) return
        d.armReturning = true
        d.armOn = false
        delay(1900)
        d.armReturning = false
    }

    /** ⏏: fekez, a kart visszaviszi, es csak utana veszi le a lemezt. */
    fun ejectPress(d: Deck) {
        if (d.track == null || d.armReturning) return
        scope.launch {
            if (d.playing) brake(d)
            if (d.armOn) parkArm(d)
            d.eject()
        }
    }

    fun eject(d: Deck) {
        if (d.playing) return
        d.eject()
    }

    /**
     * Hangerok: a FADER, a crossfader es a MASTER a lejatszo hangerejen hat (azonnal szol),
     * az Auto Gain a hangfeldolgozoban (szamonkent allando, akar +12 dB is lehet).
     */
    fun applyGains() {
        if (!initialized) return
        val m = master * master
        for (d in decks) {
            d.player.volume = (d.fader * d.fader * xGain(d) * m).coerceIn(0f, 1f)
            d.proc.gain = autoGain(d)
        }
    }

    /** Stop: megall es a szam elejere all (a kar a lemezen marad). */
    fun stop(d: Deck) {
        d.player.pause()
        d.player.seekTo(d.track?.analysis?.startMs ?: 0L)
        if (transitionFrom === d) transitionFrom = null
    }

    /** Kezi crossfader-mozgatas: a folyamatban levo automatikus atvezetest atveszi. */
    fun setCrossfaderManual(v: Float) {
        transitionFrom = null
        transitionManual = false
        manualTarget = null
        crossfader = v.coerceIn(0f, 1f)
        applyGains()
    }

    fun onDeckEnded(d: Deck) {
        d.player.playWhenReady = false
        d.playing = false
        d.armOn = false
        if (!automix) return
        val other = if (d === a) b else a
        if (transitionFrom == null && other.track != null && !other.playing) startTransition(d, other, 1500)
        afterOutgoing(d, ended = true)
    }

    // ------------------------------------------------------------ automix

    private fun xGain(d: Deck): Float {
        val x = crossfader
        // "dip nelkuli" gorbe: kozepen mindket deck teljes hangeron
        return if (d === a) minOf(1f, 2f * (1f - x)) else minOf(1f, 2f * x)
    }

    private fun autoGain(d: Deck): Float {
        val target = Settings.current.djAutoGain
        val lufs = d.track?.analysis?.lufs ?: return 1f
        if (target == 0) return 1f
        return 10f.pow((target - lufs) / 20f).coerceIn(0.1f, 4f)
    }

    private fun tick() {
        if (!initialized) return
        val now = System.currentTimeMillis()

        for (d in decks) {
            if (d.track != null) d.positionMs = d.player.currentPosition
            d.applyParams()
        }
        applyGains()

        // folyamatban levo atvezetes
        transitionFrom?.let { from ->
            val t = ((now - transitionStart).toFloat() / transitionDur).coerceIn(0f, 1f)
            crossfader = xfFrom + (xfTo - xfFrom) * smooth(t)
            if (t >= 1f) {
                transitionFrom = null
                val mode = if (transitionManual) Settings.current.djManualEnd else Settings.current.djAfterTransition
                if (mode != 2) from.player.pause()
                if (transitionManual) { if (mode == 0) from.eject() } else afterOutgoing(from, ended = false)
                transitionManual = false
                manualTarget = null
                val to = if (from === a) b else a
                startTempoReturn(to, now)
            }
        }

        // visszakuszas az eredeti tempora
        returnDeck?.let { d ->
            val t = ((now - returnStart).toFloat() / returnDur).coerceIn(0f, 1f)
            d.tempo = returnFrom * (1f - t)
            if (t >= 1f) returnDeck = null
        }

        if (!automix) return
        val s = Settings.current

        // a csendes deckre automatikusan felkerul a kovetkezo kesz szam
        // biztonsagi kioldas: ha a felulet nem latszik (nincs animacio), a tartas nem ragadhat be
        for (d in decks) if (d.holdLoad && now - d.holdSince > 4000) releaseHold(d)
        if (s.djAutoLoad) {
            for (d in decks) {
                // a PC-hez hasonloan (preloadNextIntoEmptyDeck): csak akkor kerul fel automatikusan a
                // kovetkezo szam, ha a MASIK deck szol - ket allo decknel a sorba tett szam a sorban marad
                val other = if (d === a) b else a
                if (d.track == null && !d.playing && !d.holdLoad && other.playing) {
                    queue.firstOrNull { it.state == DjState.READY }?.let { loadTo(d, it) }
                }
            }
        }

        // atvezetes inditasa a kimeno szam vege elott
        if (transitionFrom == null) {
            val cur = decks.filter { it.playing }.maxByOrNull { xGain(it) } ?: return
            val other = if (cur === a) b else a
            if (other.track == null || other.playing) return
            val remaining = ((cur.endMs - cur.positionMs) / cur.speed).toLong()
            val dur = s.djTransitionSec * 1000L
            if (cur.endMs > 0 && remaining in 1..dur) startTransition(cur, other, remaining.coerceAtLeast(1500))
        }
    }

    /**
     * Kezi atvezetes a crossfader A / B gombjaval (a PC-s "Kezi A/B valtas"): ugyanaz a mozdulat,
     * mint az automixnel (tempo- es hangnem-illesztes, utemre igazitott belepes, lagy gorbe),
     * csak azonnal indul, nem var a szam vegere.
     */
    fun manualTransition(target: Deck) {
        if (!initialized) return
        val from = if (target === a) b else a
        when {
            target.track == null -> return
            // mar szol: csak a crossfadert visszuk at szepen
            target.playing -> {
                transitionFrom = if (from.playing) from else null
                if (transitionFrom == null) { glideCrossfader(target); return }
                transitionManual = true
                manualTarget = target
                transitionStart = System.currentTimeMillis()
                transitionDur = Settings.current.djTransitionSec * 1000L
                xfFrom = crossfader
                xfTo = if (target === a) 0f else 1f
            }
            // semmi nem szol: elinditjuk es odavisszuk a crossfadert
            !from.playing -> { play(target); glideCrossfader(target) }
            else -> {
                startTransition(from, target, Settings.current.djTransitionSec * 1000L)
                transitionManual = true
                manualTarget = target
            }
        }
    }

    /** A crossfader rovid (1,2 mp), lagy atuszasa az adott oldalra, ki- es bevezetes nelkul. */
    private fun glideCrossfader(target: Deck) {
        transitionFrom = null
        manualTarget = target
        val from = crossfader
        val to = if (target === a) 0f else 1f
        scope.launch {
            val t0 = System.currentTimeMillis()
            while (true) {
                val t = ((System.currentTimeMillis() - t0) / 1200f).coerceIn(0f, 1f)
                crossfader = from + (to - from) * smooth(t)
                applyGains()
                if (t >= 1f) break
                delay(16)
            }
            manualTarget = null
        }
    }

    private fun smooth(t: Float) = t * t * (3f - 2f * t)

    private fun startTransition(from: Deck, to: Deck, durMs: Long) {
        transitionManual = false
        val s = Settings.current
        // BPM-illesztes (fel/dupla tempot is figyelembe veve), a beallitott tartomanyon belul
        if (s.djBpmSync) {
            val fromBpm = from.bpmNow
            val toBpm = to.track?.analysis?.bpm
            if (fromBpm != null && toBpm != null && toBpm > 0) {
                val r = listOf(fromBpm / toBpm, fromBpm * 2 / toBpm, fromBpm / 2 / toBpm).minByOrNull { abs(it - 1f) }!!
                to.tempo = ((r - 1f) * 100f).coerceIn(-s.djPitchRange.toFloat(), s.djPitchRange.toFloat())
            }
        }
        if (s.djKeySync) to.keyShift = keySyncShift(from.keyNow, to.track?.analysis?.keyIndex)
        to.applyParams()
        // utemre igazitott belepes: a bejovo szam ugyanabban az utemfazisban indul, mint a kimeno
        // (a kar leereszkedesenek idejet is beszamitva), igy a ket szam lepesei egybeesnek
        val toStart = to.track?.analysis?.startMs ?: 0L
        val fromBeat = from.beatD
        val toBeat = to.beatD
        // A PC-hez hasonloan: ha a bejovo lemez mar a szam kozepen all (megallitottak), ott folytatja,
        // csak a legkozelebbi utemfazisra igazitva (+-fel utem). Az elejerol csak akkor indul, ha meg
        // az elejen all, vagy mar olyan kozel van a vegehez, hogy az atmenet sem ferne bele.
        val cur = to.player.currentPosition
        val dur = to.durationMs
        val midTrack = cur > toStart + 500 && (dur <= 0 || dur - cur > durMs + 5_000)
        val base = if (midTrack) cur else toStart
        // PC: beatSyncedPosition - mindket szam a SAJAT elemzett utemracsaval; a bejovo +-fel utest igazodik
        val entry = if (from.playing && fromBeat > 0 && toBeat > 0) {
            val posAtDrop = from.player.positionExact + ARM_DROP_MS * from.speed - from.gridMs
            val theirPhase = ((posAtDrop / fromBeat) % 1.0 + 1.0) % 1.0
            val myPhase = (((base - to.gridMs) / toBeat) % 1.0 + 1.0) % 1.0
            var diff = theirPhase - myPhase
            if (diff > 0.5) diff -= 1.0
            if (diff < -0.5) diff += 1.0
            (base + diff * toBeat).coerceIn(0.0, if (dur > 0) dur - 1.0 else Double.MAX_VALUE)
        } else base.toDouble()
        to.player.seekToExact(entry)
        play(to)
        transitionFrom = from
        transitionStart = System.currentTimeMillis()
        transitionDur = durMs
        xfFrom = crossfader
        xfTo = if (to === a) 0f else 1f
    }

    private fun startTempoReturn(d: Deck, now: Long) {
        val beats = Settings.current.djTempoReturnBeats
        val bpm = d.bpmNow
        if (beats <= 0 || bpm == null || d.tempo == 0f) return
        returnDeck = d
        returnStart = now
        returnFrom = d.tempo
        returnDur = (beats * 60_000f / bpm).toLong()
    }

    /** A kimeno deck sorsa az atvezetes utan; utana a kovetkezo szam felkerulhet. */
    private fun afterOutgoing(d: Deck, ended: Boolean) {
        when (Settings.current.djAfterTransition) {
            0 -> d.eject()
            // a nemán tovabb porgo lemez a vegen lekerul, hogy jöhessen a kovetkezo szam
            2 -> if (ended) d.eject()
        }
    }

    /** Legkisebb felhang-eltolas (-2..+2), amivel a ket hangnem Camelot szerint osszeillik. */
    private fun keySyncShift(fromKey: Int?, toKey: Int?): Int {
        if (fromKey == null || toKey == null || toKey < 0) return 0
        for (s in listOf(0, 1, -1, 2, -2)) {
            val root = ((toKey % 12) + s + 12) % 12
            val k = root + (if (toKey >= 12) 12 else 0)
            if (camelotCompatible(fromKey, k)) return s
        }
        return 0
    }

    private fun camelotCompatible(x: Int, y: Int): Boolean {
        val cx = TrackAnalyzer.CAMELOT[x]; val cy = TrackAnalyzer.CAMELOT[y]
        val nx = cx.dropLast(1).toInt(); val ny = cy.dropLast(1).toInt()
        val lx = cx.last(); val ly = cy.last()
        if (nx == ny) return true                       // azonos vagy parhuzamos dur/moll
        if (lx == ly && ((nx - ny + 12) % 12 == 1 || (ny - nx + 12) % 12 == 1)) return true
        return false
    }

    fun anyPlaying() = initialized && decks.any { it.playing }

    /** Ertesitesbol / fulhallgatobol "kovetkezo": atvezetes most a masik deckre, ha van rajta szam. */
    fun skipToNext() {
        if (!initialized) return
        val from = decks.firstOrNull { it.playing } ?: return
        val to = if (from === a) b else a
        if (to.track == null || transitionFrom != null) return
        startTransition(from, to, Settings.current.djTransitionSec * 1000L)
    }

    fun stopAll() {
        if (!initialized) return
        decks.forEach { it.player.pause() }
        transitionFrom = null
    }
}

// ============================================================ elotes szolgaltatas

/**
 * Elotes szolgaltatas: a mixer kepernyozarnal es hatterben is szol. Sajat media-munkamenete
 * van, igy a rendszer ugyanazt a mediavezerlot mutatja, mint a stream-lejatszasnal: a hallhato
 * deck borito, cim, eloado, idosav, elozo (a szam eleje) / lejatszas / kovetkezo (atvezetes
 * a masik deckre) es X (leallitas).
 */
class DjService : android.app.Service() {
    override fun onBind(intent: Intent?) = null

    private var session: androidx.media3.session.MediaSession? = null
    private var forwards: Map<Deck, androidx.media3.common.Player> = emptyMap()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var shownTitle: String? = null

    private val mirrors = mutableMapOf<Deck, DeckSessionPlayer>()

    private fun forward(d: Deck) = object : androidx.media3.common.ForwardingPlayer(DeckSessionPlayer(d).also { mirrors[d] = it }) {
        private val extra = intArrayOf(
            androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT, androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS, androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
        )
        override fun getAvailableCommands() = super.getAvailableCommands().buildUpon().addAll(*extra).build()
        override fun isCommandAvailable(command: Int) = command in extra || super.isCommandAvailable(command)
        override fun hasNextMediaItem() = true
        override fun hasPreviousMediaItem() = true
        override fun play() = DjEngine.play(d)
        override fun pause() = DjEngine.pause(d)
        override fun setPlayWhenReady(playWhenReady: Boolean) { if (playWhenReady) DjEngine.play(d) else DjEngine.pause(d) }
        override fun seekToNext() = DjEngine.skipToNext()
        override fun seekToNextMediaItem() = DjEngine.skipToNext()
        override fun seekToPrevious() = seekTo(d.track?.analysis?.startMs ?: 0L)
        override fun seekToPreviousMediaItem() = seekTo(d.track?.analysis?.startMs ?: 0L)
    }

    private fun lead(): Deck {
        val a = DjEngine.a; val b = DjEngine.b
        return when {
            a.playing && b.playing -> if (DjEngine.crossfader <= 0.5f) a else b
            b.playing -> b
            a.playing -> a
            else -> (session?.player as? androidx.media3.common.ForwardingPlayer)?.let { p -> forwards.entries.firstOrNull { it.value === p }?.key } ?: a
        }
    }

    private fun notification(): android.app.Notification {
        val open = mixerIntent()
        val t = lead().track
        shownTitle = t?.title
        val b = androidx.core.app.NotificationCompat.Builder(this, "dj")
            .setSmallIcon(hu.ompolytecso.android.R.drawable.ic_notif_music)
            .setContentTitle(t?.title ?: "Expert Jam")
            .setContentText(t?.artist ?: "A mixer szól")
            .setContentIntent(open)
            .setOngoing(true)
            .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC)
        session?.let { b.setStyle(androidx.media3.session.MediaStyleNotificationHelper.MediaStyle(it)) }
        return b.build()
    }

    /** Koppintasra az alkalmazas a keverovel nyilik (nem a fooldallal). */
    private fun mixerIntent(): android.app.PendingIntent = android.app.PendingIntent.getActivity(
        this, 7,
        Intent(this, hu.ompolytecso.android.ui.MainActivity::class.java)
            .putExtra(hu.ompolytecso.android.ui.UiNav.EXTRA_OPEN, hu.ompolytecso.android.ui.UiNav.OPEN_MIXER)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
    )

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun connectNotificationController(s: androidx.media3.session.MediaSession) {
        // A rendszer csak az "ertesites-vezerlo" altal engedelyezett egyedi gombokat (X) mutatja;
        // MediaSessionService nelkul ezt a vezerlot nekunk kell csatlakoztatni.
        val hints = android.os.Bundle().apply {
            putBoolean(androidx.media3.session.MediaController.KEY_MEDIA_NOTIFICATION_CONTROLLER_FLAG, true)
        }
        val f = androidx.media3.session.MediaController.Builder(this, s.token).setConnectionHints(hints).buildAsync()
        f.addListener({ notifController = runCatching { f.get() }.getOrNull() }, androidx.core.content.ContextCompat.getMainExecutor(this))
    }
    private var notifController: androidx.media3.session.MediaController? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(
            android.app.NotificationChannel("dj", "Expert Jam", android.app.NotificationManager.IMPORTANCE_LOW)
        )
        if (session == null && DjEngine.initialized) {
            forwards = DjEngine.decks.associateWith { forward(it) }
            val close = androidx.media3.session.SessionCommand(CMD_CLOSE, android.os.Bundle.EMPTY)
            @Suppress("DEPRECATION")
            val closeButton = androidx.media3.session.CommandButton.Builder()
                .setDisplayName("Bezárás")
                .setIconResId(hu.ompolytecso.android.R.drawable.ic_notif_close)
                .setSessionCommand(close)
                .build()
            session = androidx.media3.session.MediaSession.Builder(this, forwards.getValue(DjEngine.a))
                .setId("expert-jam")
                .setSessionActivity(mixerIntent())
                .setCustomLayout(com.google.common.collect.ImmutableList.of(closeButton))
                .setCallback(object : androidx.media3.session.MediaSession.Callback {
                    override fun onConnect(
                        session: androidx.media3.session.MediaSession,
                        controller: androidx.media3.session.MediaSession.ControllerInfo
                    ) = androidx.media3.session.MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(
                            androidx.media3.session.MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(close).build()
                        ).build()

                    override fun onCustomCommand(
                        session: androidx.media3.session.MediaSession,
                        controller: androidx.media3.session.MediaSession.ControllerInfo,
                        customCommand: androidx.media3.session.SessionCommand, args: android.os.Bundle
                    ): com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.SessionResult> {
                        if (customCommand.customAction == CMD_CLOSE) { DjEngine.stopAll(); stopSelf() }
                        return com.google.common.util.concurrent.Futures.immediateFuture(
                            androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS)
                        )
                    }
                })
                .build()
            session?.let { connectNotificationController(it) }
        }
        androidx.core.app.ServiceCompat.startForeground(
            this, 4711, notification(), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        // a hallhato deck koveti a mediavezerlo; ha mar semmi nem szol, a szolgaltatas leall
        var idle = 0
        handler.removeCallbacksAndMessages(null)
        handler.post(object : Runnable {
            override fun run() {
                val s = session
                if (s != null) {
                    val want = forwards[lead()]
                    mirrors.values.forEach { it.refresh() }
                    if (want != null && s.player !== want) s.player = want
                    if (lead().track?.title != shownTitle) nm.notify(4711, notification())
                }
                idle = if (DjEngine.anyPlaying()) 0 else idle + 1
                // szunetben is megmarad a vezerlo (10 percig), mint mas lejatszoknal
                if (idle >= 1200) stopSelf() else handler.postDelayed(this, 500)
            }
        })
        hu.ompolytecso.android.quiet.QuietMode.set(this, true)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        notifController?.release()
        notifController = null
        DjMixer.stop()
        session?.release()
        session = null
        hu.ompolytecso.android.quiet.QuietMode.set(this, false)
        super.onDestroy()
    }

    companion object {
        const val CMD_CLOSE = "hu.ompolytecso.DJ_CLOSE"
        @Volatile private var running = false
        fun ensureRunning(ctx: Context) {
            if (running) return
            running = true
            ContextCompat.startForegroundService(ctx, Intent(ctx, DjService::class.java))
        }
    }
}

@Suppress("unused") private suspend fun <T> io(block: suspend () -> T) = withContext(Dispatchers.IO) { block() }

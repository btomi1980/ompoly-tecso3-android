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
    val artist: String,
    val thumbnail: String?,
    val source: DjSource
) {
    var state by mutableStateOf(DjState.PREPARING)
    var progress by mutableFloatStateOf(0f)
    var stage by mutableStateOf("Várakozik")
    var error by mutableStateOf<String?>(null)
    var analysis by mutableStateOf<TrackAnalysis?>(null)
    var localUri: Uri? = null

    val cacheKey: String
        get() = when (source) {
            is DjSource.YouTube -> "yt:" + source.url
            is DjSource.Local -> "uri:" + source.uri
        }
}

// ============================================================ deck

@OptIn(UnstableApi::class)
class Deck(val name: Char, ctx: Context) {
    val proc = DeckProcessor()

    val player: ExoPlayer = ExoPlayer.Builder(ctx, object : DefaultRenderersFactory(ctx) {
        override fun buildAudioSink(
            context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean
        ): AudioSink = DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(proc)).build()
    })
        // a ket deck egyszerre szol: a hangfokuszt mi kezeljuk (nem veszik el egymastol)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            false
        )
        .build()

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

    val speed: Float get() = 1f + tempo / 100f
    val bpmNow: Float? get() = track?.analysis?.bpm?.let { it * speed }

    /** Az aktualisan szolo hangnem (0..23), az eltolassal es – keylock nelkul – a tempo hatasaval. */
    val keyNow: Int?
        get() {
            val k = track?.analysis?.keyIndex ?: return null
            if (k < 0) return null
            val tempoSemis = if (Settings.current.djKeylock) 0 else (12 * log2(speed.toDouble())).roundToInt()
            val root = ((k % 12) + keyShift + tempoSemis + 120) % 12
            return root + (if (k >= 12) 12 else 0)
        }

    val endMs: Long get() = track?.analysis?.endMs?.takeIf { it > 0 } ?: durationMs

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) durationMs = player.duration.coerceAtLeast(0)
                if (state == Player.STATE_ENDED) DjEngine.onDeckEnded(this@Deck)
            }
        })
    }

    fun applyParams() {
        val keyFactor = 2.0.pow(keyShift / 12.0).toFloat()
        val pitch = if (Settings.current.djKeylock) keyFactor else speed * keyFactor
        player.playbackParameters = PlaybackParameters(speed, pitch)
        proc.lowDb = eqLow; proc.midDb = eqMid; proc.highDb = eqHigh
    }

    fun load(t: DjTrack) {
        track = t
        tempo = 0f; keyShift = 0
        eqLow = 0f; eqMid = 0f; eqHigh = 0f
        applyParams()
        player.setMediaItem(MediaItem.fromUri(t.localUri!!))
        player.prepare()
        player.seekTo(t.analysis?.startMs ?: 0L)
        positionMs = t.analysis?.startMs ?: 0L
        durationMs = t.analysis?.durationMs ?: 0L
    }

    fun eject() {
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
    private var xfFrom = 0f
    private var xfTo = 0f
    // visszakuszas az eredeti tempora
    private var returnDeck: Deck? = null
    private var returnStart = 0L
    private var returnDur = 0L
    private var returnFrom = 0f

    var initialized = false; private set

    fun init(ctx: Context) {
        if (initialized) return
        app = ctx.applicationContext
        a = Deck('A', app)
        b = Deck('B', app)
        initialized = true
        scope.launch { prepWorker() }
        ticker = scope.launch {
            while (isActive) {
                tick()
                delay(50)
            }
        }
    }

    // ------------------------------------------------------------ sor

    fun addYouTube(url: String, title: String, artist: String, thumb: String?) {
        if (queue.any { it.source == DjSource.YouTube(url) }) return
        enqueue(DjTrack("yt-${url.hashCode()}-${System.nanoTime()}", title, artist, thumb, DjSource.YouTube(url)))
    }

    fun addLocal(uri: Uri, title: String, artist: String = "") {
        if (queue.any { it.source == DjSource.Local(uri) }) return
        enqueue(DjTrack("loc-${uri.hashCode()}-${System.nanoTime()}", title, artist, null, DjSource.Local(uri)))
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
        if (t.state != DjState.READY) return
        if (deck.playing) return
        queue.remove(t)
        deck.load(t)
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
        d.applyParams()
        d.player.play()
    }

    fun pause(d: Deck) {
        d.player.pause()
        if (transitionFrom != null) transitionFrom = null
    }

    fun eject(d: Deck) {
        if (d.playing) return
        d.eject()
    }

    /** Kezi crossfader-mozgatas: a folyamatban levo automatikus atvezetest atveszi. */
    fun setCrossfaderManual(v: Float) {
        transitionFrom = null
        crossfader = v.coerceIn(0f, 1f)
    }

    fun onDeckEnded(d: Deck) {
        d.playing = false
        if (!automix) return
        val other = if (d === a) b else a
        if (transitionFrom == null && other.track != null && !other.playing) startTransition(d, other, 1500)
        afterOutgoing(d)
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
            val fader = d.fader * d.fader
            val m = master * master
            d.proc.gain = autoGain(d) * fader * xGain(d) * m
        }

        // folyamatban levo atvezetes
        transitionFrom?.let { from ->
            val t = ((now - transitionStart).toFloat() / transitionDur).coerceIn(0f, 1f)
            crossfader = xfFrom + (xfTo - xfFrom) * t
            if (t >= 1f) {
                transitionFrom = null
                from.player.pause()
                afterOutgoing(from)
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
        if (s.djAutoLoad) {
            for (d in decks) {
                if (d.track == null && !d.playing) {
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

    private fun startTransition(from: Deck, to: Deck, durMs: Long) {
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
        to.player.seekTo(to.track?.analysis?.startMs ?: 0L)
        DjService.ensureRunning(app)
        to.player.play()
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
    private fun afterOutgoing(d: Deck) {
        if (Settings.current.djAfterTransitionEject) d.eject()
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

    fun stopAll() {
        if (!initialized) return
        decks.forEach { it.player.pause() }
        transitionFrom = null
    }
}

// ============================================================ elotes szolgaltatas

/** Elotes szolgaltatas: a mixer kepernyozarnal es hatterben is szol. */
class DjService : android.app.Service() {
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(
            android.app.NotificationChannel("dj", "eXpert miXer", android.app.NotificationManager.IMPORTANCE_LOW)
        )
        val open = android.app.PendingIntent.getActivity(
            this, 0, Intent(this, hu.ompolytecso.android.ui.MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val n = androidx.core.app.NotificationCompat.Builder(this, "dj")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("eXpert miXer")
            .setContentText("A mixer szól")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        androidx.core.app.ServiceCompat.startForeground(
            this, 4711, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        // ha mar semmi nem szol, a szolgaltatas leall
        val h = android.os.Handler(mainLooper)
        h.postDelayed(object : Runnable {
            override fun run() {
                if (!DjEngine.anyPlaying()) stopSelf() else h.postDelayed(this, 5000)
            }
        }, 5000)
        hu.ompolytecso.android.quiet.QuietMode.set(this, true)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        hu.ompolytecso.android.quiet.QuietMode.set(this, false)
        super.onDestroy()
    }

    companion object {
        @Volatile private var running = false
        fun ensureRunning(ctx: Context) {
            if (running) return
            running = true
            ContextCompat.startForegroundService(ctx, Intent(ctx, DjService::class.java))
        }
    }
}

@Suppress("unused") private suspend fun <T> io(block: suspend () -> T) = withContext(Dispatchers.IO) { block() }

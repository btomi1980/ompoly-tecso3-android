package hu.ompolytecso.android.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Lejatszo-valasztas a letoltott fajlokhoz: csomagnev, vagy ezek a kulonleges ertekek. */
const val PLAYER_DEFAULT = ""
const val PLAYER_ASK = "?"

data class AppSettings(
    val searchResults: Int = 20,
    /** Letoltott zene megnyitasa: Android alapertelmezett / mindig kerdezzen / adott app. */
    val audioPlayer: String = PLAYER_DEFAULT,
    /** Letoltott video megnyitasa. */
    val videoPlayer: String = PLAYER_DEFAULT,
    /** MP3 bitrata (kbps): 128 / 192 / 256 / 320. */
    val mp3Bitrate: Int = 320,
    val downloadMaxHeight: Int = 1080,
    val streamMaxHeight: Int = 720,
    /** Stream gomb: video (true) vagy csak hang (false). */
    val streamVideo: Boolean = true,
    val checkUpdates: Boolean = true,
    /** Zene alatt a tobbi app ertesitesi hangja nema. */
    val quietDuringPlayback: Boolean = false,
    /** ZenPolicy.PEOPLE_TYPE_*: 1 mindenki, 2 nevjegyek, 3 kedvencek, 4 senki. */
    val quietCalls: Int = 1,
    val quietMessages: Int = 2,
    val hiddenDownloads: Set<String> = emptySet(),
    // ---- eXpert miXer (Android)
    val djAutomix: Boolean = true,
    /** Atvezetes hossza masodpercben. */
    val djTransitionSec: Int = 10,
    /** BPM-illesztes (a PC-s BPM gomb): minden automatikus tempoallitas fokapcsoloja. */
    val djBpmSync: Boolean = true,
    /** Pitch-tartomany: +-%. */
    val djPitchRange: Int = 8,
    /** Visszakuszas az eredeti tempora ennyi utem alatt; 0 = marad. */
    val djTempoReturnBeats: Int = 16,
    val djKeySync: Boolean = false,
    val djKeylock: Boolean = true,
    /** Auto Gain celja LUFS-ban; 0 = ki. */
    val djAutoGain: Int = -9,
    /** Atvezetes utan a kimeno lemez lekerul (true) vagy megall (false). */
    /** Atvezetes utan a kimeno lemez: 0 = lekerul, 1 = megall, 2 = nemán tovabb porog. */
    val djAfterTransition: Int = 0,
    /** Kezi (A/B gombos) atvezetes utan a kimeno lemez: 0 = lekerul, 1 = megall, 2 = porog tovabb. */
    val djManualEnd: Int = 0,
    /** Szkreccs-karakter (PC): feszes / ringo / furge. */
    val djScratchMode: String = "feszes",
    /** Expert Jam: kis hangpuffer (gyors reakcio) vagy a lejatszo alapja. */
    val djLowLatency: Boolean = true,
    /** A kovetkezo szam automatikusan felkerul az ures deckre. */
    val djAutoLoad: Boolean = true,
    /** Lemez a tanyeron: -1 = veletlen, kulonben a lemezlista indexe. */
    val djVinyl: Int = -1,
    /** Bakelit studiofeny: "" = nincs, kulonben a feny azonositoja. */
    val djLight: String = "shadow1",
    /** Kepernyo ebren tartasa a mixerben: 0 = soha, 1 = lejatszas kozben, 2 = mindig. */
    val djKeepScreen: Int = 1,
    /** Lombkorona lejatszo kepernyo-ebrentartas: 0 soha, 1 lejatszas kozben, 2 mindig */
    val playerKeepScreen: Int = 1,
    /** Fekvo mod: 0 = ket oszlop (lejatszo | kereso), 1 = egy oszlop (felgorgetheto lejatszo). */
    val landscapeLayout: Int = 0,
    /** Forgataskor (fekvo mod + szolo video) teljes kepernyos video. */
    val rotateFullscreen: Boolean = false,
    /** A DJ-gyorsitotar felso hatara MB-ban. */
    val djCacheMb: Int = 500
)

/** Egyszeru, SharedPreferences-alapu beallitastar. */
object Settings {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> get() = _state
    val current: AppSettings get() = _state.value

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("ompoly_settings", Context.MODE_PRIVATE)
        _state.value = AppSettings(
            searchResults = prefs.getInt("searchResults", 20),
            audioPlayer = prefs.getString("audioPlayer", PLAYER_DEFAULT)!!,
            videoPlayer = prefs.getString("videoPlayer", PLAYER_DEFAULT)!!,
            mp3Bitrate = prefs.getInt("mp3Bitrate", 320),
            downloadMaxHeight = prefs.getInt("downloadMaxHeight", 1080),
            streamMaxHeight = prefs.getInt("streamMaxHeight", 720),
            streamVideo = prefs.getBoolean("streamVideo", true),
            checkUpdates = prefs.getBoolean("checkUpdates", true),
            quietDuringPlayback = prefs.getBoolean("quietDuringPlayback", false),
            quietCalls = prefs.getInt("quietCalls", 1),
            quietMessages = prefs.getInt("quietMessages", 2),
            hiddenDownloads = prefs.getStringSet("hiddenDownloads", emptySet())!!.toSet(),
            djAutomix = prefs.getBoolean("djAutomix", true),
            djTransitionSec = prefs.getInt("djTransitionSec", 10),
            djBpmSync = prefs.getBoolean("djBpmSync", true),
            djPitchRange = prefs.getInt("djPitchRange", 8),
            djTempoReturnBeats = prefs.getInt("djTempoReturnBeats", 16).let { if (it > 16) 16 else it },
            djKeySync = prefs.getBoolean("djKeySync", false),
            djKeylock = prefs.getBoolean("djKeylock", true),
            djAutoGain = prefs.getInt("djAutoGain", -9),
            djManualEnd = prefs.getInt("djManualEnd", 0),
            djScratchMode = prefs.getString("djScratchMode", "feszes")!!,
            djLowLatency = prefs.getBoolean("djLowLatency", true),
            djAfterTransition = prefs.getInt("djAfterTransition", if (prefs.getBoolean("djAfterTransitionEject", true)) 0 else 1),
            djAutoLoad = prefs.getBoolean("djAutoLoad", true),
            djVinyl = prefs.getInt("djVinyl", -1),
            djLight = prefs.getString("djLight", "shadow1")!!,
            djKeepScreen = prefs.getInt("djKeepScreen", 1),
            playerKeepScreen = prefs.getInt("playerKeepScreen", 1),
            landscapeLayout = prefs.getInt("landscapeLayout", 0),
            rotateFullscreen = prefs.getBoolean("rotateFullscreen", false),
            djCacheMb = prefs.getInt("djCacheMb", 500)
        )
    }

    fun update(block: (AppSettings) -> AppSettings) {
        val s = block(_state.value)
        _state.value = s
        prefs.edit()
            .putInt("searchResults", s.searchResults)
            .putString("audioPlayer", s.audioPlayer)
            .putString("videoPlayer", s.videoPlayer)
            .putInt("mp3Bitrate", s.mp3Bitrate)
            .putInt("downloadMaxHeight", s.downloadMaxHeight)
            .putInt("streamMaxHeight", s.streamMaxHeight)
            .putBoolean("streamVideo", s.streamVideo)
            .putBoolean("checkUpdates", s.checkUpdates)
            .putBoolean("quietDuringPlayback", s.quietDuringPlayback)
            .putInt("quietCalls", s.quietCalls)
            .putInt("quietMessages", s.quietMessages)
            .putStringSet("hiddenDownloads", s.hiddenDownloads)
            .putBoolean("djAutomix", s.djAutomix)
            .putInt("djTransitionSec", s.djTransitionSec)
            .putBoolean("djBpmSync", s.djBpmSync)
            .putInt("djPitchRange", s.djPitchRange)
            .putInt("djTempoReturnBeats", s.djTempoReturnBeats)
            .putBoolean("djKeySync", s.djKeySync)
            .putBoolean("djKeylock", s.djKeylock)
            .putInt("djAutoGain", s.djAutoGain)
            .putInt("djAfterTransition", s.djAfterTransition)
            .putInt("djManualEnd", s.djManualEnd)
            .putString("djScratchMode", s.djScratchMode)
            .putBoolean("djLowLatency", s.djLowLatency)
            .putBoolean("djAutoLoad", s.djAutoLoad)
            .putInt("djVinyl", s.djVinyl)
            .putString("djLight", s.djLight)
            .putInt("djKeepScreen", s.djKeepScreen)
            .putInt("playerKeepScreen", s.playerKeepScreen)
            .putInt("landscapeLayout", s.landscapeLayout)
            .putBoolean("rotateFullscreen", s.rotateFullscreen)
            .putInt("djCacheMb", s.djCacheMb)
            .apply()
    }

    fun hideDownload(id: String) = update { it.copy(hiddenDownloads = it.hiddenDownloads + id) }
}

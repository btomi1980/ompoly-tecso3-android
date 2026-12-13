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
    val hiddenDownloads: Set<String> = emptySet()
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
            hiddenDownloads = prefs.getStringSet("hiddenDownloads", emptySet())!!.toSet()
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
            .apply()
    }

    fun hideDownload(id: String) = update { it.copy(hiddenDownloads = it.hiddenDownloads + id) }
}

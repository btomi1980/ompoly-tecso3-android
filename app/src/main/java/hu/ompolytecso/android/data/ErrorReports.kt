package hu.ompolytecso.android.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import hu.ompolytecso.android.BuildConfig
import hu.ompolytecso.android.i18n.I18n
import hu.ompolytecso.android.update.UsagePing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/**
 * Hibajelentes (a PC-s verzio mintajara, ugyanarra a szerverre).
 * Felismert hibanal (stream / letoltes nem indul, osszeomlas) kis ajanlat jelenik meg;
 * a felhasznalo dont, hogy elkuldi-e, es kuldes elott latja a tartalmat. Ugyanaz a hiba
 * egy futas alatt csak egyszer kerdez ra, a "Most nem" utan aznap mar nem.
 * Kezi jelentes: Beallitasok alja, "Hibajelentes".
 */
object ErrorReports {
    const val REPORT_URL = "https://ompolytecso.hu/api/v1/report"
    private const val PREFS = "error_reports"
    private const val LOG_LINES = 120

    data class Report(
        val type: String,
        val title: String,
        val details: Map<String, String>,
        val log: List<String>,
        val at: String,
        val manual: Boolean
    )

    private lateinit var app: Context
    private val offeredThisRun = mutableSetOf<String>()

    /** Automatikus ajanlat (a fokepernyo alja mutatja). */
    private val _offer = MutableStateFlow<Report?>(null)
    val offer: StateFlow<Report?> get() = _offer

    fun init(ctx: Context) { app = ctx.applicationContext }

    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Felismert hiba: ajanlat, ha ma / ebben a futasban meg nem kerdeztunk ra. Barmely szalrol hivhato. */
    fun offer(type: String, title: String, details: Map<String, String>, extraLog: List<String> = emptyList()) {
        if (!::app.isInitialized) return
        synchronized(offeredThisRun) {
            if (type in offeredThisRun) return
            if (prefs().getString("snooze_$type", null) == LocalDate.now().toString()) return
            offeredThisRun += type
        }
        _offer.value = build(type, title, details, extraLog, manual = false)
    }

    fun dismissOffer() { _offer.value = null }

    /** "Most nem": erre a hibara ma mar nem kerdezunk ra. */
    fun snooze(report: Report) {
        _offer.value = null
        if (!report.manual) prefs().edit().putString("snooze_${report.type}", LocalDate.now().toString()).apply()
    }

    fun manual(): Report = build("android-manual", "Kézi hibajelentés", emptyMap(), emptyList(), manual = true)

    fun crash(text: String): Report =
        build("android-crash", hu.ompolytecso.android.i18n.tr("Az app váratlanul leállt"), emptyMap(), text.lines().take(80), manual = false)

    private fun build(type: String, title: String, details: Map<String, String>, extraLog: List<String>, manual: Boolean): Report {
        val log = extraLog + (if (extraLog.isNotEmpty()) listOf("---") else emptyList()) + readLog()
        return Report(type, title.take(200), details + engines(), log.takeLast(200), Instant.now().toString(), manual)
    }

    private fun engines() = mapOf(
        "newpipe" to BuildConfig.EXTRACTOR_VERSION,
        "ytdlp" to (YtDlp.version.value ?: "-")
    )

    /** Az app sajat naplojanak utolso sorai (sajat folyamat: engedely nem kell). */
    private fun readLog(): List<String> = runCatching {
        val p = Runtime.getRuntime().exec(
            arrayOf("logcat", "-d", "-t", LOG_LINES.toString(), "-v", "time", "--pid", android.os.Process.myPid().toString())
        )
        p.inputStream.bufferedReader().readLines().map { it.take(600) }.also { p.waitFor() }
    }.getOrDefault(emptyList())

    fun version() = "Android ${BuildConfig.VERSION_NAME}"

    fun installId(): String = runCatching { UsagePing.installId(app) }.getOrDefault("")

    /** A PC-s jelentes mezoi; az Android-adatok az os es cpu mezoben. */
    fun system(): Map<String, Any> {
        val mem = ActivityManager.MemoryInfo()
        runCatching { app.getSystemService(ActivityManager::class.java).getMemoryInfo(mem) }
        val soc = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.takeIf { it != Build.UNKNOWN } else null
        return mapOf(
            "os" to "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) – ${Build.MANUFACTURER} ${Build.MODEL}",
            "cpu" to listOfNotNull(soc, Build.SUPPORTED_ABIS.firstOrNull()).joinToString(", "),
            "ramGb" to Math.round(mem.totalMem / 1024.0 / 1024.0 / 1024.0),
            "gpu" to "",
            "language" to I18n.lang
        )
    }

    /** Elkuldes. Vissza: sikerult-e. */
    suspend fun send(report: Report, note: String): Boolean = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("type", report.type)
            .put("title", report.title)
            .put("version", version())
            .put("id", installId())
            .put("system", JSONObject(system()))
            .put("details", JSONObject(report.details))
            .put("log", JSONArray(report.log))
            .put("note", note.take(2000))
            .put("at", report.at)
            .toString()
        runCatching {
            val req = Request.Builder().url(REPORT_URL)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            OkHttpDownloader.instance.client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false).also { ok -> if (ok && !report.manual && _offer.value == report) _offer.value = null }
    }
}

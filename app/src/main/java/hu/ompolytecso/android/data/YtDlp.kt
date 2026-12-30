package hu.ompolytecso.android.data

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.TimeUnit

/**
 * yt-dlp tartalek-motor (ugyanaz, mint a PC-s verzioban). Akkor lep be, ha a NewPipe
 * egy videot nem tud megnyitni. A yt-dlp szkript magat frissiti: naponta egyszer a hatterben,
 * es azonnal, ha egy videonal hibat ad (legfeljebb orankent egyszer).
 */
object YtDlp {
    private const val TAG = "YtDlp"
    private const val PREFS = "ytdlp"
    private const val WORK = "ytdlp-update"

    private lateinit var app: Context
    @Volatile private var ready = false

    /** A Nevjegyben latszo verzio (null, amig nem ismert). */
    private val _version = MutableStateFlow<String?>(null)
    val version: StateFlow<String?> get() = _version

    fun init(ctx: Context) {
        app = ctx.applicationContext
        _version.value = prefs().getString("version", null)
        // Napi frissites a hatterben, ha van net
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(2, TimeUnit.MINUTES)
            .build()
        runCatching {
            WorkManager.getInstance(app).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }

    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Elso hasznalatkor kicsomagolja a Pythont (par mp). Blokkolo. */
    @Synchronized
    private fun ensure() {
        if (ready) return
        val t0 = System.currentTimeMillis()
        YoutubeDL.getInstance().init(app)
        Log.i(TAG, "yt-dlp inditas: ${(System.currentTimeMillis() - t0) / 100 / 10.0} mp")
        ready = true
        if (_version.value == null) readVersion()
    }

    private fun readVersion() {
        runCatching {
            val r = YoutubeDLRequest(emptyList<String>())
            r.addOption("--version")
            YoutubeDL.getInstance().execute(r).out.trim().lineSequence().firstOrNull()?.trim()
        }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { v ->
            _version.value = v
            prefs().edit().putString("version", v).apply()
        }
    }

    /**
     * Frissites a legujabb stabil yt-dlp-re. [minGapMs]: ennel surubben nem probalja.
     * Vissza: true, ha uj verzio kerult fel.
     */
    @Synchronized
    fun update(minGapMs: Long): Boolean {
        val now = System.currentTimeMillis()
        if (now - prefs().getLong("lastCheck", 0L) < minGapMs) return false
        if (!NoInternet.connected()) return false            // net nelkul nem szamit ellenorzesnek
        val previous = prefs().getLong("lastCheck", 0L)
        prefs().edit().putLong("lastCheck", now).apply()
        return try {
            ensure()
            val status = YoutubeDL.getInstance().updateYoutubeDL(app, YoutubeDL.UpdateChannel.STABLE)
            val updated = status == YoutubeDL.UpdateStatus.DONE
            if (updated || _version.value == null) readVersion()
            updated
        } catch (e: Throwable) {
            Log.w(TAG, "yt-dlp frissites sikertelen", e)
            // Halozat miatt maradt el: ne varjunk orakat a kovetkezo probalkozassal
            if (NoInternet.isCause(e)) prefs().edit().putLong("lastCheck", previous).apply()
            false
        }
    }

    /** Videoadatok (formatumokkal). Hibanal frissit (orankent legfeljebb egyszer) es ujraprobal. Blokkolo. */
    /** [format]: a yt-dlp formatumvalasztasa (-f), pl. "bv[height<=720]+ba/b". */
    fun info(url: String, cookies: java.io.File? = null, format: String? = null): VideoInfo {
        ensure()
        return try {
            fetch(url, cookies, format)
        } catch (e: Exception) {
            if (isAgeRestricted(e) || isFormatMissing(e) || NoInternet.isCause(e)) throw e    // frissites ezen nem segit
            Log.w(TAG, "yt-dlp hiba, frissites es ujraprobalas", e)
            if (update(minGapMs = 60 * 60 * 1000L)) fetch(url, cookies, format) else throw e
        }
    }

    private fun isFormatMissing(e: Throwable) =
        generateSequence(e) { it.cause }.any { "requested format is not available" in (it.message?.lowercase() ?: "") }

    /**
     * Tartos gyorsitotar: a YouTube lejatszokodja es a JavaScript-feladvany megoldasa megmarad a
     * kovetkezo lekereshez (a konyvtar e nelkul --no-cache-dir-rel futtat, igy mindig elolrol kezdene).
     */
    private fun cacheDir() = java.io.File(app.filesDir, "yt-dlp-cache").apply { mkdirs() }

    private fun fetch(url: String, cookies: java.io.File?, format: String?): VideoInfo {
        val r = YoutubeDLRequest(url)
        r.addOption("--no-playlist")
        r.addOption("--cache-dir", cacheDir().absolutePath)
        r.addOption("-v")                                    // reszletes naplo a meresehez
        if (format != null) r.addOption("-f", format)
        if (cookies != null) r.addOption("--cookies", cookies.absolutePath)
        r.addOption("--dump-json")
        val t0 = System.currentTimeMillis()
        val resp = try {
            YoutubeDL.getInstance().execute(r, null, null)
        } catch (e: Exception) {
            Log.i(TAG, "yt-dlp lekeres SIKERTELEN: ${(System.currentTimeMillis() - t0) / 100 / 10.0} mp (bejelentkezve: ${if (cookies != null) "igen" else "nem"})")
            logVerbose(e.message ?: "")
            throw e
        }
        Log.i(TAG, "yt-dlp lekeres: ${(System.currentTimeMillis() - t0) / 100 / 10.0} mp (bejelentkezve: ${if (cookies != null) "igen" else "nem"})")
        logVerbose(resp.err)
        return YoutubeDL.getInstance().objectMapper.readValue(resp.out, VideoInfo::class.java)
            ?: error("yt-dlp: ures valasz")
    }

    /** A yt-dlp reszletes naplojanak vege a sajat naplonkba (sutik, fejlecek nelkul). */
    private fun logVerbose(text: String) {
        text.lineSequence()
            .filter { it.isNotBlank() }
            .filterNot { l -> val x = l.lowercase(); "cookie:" in x || "authorization" in x || "sapisid" in x }
            .toList().takeLast(60)
            .forEach { Log.i(TAG, "  ${it.take(300)}") }
    }

    /** A yt-dlp hibaszovegebol: korhatáros videó (bejelentkezes kell). */
    fun isAgeRestricted(e: Throwable): Boolean =
        generateSequence(e) { it.cause }.any { t ->
            val m = t.message?.lowercase() ?: return@any false
            "confirm your age" in m || "age-restricted" in m || "age restricted" in m || "inappropriate for some users" in m
        }

    class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
        override suspend fun doWork(): Result {
            // A WorkManager napi utemezese adja a gyakorisagot; itt csak a dupla futast szurjuk
            update(minGapMs = 6 * 60 * 60 * 1000L)
            return Result.success()
        }
    }
}

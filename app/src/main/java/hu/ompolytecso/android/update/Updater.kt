package hu.ompolytecso.android.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as SysSettings
import androidx.core.content.FileProvider
import hu.ompolytecso.android.BuildConfig
import hu.ompolytecso.android.data.OkHttpDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.IOException

data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String, val sizeBytes: Long)

/**
 * Programfrissites a GitHub Releases-bol: a legfrissebb kiadas "build-N" cimkejet
 * hasonlitja a sajat verziokodhoz, letolti az APK-t, es atadja az Android telepitojenek.
 * Az APK ugyanazzal a kulccsal van alairva, igy a regi fole telepul, a beallitasok megmaradnak.
 */
object Updater {
    // A GitHub a kiadasokat cimke szerint betu-, nem szamsorrendben adja vissza
    // (build-9 a build-12 elott), ezert mindet atnezzuk, es a legnagyobb szamot keressuk.
    private const val RELEASES = "https://api.github.com/repos/btomi1980/ompoly-tecso3-android/releases?per_page=100"

    private const val FEED = "https://github.com/btomi1980/ompoly-tecso3-android/releases.atom"
    private const val DOWNLOAD = "https://github.com/btomi1980/ompoly-tecso3-android/releases/download"

    /**
     * Elsodlegesen a kiadasok hircsatornajat (Atom) nezzuk: erre nem vonatkozik a GitHub API
     * oranként 60 keres/IP korlatja, ami mobilneten (sok elofizeto egy IP-n) hamar elfogyhat.
     * Ha az nem megy, az API a tartalek.
     */
    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching { checkFeed() }.getOrNull() ?: checkApi()
    }

    private fun checkFeed(): UpdateInfo? {
        val req = Request.Builder().url(FEED).header("User-Agent", "Ompoly-Tecso-3-Android").build()
        val body = OkHttpDownloader.instance.client.newCall(req).execute().use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            it.body?.string() ?: ""
        }
        val code = Regex("""build-0*(\d+)""").findAll(body).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull()
            ?: throw IOException("Üres hírcsatorna")
        if (code <= BuildConfig.VERSION_CODE) return null
        val tag = "build-%05d".format(code)
        return UpdateInfo(code, "0.1.$code", "$DOWNLOAD/$tag/Ompoly-Tecso-3-Android-0.1.$code.apk", 0L)
    }

    private fun checkApi(): UpdateInfo? {
        val req = Request.Builder().url(RELEASES)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Ompoly-Tecso-3-Android")
            .build()
        val body = OkHttpDownloader.instance.client.newCall(req).execute().use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            it.body?.string() ?: ""
        }
        val arr = JSONArray(body)
        var best: UpdateInfo? = null
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            if (r.optBoolean("draft")) continue
            val code = r.optString("tag_name").removePrefix("build-").trimStart('0').toIntOrNull() ?: continue
            val assets = r.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                if (!a.optString("name").endsWith(".apk")) continue
                if (best == null || code > best.versionCode) {
                    best = UpdateInfo(code, "0.1.$code", a.optString("browser_download_url"), a.optLong("size"))
                }
            }
        }
        return best?.takeIf { it.versionCode > BuildConfig.VERSION_CODE }
    }

    suspend fun download(ctx: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "ompoly-tecso3-${info.versionName}.apk")
        val req = Request.Builder().url(info.apkUrl).header("User-Agent", "Ompoly-Tecso-3-Android").build()
        OkHttpDownloader.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("Üres válasz")
            val total = body.contentLength().takeIf { it > 0 } ?: info.sizeBytes
            body.byteStream().use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        }
        file
    }

    /** Ha az app meg nem telepithet, a rendszer engedely-oldalat nyitja meg es false-t ad. */
    fun install(ctx: Context, apk: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(SysSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }
}

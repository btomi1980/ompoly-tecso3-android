package hu.ompolytecso.android.update

import hu.ompolytecso.android.i18n.tr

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
import org.json.JSONObject
import java.security.MessageDigest
import java.io.File
import java.io.IOException

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String = ""
)

/**
 * Programfrissites a kiadott verziobol (2026-12-15): a NAS-on levo android.json mondja
 * meg, melyik build a kiadott valtozat. Ezt a fejleszto a scripts/android-kiadas.cmd-vel
 * teszi ki - igy a felhasznalok csak a kiadott buildet kapjak meg, a GitHubon keszulo
 * probaverziokat nem. Letoltes utan az APK SHA-256 osszeget ellenorizzuk, utana adjuk at
 * az Android telepitojenek. Az APK ugyanazzal a kulccsal van alairva, igy a regi fole
 * telepul, a beallitasok megmaradnak.
 */
object Updater {
    private const val MANIFEST = "https://ompolytecso.hu/install/android.json"

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(MANIFEST)
            .header("User-Agent", "Ompoly-Tecso-3-Android")
            .header("Cache-Control", "no-cache")
            // (2026-12-18) Az inditast az UsagePing jelzi; a szerver ezt itt nem szamolja kulon.
            .header("X-Ompoly-Ping", "1")
            .build()
        val body = OkHttpDownloader.instance.client.newCall(req).execute().use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            it.body?.string() ?: ""
        }
        val json = JSONObject(body)
        val code = json.optInt("versionCode", 0)
        val url = json.optString("url")
        if (code <= 0 || !url.startsWith("https://")) throw IOException(tr("Hibás kiadási leíró"))
        if (code <= BuildConfig.VERSION_CODE) return@withContext null
        // Az ?update=1 jelzi a szervernek, hogy ez frissites (a statisztikahoz).
        val apkUrl = url + (if ('?' in url) "&" else "?") + "update=1"
        UpdateInfo(
            versionCode = code,
            versionName = json.optString("versionName").ifBlank { "0.1.$code" },
            apkUrl = apkUrl,
            sizeBytes = json.optLong("size", 0L),
            sha256 = json.optString("sha256").lowercase()
        )
    }

    suspend fun download(ctx: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "ompoly-tecso3-${info.versionName}.apk")
        val req = Request.Builder().url(info.apkUrl).header("User-Agent", "Ompoly-Tecso-3-Android").build()
        OkHttpDownloader.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException(tr("Üres válasz"))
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
        // Serult vagy nem a kiadott fajl: nem adjuk at a telepitonek.
        if (info.sha256.isNotBlank() && sha256(file) != info.sha256) {
            file.delete()
            throw IOException(tr("Sérült letöltés – próbáld újra."))
        }
        file
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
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

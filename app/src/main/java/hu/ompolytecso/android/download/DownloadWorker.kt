package hu.ompolytecso.android.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import hu.ompolytecso.android.data.OkHttpDownloader
import hu.ompolytecso.android.data.YouTubeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.schabi.newpipe.extractor.stream.Stream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Letoltes darabokban (range parameterrel, ahogy a YouTube nem lassitja),
 * megszakadas utan a .part fajl vegetol folytatja.
 */
class DownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val mode = inputData.getString(KEY_MODE) ?: MODE_AUDIO
        val title0 = inputData.getString(KEY_TITLE) ?: ""

        runCatching { setForeground(foregroundInfo(title0, 0)) }

        try {
            val streams = YouTubeRepository.resolve(url)
            val stream: Stream = if (mode == MODE_VIDEO) {
                streams.muxedVideo ?: return@withContext Result.failure(workDataOf(KEY_ERROR to "Nincs letoltheto video"))
            } else {
                streams.audio
            }
            val ext = stream.format?.suffix ?: if (mode == MODE_VIDEO) "mp4" else "m4a"
            val mime = stream.format?.mimeType ?: if (mode == MODE_VIDEO) "video/mp4" else "audio/mp4"

            val part = File(applicationContext.cacheDir, "dl_${mode}_${url.hashCode()}.part")
            val total = contentLength(stream)
            var pos = part.length()

            if (total <= 0) {
                // Ismeretlen meret: egyben toltjuk le, elolrol
                part.delete()
                FileOutputStream(part).use { out -> fetch(stream.content, out) }
            } else {
                FileOutputStream(part, true).use { out ->
                    while (pos < total) {
                        val end = minOf(pos + CHUNK - 1, total - 1)
                        pos += fetch(withRange(stream.content, pos, end), out)
                        val pct = (pos * 100 / total).toInt()
                        setProgress(workDataOf(KEY_PROGRESS to pct, KEY_TITLE to streams.title))
                        runCatching { setForeground(foregroundInfo(streams.title, pct)) }
                    }
                }
            }

            val fileName = safeName(streams.title) + "." + ext
            saveToMediaStore(part, fileName, mime, mode)
            part.delete()
            Result.success(workDataOf(KEY_TITLE to streams.title, KEY_FILE to fileName))
        } catch (e: IOException) {
            // Halozati hiba: rovid varakozas utan folytatja
            if (runAttemptCount < 5) Result.retry()
            else Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Halozati hiba")))
        } catch (e: Exception) {
            Result.failure(workDataOf(KEY_ERROR to (e.message ?: e.javaClass.simpleName)))
        }
    }

    private fun fetch(url: String, out: java.io.OutputStream): Long {
        val req = Request.Builder().url(url)
            .header("User-Agent", OkHttpDownloader.USER_AGENT).build()
        OkHttpDownloader.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("Ures valasz")
            return body.byteStream().copyTo(out)
        }
    }

    private fun contentLength(stream: Stream): Long {
        stream.itagItem?.contentLength?.takeIf { it > 0 }?.let { return it }
        val req = Request.Builder().url(stream.content).head()
            .header("User-Agent", OkHttpDownloader.USER_AGENT).build()
        return OkHttpDownloader.instance.client.newCall(req).execute().use {
            it.header("Content-Length")?.toLongOrNull() ?: -1L
        }
    }

    private fun withRange(url: String, start: Long, end: Long): String {
        val sep = if (url.contains('?')) '&' else '?'
        return "$url${sep}range=$start-$end"
    }

    private fun saveToMediaStore(file: File, name: String, mime: String, mode: String) {
        val resolver = applicationContext.contentResolver
        val collection = if (mode == MODE_VIDEO)
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val folder = if (mode == MODE_VIDEO) "Movies/Ompoly-Tecso 3" else "Music/Ompoly-Tecso 3"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Nem sikerult a fajlt letrehozni")
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }

    private fun safeName(s: String) =
        s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(120).ifEmpty { "letoltes" }

    private fun foregroundInfo(title: String, pct: Int): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Letöltések", NotificationManager.IMPORTANCE_LOW)
        )
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title.ifEmpty { "Letöltés" })
            .setProgress(100, pct, pct == 0)
            .setOngoing(true)
            .build()
        return ForegroundInfo(id.hashCode(), n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    companion object {
        const val TAG = "download"
        const val MODE_AUDIO = "audio"
        const val MODE_VIDEO = "video"
        const val KEY_URL = "url"
        const val KEY_MODE = "mode"
        const val KEY_TITLE = "title"
        const val KEY_PROGRESS = "progress"
        const val KEY_FILE = "file"
        const val KEY_ERROR = "error"
        private const val CHANNEL = "downloads"
        private const val CHUNK = 5L * 1024 * 1024

        fun enqueue(ctx: Context, url: String, title: String, mode: String) {
            val req = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(KEY_URL to url, KEY_MODE to mode, KEY_TITLE to title))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .addTag(TAG)
                .addTag("title:$title")
                .addTag("mode:$mode")
                .build()
            WorkManager.getInstance(ctx)
                .enqueueUniqueWork("dl_${mode}_${url.hashCode()}", ExistingWorkPolicy.KEEP, req)
        }
    }
}

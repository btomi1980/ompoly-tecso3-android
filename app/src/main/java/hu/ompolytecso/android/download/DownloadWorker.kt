package hu.ompolytecso.android.download

import hu.ompolytecso.android.i18n.tr

import android.util.Log
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMuxer
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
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
import hu.ompolytecso.android.data.Settings
import hu.ompolytecso.android.data.YouTubeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.Stream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Letoltes darabokban (range parameterrel, igy a YouTube nem lassitja),
 * megszakadas utan a .part fajl vegetol folytatja.
 *
 * A YouTube a hangot DASH-darabolt MP4-ben adja, amit sok lejatszo nem nyit meg,
 * a jobb minosegu videot pedig kulon kep- es hangsavban. Ezert letoltes utan
 * a Media3 Transformer szabvanyos M4A/MP4 fajlt keszit beloluk.
 */
@OptIn(UnstableApi::class)
class DownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    private var title = ""
    private var phase = PHASE_DOWNLOAD
    private val mode get() = inputData.getString(KEY_MODE) ?: MODE_AUDIO

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        title = inputData.getString(KEY_TITLE) ?: ""
        val key = "${mode}_${url.hashCode()}"

        runCatching { setForeground(foregroundInfo(0)) }

        try {
            val streams = YouTubeRepository.resolve(url, Settings.current.downloadMaxHeight)
            title = streams.title
            val cache = applicationContext.cacheDir
            val out: File
            val fileName: String
            var savedUri = ""
            var savedMime = ""

            if (mode == MODE_VIDEO) {
                val video = streams.downloadVideo
                    ?: return@withContext fail(tr("Ehhez a számhoz nincs letölthető videó"))
                val vLen = contentLength(video)
                val aLen = contentLength(streams.audio)
                val total = (vLen.coerceAtLeast(1) + aLen.coerceAtLeast(1)).toDouble()
                val vPart = File(cache, "dl_${key}_v.part")
                val aPart = File(cache, "dl_${key}_a.part")
                // 1. szakasz: letoltes (kep + hang egyutt) 0-100%
                download(video, vLen, vPart) { done -> report((done / total * 100).toInt()) }
                download(streams.audio, aLen, aPart) { done -> report(((vLen + done) / total * 100).toInt()) }
                report(100)
                // 2. szakasz: osszefuzes ujra 0-rol
                phase = PHASE_CONVERT
                report(0)
                out = File(cache, "dl_${key}.mp4")
                // Elsodlegesen az Android sajat MP4-iroja (pontos hangidozites); ha a telefon
                // nem fogadja a formatumot (pl. VP9/AV1), vagy a hang nem AAC, a Media3 Transformer
                val merged = streams.audio.format == MediaFormat.M4A && try {
                    Mp4Merger.merge(vPart, aPart, out, { f -> progressAsync((f * 100).toInt()) }, { isStopped })
                    true
                } catch (e: Mp4Merger.UnsupportedException) {
                    Log.w(TAG, "MediaMuxer nem fogadta, tartalek: Transformer", e)
                    out.delete()
                    false
                }
                if (!merged) transform(
                    listOf(
                        EditedMediaItemSequence(
                            listOf(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(vPart))).setRemoveAudio(true).build())
                        ),
                        EditedMediaItemSequence(
                            listOf(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(aPart))).setRemoveVideo(true).build())
                        )
                    ),
                    out, 0, 100,
                    // Kep: ujrakodolas nelkul, csak atmasolva (ket bemenetnel a Media3 alapbol ujrakodolna)
                    transmuxVideo = true,
                    // Hang: az AAC-t (M4A) is csak atmasoljuk, mas formatumot AAC-re alakitunk
                    transmuxAudio = streams.audio.format == MediaFormat.M4A
                )
                vPart.delete(); aPart.delete()
                fileName = safeName(title) + ".mp4"
                savedUri = saveToMediaStore(out, fileName, "video/mp4", mode); savedMime = "video/mp4"
            } else {
                val aLen = contentLength(streams.audio)
                val aPart = File(cache, "dl_${key}_a.part")
                download(streams.audio, aLen, aPart) { done ->
                    report(if (aLen > 0) (done * 100 / aLen).toInt() else 0)
                }
                report(100)
                // 2. szakasz: atalakitas MP3-ra ujra 0-rol (a csomagolas es a borito az elejen)
                phase = PHASE_CONVERT
                report(0)
                // 1. DASH-darabolt hang -> szabvanyos M4A (a dekodolo ezt biztosan olvassa)
                val m4a = File(cache, "dl_${key}.m4a")
                transform(
                    listOf(
                        EditedMediaItemSequence(
                            listOf(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(aPart))).build())
                        )
                    ),
                    m4a, 0, 5
                )
                aPart.delete()
                report(5)
                // 2. M4A -> MP3 (LAME, a beallitott bitrataval), cimmel, eloadoval, boritokeppel
                out = File(cache, "dl_${key}.mp3")
                val cover = runCatching { coverJpeg(streams.thumbnail) }.getOrNull()
                var last = -1
                Mp3Converter.convert(m4a, out, title, streams.uploader, cover, Settings.current.mp3Bitrate, url) { f ->
                    val p = 5 + (f * 95).toInt()
                    if (p != last) { last = p; progressAsync(p) }
                }
                m4a.delete()
                fileName = safeName(title) + ".mp3"
                savedUri = saveToMediaStore(out, fileName, "audio/mpeg", mode); savedMime = "audio/mpeg"
            }
            out.delete()
            Result.success(workDataOf(KEY_TITLE to title, KEY_FILE to fileName, KEY_URI to savedUri, KEY_MIME to savedMime))
        } catch (e: IOException) {
            // Halozati hiba: rovid varakozas utan ott folytatja, ahol abbamaradt
            if (runAttemptCount < 5) Result.retry()
            else if (hu.ompolytecso.android.data.NoInternet.isCause(e)) { hu.ompolytecso.android.data.NoInternet.show(); fail(tr("Nincs internetkapcsolat")) }
            else { offerReport(url, e); fail(e.message ?: tr("Hálózati hiba")) }
        } catch (e: Exception) {
            offerReport(url, e)
            fail(hu.ompolytecso.android.data.knownReason(e) ?: e.message ?: e.javaClass.simpleName)
        }
    }

    private fun fail(msg: String) = Result.failure(workDataOf(KEY_ERROR to msg))

    /** Hibajelentes-ajanlat a sikertelen letoltesrol. */
    private fun offerReport(url: String, e: Throwable) {
        if (hu.ompolytecso.android.data.knownReason(e) != null) return      // nem programhiba
        val chain = generateSequence(e) { it.cause }.take(4)
            .joinToString(" <- ") { "${it.javaClass.simpleName}: ${it.message?.take(300)}" }
        hu.ompolytecso.android.data.ErrorReports.offer(
            "android-download", tr("Nem sikerült a letöltés"),
            mapOf("url" to url, "mode" to (inputData.getString(KEY_MODE) ?: "-"), "error" to chain)
        )
    }

    private suspend fun report(pct: Int) {
        val p = pct.coerceIn(0, 100)
        setProgress(workDataOf(KEY_PROGRESS to p, KEY_TITLE to title, KEY_PHASE to phase))
        runCatching { setForeground(foregroundInfo(p)) }
    }

    private fun progressAsync(pct: Int) {
        setProgressAsync(workDataOf(KEY_PROGRESS to pct.coerceIn(0, 100), KEY_TITLE to title, KEY_PHASE to phase))
    }

    /** A YouTube-bélyegkép JPEG-ként (max. 720 px széles), az MP3 borítójához. */
    private fun coverJpeg(url: String?): ByteArray? {
        if (url == null) return null
        val req = Request.Builder().url(url).header("User-Agent", OkHttpDownloader.USER_AGENT).build()
        val bytes = OkHttpDownloader.instance.client.newCall(req).execute().use { it.body?.bytes() } ?: return null
        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val scaled = if (bmp.width > 720)
            android.graphics.Bitmap.createScaledBitmap(bmp, 720, bmp.height * 720 / bmp.width, true) else bmp
        return java.io.ByteArrayOutputStream().also {
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
    }

    /** Egy stream letoltese a .part fajlba, folytatassal. */
    private suspend fun download(stream: Stream, total: Long, part: File, onProgress: suspend (Long) -> Unit) {
        if (total <= 0) {
            part.delete()
            FileOutputStream(part).use { fetch(stream.content, it) }
            return
        }
        if (part.length() > total) part.delete()
        var pos = part.length()
        FileOutputStream(part, true).use { out ->
            while (pos < total) {
                val end = minOf(pos + CHUNK - 1, total - 1)
                pos += fetch(withRange(stream.content, pos, end), out)
                onProgress(pos)
            }
        }
    }

    /** Szabvanyos M4A/MP4 keszitese (fo szalon kell inditani). */
    private suspend fun transform(
        sequences: List<EditedMediaItemSequence>,
        out: File,
        from: Int,
        to: Int,
        transmuxVideo: Boolean = false,
        transmuxAudio: Boolean = false
    ) {
        out.delete()
        withContext(Dispatchers.Main) {
            var transformerRef: Transformer? = null
            // Az atalakitas allapotat negyed masodpercenkent kiolvassuk: a szamlalo folyamatosan lep
            val poll = launch {
                val holder = ProgressHolder()
                while (true) {
                    delay(250)
                    val t = transformerRef ?: continue
                    if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        report(from + (to - from) * holder.progress / 100)
                    }
                }
            }
            try {
            suspendCancellableCoroutine { cont ->
                val transformer = Transformer.Builder(applicationContext)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    // Sajat MP4-iro: a 4K-s VP9/AV1 kepet is be tudja tenni MP4-be (atmasolaskor)
                    .setMuxerFactory(InAppMuxer.Factory.Builder().build())
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            cont.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            cont.resumeWithException(
                                IllegalStateException(tr("Átalakítási hiba: {0}", exportException.errorCodeName), exportException)
                            )
                        }
                    })
                    .build()
                transformerRef = transformer
                transformer.start(
                    Composition.Builder(sequences)
                        .setTransmuxVideo(transmuxVideo)
                        .setTransmuxAudio(transmuxAudio)
                        .build(),
                    out.absolutePath
                )
                cont.invokeOnCancellation { transformer.cancel() }
            }
            } finally {
                poll.cancel()
            }
        }
    }

    private fun fetch(url: String, out: OutputStream): Long {
        val req = Request.Builder().url(url)
            .header("User-Agent", OkHttpDownloader.USER_AGENT).build()
        OkHttpDownloader.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException(tr("Üres válasz"))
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

    private fun saveToMediaStore(file: File, name: String, mime: String, mode: String): String {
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
        val uri = resolver.insert(collection, values) ?: throw IOException(tr("Nem sikerült a fájlt létrehozni"))
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri.toString()
    }

    private fun safeName(s: String) =
        s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(120).ifEmpty { "letoltes" }

    private fun foregroundInfo(pct: Int): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Letöltések"), NotificationManager.IMPORTANCE_LOW)
        )
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title.ifEmpty { tr("Letöltés") })
            .setContentText(
                when {
                    phase == PHASE_DOWNLOAD -> tr("Letöltés")
                    mode == MODE_VIDEO -> tr("Összefűzés")
                    else -> tr("Átalakítás MP3-ra")
                }
            )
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
        /** A futo szakasz: letoltes, majd atalakitas (MP3) / osszefuzes (MP4); mindketto 0-100% */
        const val KEY_PHASE = "phase"
        const val PHASE_DOWNLOAD = "download"
        const val PHASE_CONVERT = "convert"
        const val KEY_FILE = "file"
        const val KEY_ERROR = "error"
        const val KEY_URI = "uri"
        const val KEY_MIME = "mime"
        private const val CHANNEL = "downloads"
        private const val CHUNK = 5L * 1024 * 1024

        fun enqueue(ctx: Context, url: String, title: String, mode: String) {
            // Net nelkul a letoltes sorban var; errol szolunk
            if (!hu.ompolytecso.android.data.NoInternet.connected()) hu.ompolytecso.android.data.NoInternet.show()
            val req = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(KEY_URL to url, KEY_MODE to mode, KEY_TITLE to title))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .addTag(TAG)
                .addTag("title:$title")
                .addTag("mode:$mode")
                .addTag("url:$url")
                .build()
            // REPLACE: a korabbi, hibasan vegzodott letoltes ujraindithato
            WorkManager.getInstance(ctx)
                .enqueueUniqueWork("dl_${mode}_${url.hashCode()}", ExistingWorkPolicy.REPLACE, req)
        }
    }
}

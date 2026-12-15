package hu.ompolytecso.android.dj

import hu.ompolytecso.android.i18n.tr

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import hu.ompolytecso.android.data.OkHttpDownloader
import hu.ompolytecso.android.data.YouTubeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Egy sorba tett szam elokeszitese: YouTube-nal a hang letoltese (darabokban) es
 * szabvanyos M4A-va alakitasa, majd elemzes (BPM, hangnem, hangossag). Az elemzes
 * es a letoltott hang megmarad, igy masodszorra mar azonnal kesz.
 */
@OptIn(UnstableApi::class)
object DjPrep {
    private const val CHUNK = 2L * 1024 * 1024

    suspend fun prepare(ctx: Context, t: DjTrack) {
        val dir = DjCache.dir(ctx)
        when (val src = t.source) {
            is DjSource.YouTube -> {
                val m4a = File(dir, "yt_${src.url.hashCode()}.m4a")
                if (!m4a.exists() || m4a.length() == 0L) {
                    t.stage = tr("Letöltés")
                    val part = File(dir, "yt_${src.url.hashCode()}.part")
                    withContext(Dispatchers.IO) {
                        val streams = YouTubeRepository.resolve(src.url, 360)
                        val total = streams.audio.itagItem?.contentLength?.takeIf { it > 0 } ?: -1L
                        if (part.length() > total && total > 0) part.delete()
                        var pos = part.length()
                        FileOutputStream(part, true).use { out ->
                            if (total <= 0) {
                                fetch(streams.audio.content, out)
                            } else while (pos < total) {
                                val end = minOf(pos + CHUNK, total) - 1
                                val sep = if (streams.audio.content.contains('?')) '&' else '?'
                                pos += fetch("${streams.audio.content}${sep}range=$pos-$end", out)
                                t.progress = pos.toFloat() / total
                            }
                        }
                    }
                    t.stage = tr("Átalakítás")
                    remux(ctx, part, m4a)
                    part.delete()
                }
                DjCache.touch(m4a)
                t.localUri = Uri.fromFile(m4a)
                runCatching { DjCache.trim(ctx) }
            }
            is DjSource.Local -> t.localUri = src.uri
        }

        // elemzes (gyorsitotarbol, ha mar megvolt)
        val prefs = ctx.getSharedPreferences("dj_analysis", Context.MODE_PRIVATE)
        val cached = prefs.getString(t.cacheKey, null)?.let { runCatching { fromJson(it) }.getOrNull() }
        if (cached != null) {
            t.analysis = cached
            decodePcm(ctx, t)
            return
        }
        t.stage = tr("Elemzés")
        t.progress = 0f
        val a = withContext(Dispatchers.Default) {
            TrackAnalyzer.analyze(ctx, t.localUri!!) { p -> t.progress = p }
        }
        t.analysis = a
        prefs.edit().putString(t.cacheKey, toJson(a)).apply()
        decodePcm(ctx, t)
    }

    /** A teljes szam dekodolasa a gyorsitotarba (a deck ebbol jatszik, mintara pontosan). */
    private suspend fun decodePcm(ctx: Context, t: DjTrack) {
        val f = PcmCache.fileFor(ctx, t.cacheKey)
        if (!f.exists() || f.length() == 0L) {
            t.stage = tr("Előkészítés")
            t.progress = 0f
        }
        withContext(Dispatchers.IO) { PcmCache.ensure(ctx, t.localUri!!, f) { p -> t.progress = p } }
        t.pcmFile = f
        runCatching { DjCache.trim(ctx) }
    }

    private fun fetch(url: String, out: java.io.OutputStream): Long {
        val req = Request.Builder().url(url).header("User-Agent", OkHttpDownloader.USER_AGENT).build()
        OkHttpDownloader.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body!!.byteStream().copyTo(out)
        }
    }

    private suspend fun remux(ctx: Context, input: File, out: File) = withContext(Dispatchers.Main) {
        out.delete()
        suspendCancellableCoroutine { cont ->
            val tr = Transformer.Builder(ctx)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) = cont.resume(Unit)
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) =
                        cont.resumeWithException(IllegalStateException(tr("Átalakítási hiba: {0}", exportException.errorCodeName)))
                })
                .build()
            tr.start(
                Composition.Builder(listOf(EditedMediaItemSequence(listOf(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(input))).build())))).build(),
                out.absolutePath
            )
            cont.invokeOnCancellation { tr.cancel() }
        }
    }

    private fun toJson(a: TrackAnalysis) = JSONObject()
        .put("d", a.durationMs).put("bpm", a.bpm.toDouble()).put("k", a.keyIndex)
        .put("l", a.lufs.toDouble()).put("s", a.startMs).put("e", a.endMs)
        .put("bo", a.beatOffsetMs).put("v", 2).toString()

    private fun fromJson(s: String): TrackAnalysis {
        val o = JSONObject(s)
        // a regi (utemracs nelkuli) elemzest ujraszamoljuk
        require(o.optInt("v", 1) >= 2)
        val k = o.getInt("k")
        return TrackAnalysis(
            o.getLong("d"), o.getDouble("bpm").toFloat(),
            if (k >= 0) TrackAnalyzer.KEY_NAMES[k] else "", if (k >= 0) TrackAnalyzer.CAMELOT[k] else "", k,
            o.getDouble("l").toFloat(), o.getLong("s"), o.getLong("e"), o.getDouble("bo")
        )
    }
}

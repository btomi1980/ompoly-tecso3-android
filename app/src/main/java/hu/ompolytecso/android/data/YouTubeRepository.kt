package hu.ompolytecso.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import com.yausername.youtubedl_android.mapper.VideoFormat
import org.schabi.newpipe.extractor.services.youtube.ItagItem
import com.yausername.youtubedl_android.mapper.VideoInfo as YtVideoInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream

/** Egy keresesi talalat. */
data class SearchHit(
    val url: String,
    val title: String,
    val uploader: String,
    val durationSec: Long,
    val thumbnail: String?
)

/** Lejatszashoz/letolteshez kivalasztott streamek. */
/** Stream-lejatszashoz: hang-link (vagy hangot is tartalmazo, egybesutott video) + kulon kep-link. */
data class PlaybackStreams(
    val title: String, val uploader: String, val thumbnail: String?,
    val audioUrl: String, val videoUrl: String?,
    /** true: az audioUrl egy HLS-lejatszasi lista (kep + hang egyutt). */
    val hls: Boolean = false
)

data class ResolvedStreams(
    val title: String,
    val uploader: String,
    val thumbnail: String?,
    val audio: AudioStream,
    /** Csak-kep stream (a hanggal futas kozben osszefuzve). */
    val videoOnly: VideoStream?,
    /** Csak-kep stream letolteshez (4K-ig); a hanggal MP4-be fuzzuk. */
    val downloadVideo: VideoStream?
)

object YouTubeRepository {

    private fun codecRank(codec: String?): Int = when {
        codec == null -> 3
        codec.startsWith("avc1") -> 0
        codec.startsWith("vp9") || codec.startsWith("vp09") -> 1
        codec.startsWith("av01") -> 2
        else -> 3
    }

    private val service get() = ServiceList.YouTube

    suspend fun search(query: String, limit: Int = 20): List<SearchHit> = withContext(Dispatchers.IO) {
        val handler = service.searchQHFactory.fromQuery(query, listOf("videos"), "")
        val extractor = service.getSearchExtractor(handler)
        extractor.fetchPage()
        val items = ArrayList<StreamInfoItem>()
        var page = extractor.initialPage
        items += page.items.filterIsInstance<StreamInfoItem>()
        // Tovabbi oldalak, amig a beallitott talalatszam meg nincs meg
        while (items.size < limit && page.hasNextPage()) {
            page = extractor.getPage(page.nextPage)
            items += page.items.filterIsInstance<StreamInfoItem>()
        }
        items.distinctBy { it.url }.take(limit)
            .map {
                SearchHit(
                    url = it.url,
                    title = it.name,
                    uploader = it.uploaderName ?: "",
                    durationSec = it.duration,
                    thumbnail = it.thumbnails.maxByOrNull { img -> img.height }?.url
                )
            }
    }

    /**
     * (2026-12-18) Ha a szovegben YouTube-videolink van (youtube.com/watch, youtu.be,
     * shorts, m./music.youtube.com), visszaadja a videot egyseges alakban; kulonben null.
     */
    fun youtubeVideoUrl(text: String): String? {
        val candidate = Regex("""https?://\S+""").find(text.trim())?.value?.trimEnd('.', ',', ')', ']', '"', '\'')
            ?: text.trim().takeIf { Regex("""^(www\.|m\.|music\.)?(youtube\.com|youtu\.be)/\S+""").matches(it) }?.let { "https://$it" }
            ?: return null
        val factory = service.streamLHFactory
        return runCatching { if (factory.acceptUrl(candidate)) factory.getUrl(factory.getId(candidate)) else null }.getOrNull()
    }

    /** Egyetlen video adatai a talalati kartyahoz (megosztott vagy beillesztett link). */
    suspend fun hitFromUrl(url: String): SearchHit = withContext(Dispatchers.IO) {
        val info = StreamInfo.getInfo(service, url)
        SearchHit(
            url = info.url,
            title = info.name,
            uploader = info.uploaderName ?: "",
            durationSec = info.duration,
            thumbnail = info.thumbnails.maxByOrNull { it.height }?.url
        )
    }

    /** A NewPipe altal adott lejatszhato streamek. */
    private class Source(
        val title: String, val uploader: String, val thumbnail: String?,
        val audios: List<AudioStream>, val videoOnly: List<VideoStream>, val muxed: List<VideoStream>
    )

    private fun newPipe(url: String): Pair<Source?, Throwable?> = try {
        val info = StreamInfo.getInfo(service, url)
        Source(
            info.name, info.uploaderName ?: "", info.thumbnails.maxByOrNull { it.height }?.url,
            info.audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP },
            info.videoOnlyStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP },
            info.videoStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        ) to null
    } catch (e: Exception) {
        null to e
    }

    private fun isNewPipeAge(t: Throwable?) =
        generateSequence(t) { it.cause }.any { it.javaClass.simpleName == "AgeRestrictedContentException" }

    /**
     * Elobb a NewPipe (gyors); ha a YouTube elutasitja, vagy nincs hasznalhato sav, a yt-dlp
     * (ugyanaz, mint a PC-n), ami a formatumot maga valasztja ki. Korhatáros videonal, ha a
     * felhasznalo bejelentkezett, a yt-dlp meg egyszer a sutivel. Ha semmi sem sikerul, a NewPipe
     * eredeti hibaja megy tovabb (abbol latszik az ok: korhataros, privat stb.).
     */
    private fun <T : Any> withFallback(
        url: String, viaNewPipe: (Source) -> T?, viaYtDlp: (java.io.File?) -> T, skipNewPipe: Boolean = false
    ): T {
        val (src, first) = if (skipNewPipe) null to null else newPipe(url)
        if (src != null) viaNewPipe(src)?.let { return it }
        // Net nelkul a yt-dlp is csak idot veszitene
        if (NoInternet.isCause(first)) throw NoInternet.OfflineException(first)
        hu.ompolytecso.android.player.StreamLoading.backup(url)
        // A NewPipe mar jelezte, hogy korhatáros, es van bejelentkezes: egybol a sutivel
        // (a suti nelkuli yt-dlp-probalkozas ugyis elbukna, csak 10-20 mp-et veszitenenk)
        if (isNewPipeAge(first) && YouTubeAuth.loggedIn.value) {
            try {
                return YouTubeAuth.withCookieFile { viaYtDlp(it) } ?: throw YouTubeAuth.LoginFailedException(first)
            } catch (le: YouTubeAuth.LoginFailedException) {
                throw le
            } catch (e2: Exception) {
                android.util.Log.w("YouTubeRepository", "yt-dlp bejelentkezve sem sikerult", e2)
                throw YouTubeAuth.LoginFailedException(e2)
            }
        }
        try {
            return viaYtDlp(null)
        } catch (e: Exception) {
            android.util.Log.w("YouTubeRepository", "yt-dlp tartalek sem sikerult", e)
            if (YtDlp.isAgeRestricted(e) || isNewPipeAge(first)) {
                if (YouTubeAuth.loggedIn.value) {
                    try {
                        return YouTubeAuth.withCookieFile { viaYtDlp(it) } ?: throw YouTubeAuth.LoginFailedException(e)
                    } catch (le: YouTubeAuth.LoginFailedException) {
                        throw le
                    } catch (e2: Exception) {
                        android.util.Log.w("YouTubeRepository", "yt-dlp bejelentkezve sem sikerult", e2)
                        throw YouTubeAuth.LoginFailedException(e2)
                    }
                }
                YouTubeAuth.showPrompt()
                throw (first?.takeIf { isNewPipeAge(it) } ?: AgeRestrictedException(e))
            }
            throw (first ?: e)
        }
    }

    /** Korhatáros videó (a yt-dlp jelezte); a PlaybackService neve alapjan ismeri fel. */
    class AgeRestrictedException(cause: Throwable) : Exception("Age-restricted video", cause)

    // ---------------------------------------------------------------- yt-dlp: a formatumot o valasztja

    private fun VideoFormat.hasV() = vcodec != null && vcodec != "none"
    private fun VideoFormat.hasA() = acodec != null && acodec != "none"
    private fun VideoFormat.isHls() = manifestUrl != null || (url ?: "").let { ".m3u8" in it || "/hls_playlist/" in it }

    /** A yt-dlp formatumvalasztasa (-f): a kivalasztott sav(ok) es a videoadatok. */
    private fun ytPick(url: String, cookies: java.io.File?, format: String): Pair<YtVideoInfo, List<VideoFormat>> {
        val info = YtDlp.info(url, cookies, format)
        val chosen = info.requestedFormats?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(info.formats?.firstOrNull { it.formatId == info.formatId })
        android.util.Log.i(
            "YouTubeRepository",
            "yt-dlp valasztas [$format]: " + chosen.joinToString { "${it.formatId} ${it.ext} ${it.height}p v=${it.vcodec} a=${it.acodec}${if (it.isHls()) " HLS" else ""}" } +
                if (cookies != null) " (bejelentkezve)" else ""
        )
        if (chosen.isEmpty() || chosen.any { it.url == null }) error("Nem talalhato lejatszhato hangsav")
        return info to chosen
    }

    private fun ytPlayback(url: String, cookies: java.io.File?, maxH: Int, video: Boolean): PlaybackStreams {
        val format = if (video)
            "(bv[height<=$maxH][protocol^=http]+ba[protocol^=http])/b[height<=$maxH][protocol^=http]/b[height<=$maxH]/b"
        else "ba[protocol^=http]/b[protocol^=http]/b"
        val (info, chosen) = ytPick(url, cookies, format)
        val title = info.title ?: ""
        val uploader = info.uploader ?: ""
        if (chosen.size >= 2) {
            val v = chosen.firstOrNull { it.hasV() }
            val a = chosen.firstOrNull { it !== v && it.hasA() } ?: chosen.first { it !== v }
            return PlaybackStreams(title, uploader, info.thumbnail, a.url!!, v?.url)
        }
        val one = chosen.first()
        return PlaybackStreams(title, uploader, info.thumbnail, one.url!!, null, hls = one.isHls())
    }

    /** A yt-dlp altal valasztott sav a letolto (NewPipe-stream) formajaban. */
    private fun ytItag(f: VideoFormat): ItagItem? {
        val itag = f.formatId?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
        val item = if (itag > 0 && ItagItem.isSupported(itag)) ItagItem.getItag(itag) else {
            val fmt = when (f.ext) {
                "m4a" -> MediaFormat.M4A
                "mp4" -> if (f.hasV()) MediaFormat.MPEG_4 else MediaFormat.M4A
                "webm" -> if (f.hasV()) MediaFormat.WEBM else MediaFormat.WEBMA
                else -> return null
            }
            if (f.hasV()) ItagItem(itag, if (f.hasA()) ItagItem.ItagType.VIDEO else ItagItem.ItagType.VIDEO_ONLY, fmt, "${f.height}p", if (f.fps > 0) f.fps else 30)
            else ItagItem(itag, ItagItem.ItagType.AUDIO, fmt, if (f.abr > 0) f.abr else 128)
        }
        if (f.height > 0) item.setHeight(f.height)
        if (f.width > 0) item.setWidth(f.width)
        if (f.tbr > 0) item.setBitrate(f.tbr * 1000)
        (if (f.hasV()) f.vcodec else f.acodec)?.let { item.setCodec(it) }
        val size = if (f.fileSize > 0) f.fileSize else f.fileSizeApproximate
        if (size > 0) item.setContentLength(size)
        return item
    }

    private fun ytResolved(url: String, cookies: java.io.File?, maxH: Int): ResolvedStreams {
        // Kep: H.264 elonyben (regebbi telefonon is lejatszhato); hang: M4A elonyben (MP3-hoz)
        val both = "(bv[height<=$maxH][vcodec^=avc1][protocol^=http]/bv[height<=$maxH][protocol^=http])+" +
            "(ba[ext=m4a][protocol^=http]/ba[protocol^=http])"
        val audioOnly = "ba[ext=m4a][protocol^=http]/ba[protocol^=http]"
        val (info, chosen) = try {
            ytPick(url, cookies, both)
        } catch (e: Exception) {
            if (YtDlp.isAgeRestricted(e)) throw e
            ytPick(url, cookies, audioOnly)
        }
        val aFmt = chosen.firstOrNull { it.hasA() && !it.hasV() } ?: error("Nem talalhato lejatszhato hangsav")
        val aItem = ytItag(aFmt) ?: error("Nem talalhato lejatszhato hangsav")
        val audio = AudioStream.Builder()
            .setId(aFmt.formatId ?: "a").setContent(aFmt.url!!, true).setMediaFormat(aItem.mediaFormat)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAverageBitrate(if (aFmt.abr > 0) aFmt.abr else aItem.averageBitrate)
            .setItagItem(aItem).build()
        val video = chosen.firstOrNull { it.hasV() && !it.hasA() }?.let { vf ->
            ytItag(vf)?.let { item ->
                VideoStream.Builder()
                    .setId(vf.formatId ?: "v").setContent(vf.url!!, true).setMediaFormat(item.mediaFormat)
                    .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP).setIsVideoOnly(true)
                    .setResolution("${vf.height}p").setItagItem(item).build()
            }
        }
        return ResolvedStreams(info.title ?: "", info.uploader ?: "", info.thumbnail, audio, video, video)
    }

    // ---------------------------------------------------------------- NewPipe-valasztas

    private fun pickAudio(src: Source): AudioStream? =
        src.audios.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
            ?: src.audios.maxByOrNull { it.averageBitrate }

    private fun playbackFromSource(src: Source, maxH: Int, video: Boolean): PlaybackStreams? {
        val audio = pickAudio(src)
        if (audio != null) {
            val videoOnly = if (!video) null else src.videoOnly
                .filter { it.height in 1..maxH }
                .sortedWith(compareByDescending<VideoStream> { it.height }.thenBy { if (it.format == MediaFormat.MPEG_4) 0 else 1 })
                .firstOrNull()
            // Videonal kep nelkul inkabb a yt-dlp (az talalhat kepet)
            if (video && videoOnly == null && src.videoOnly.isEmpty() && src.muxed.isEmpty()) return null
            android.util.Log.i(
                "YouTubeRepository",
                "NewPipe valasztas: hang ${audio.format?.suffix} ${audio.averageBitrate}kbps, kep ${videoOnly?.let { "${it.height}p ${it.codec}" } ?: "nincs"}"
            )
            return PlaybackStreams(src.title, src.uploader, src.thumbnail, audio.content, videoOnly?.content)
        }
        val muxed = src.muxed
            .sortedWith(compareByDescending<VideoStream> { if (it.height <= maxH) it.height else 0 }.thenBy { if (it.format == MediaFormat.MPEG_4) 0 else 1 })
            .firstOrNull() ?: return null
        return PlaybackStreams(src.title, src.uploader, src.thumbnail, muxed.content, null)
    }

    /**
     * Stream-lejatszashoz. Ha nincs kulon (progressziv) hangsav, a hangot is tartalmazo
     * egybesutott videot jatssza. Blokkolo: hatter-szalrol.
     */
    fun resolvePlayback(url: String, maxVideoHeight: Int, video: Boolean, forceYtDlp: Boolean = false): PlaybackStreams =
        withFallback(
            url, { playbackFromSource(it, maxVideoHeight, video) }, { c -> ytPlayback(url, c, maxVideoHeight, video) },
            skipNewPipe = forceYtDlp
        )

    /** Letolteshez es a DJ-hez. Blokkolo hivas: hatter-szalrol hivando. */
    fun resolve(url: String, maxVideoHeight: Int = 1080): ResolvedStreams =
        withFallback(url, { src -> resolvedFromSource(src, maxVideoHeight) }, { c -> ytResolved(url, c, maxVideoHeight) })

    private fun resolvedFromSource(src: Source, maxVideoHeight: Int): ResolvedStreams? {
        val audio = pickAudio(src) ?: return null

        val videoOnly = src.videoOnly
            .filter { it.height in 1..maxVideoHeight }
            .sortedWith(compareByDescending<VideoStream> { it.height }.thenBy { if (it.format == MediaFormat.MPEG_4) 0 else 1 })
            .firstOrNull()

        // Letolteshez: a legnagyobb felbontas a hataron belul; azonos felbontasnal
        // H.264 > VP9 > AV1 (1080p folott a YouTube csak VP9/AV1 kepet ad)
        val downloadVideo = src.videoOnly
            .filter { it.height in 1..maxVideoHeight }
            .sortedWith(compareByDescending<VideoStream> { it.height }.thenBy { codecRank(it.codec) }.thenByDescending { it.bitrate })
            .firstOrNull()

        return ResolvedStreams(
            title = src.title,
            uploader = src.uploader,
            thumbnail = src.thumbnail,
            audio = audio,
            videoOnly = videoOnly,
            downloadVideo = downloadVideo
        )
    }
}

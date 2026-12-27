package hu.ompolytecso.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.services.youtube.ItagItem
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

    /** A lejatszhato streamek egy videohoz, akarmelyik motor adta. */
    private class Source(
        val title: String, val uploader: String, val thumbnail: String?,
        val audios: List<AudioStream>, val videoOnly: List<VideoStream>, val muxed: List<VideoStream>,
        /** HLS (darabolt) kep+hang streamek a yt-dlp-tol: magassag -> lista-link. */
        val hls: List<Pair<Int, String>> = emptyList()
    ) {
        val playable get() = audios.isNotEmpty() || muxed.isNotEmpty() || hls.isNotEmpty()
    }

    /**
     * Elobb a NewPipe (gyors); ha a YouTube elutasitja, vagy nincs lejatszhato sav, a yt-dlp
     * (ugyanaz, mint a PC-n). Ha a yt-dlp sem boldogul, a NewPipe eredeti hibaja megy tovabb
     * (abbol latszik az ok: korhataros, privat stb.).
     */
    private fun load(url: String): Source {
        val first: Throwable? = try {
            val info = StreamInfo.getInfo(service, url)
            val src = Source(
                info.name, info.uploaderName ?: "", info.thumbnails.maxByOrNull { it.height }?.url,
                info.audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP },
                info.videoOnlyStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP },
                info.videoStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            )
            if (src.playable) return src
            null
        } catch (e: Exception) { e }
        hu.ompolytecso.android.player.StreamLoading.backup(url)
        return try {
            fromYtDlp(url).also { if (!it.playable) error("Nem talalhato lejatszhato hangsav") }
        } catch (e: Exception) {
            android.util.Log.w("YouTubeRepository", "yt-dlp tartalek sem sikerult", e)
            val age = YtDlp.isAgeRestricted(e) ||
                generateSequence(first) { it.cause }.any { it.javaClass.simpleName == "AgeRestrictedContentException" }
            if (age) {
                // Korhatáros: a felhasznalo YouTube-fiokjaval (ha bejelentkezett) meg egyszer
                if (YouTubeAuth.loggedIn.value) {
                    try {
                        return YouTubeAuth.withCookieFile { fromYtDlp(url, it) }
                            ?.takeIf { it.playable } ?: throw YouTubeAuth.LoginFailedException(e)
                    } catch (le: YouTubeAuth.LoginFailedException) {
                        throw le
                    } catch (e2: Exception) {
                        throw YouTubeAuth.LoginFailedException(e2)
                    }
                }
                YouTubeAuth.showPrompt()
                throw (first?.takeIf { f -> generateSequence(f) { it.cause }.any { it.javaClass.simpleName == "AgeRestrictedContentException" } }
                    ?: AgeRestrictedException(e))
            }
            throw (first ?: e)
        }
    }

    /** Korhatáros videó (a yt-dlp jelezte); a PlaybackService neve alapjan ismeri fel. */
    class AgeRestrictedException(cause: Throwable) : Exception("Age-restricted video", cause)

    /** A yt-dlp formatumait NewPipe-streamekke alakitjuk, igy a lejatszo es a letoltes valtozatlan. */
    private fun fromYtDlp(url: String, cookies: java.io.File? = null): Source {
        val info = YtDlp.info(url, cookies)
        val audios = mutableListOf<AudioStream>()
        val videoOnly = mutableListOf<VideoStream>()
        val muxed = mutableListOf<VideoStream>()
        val hls = mutableListOf<Pair<Int, String>>()
        for (f in info.formats.orEmpty()) {
            val link = f.url ?: continue
            if (!link.startsWith("http")) continue
            val hasV = f.vcodec != null && f.vcodec != "none"
            if (f.manifestUrl != null || link.contains(".m3u8") || link.contains("/hls_playlist/")) {
                // Darabolt (HLS) stream: a YouTube-nal kep es hang egyutt; csak lejatszashoz
                if (hasV && f.height > 0) hls += f.height to link
                continue
            }
            val itag = f.formatId?.takeWhile { it.isDigit() }?.toIntOrNull() ?: continue
            val hasVideo = f.vcodec != null && f.vcodec != "none"
            val hasAudio = f.acodec != null && f.acodec != "none"
            // A NewPipe ismert itag-listaja csak a formatumot adja; a meretet (magassag!) a yt-dlp-bol
            // toltjuk ki, kulonben a kepsav 0 magassagu lenne es a valasztas kiszurne. Ismeretlen itag: sajat elem.
            val item = if (ItagItem.isSupported(itag)) ItagItem.getItag(itag) else {
                val fmt = when (f.ext) {
                    "m4a" -> MediaFormat.M4A
                    "mp4" -> if (hasVideo) MediaFormat.MPEG_4 else MediaFormat.M4A
                    "webm" -> if (hasVideo) MediaFormat.WEBM else MediaFormat.WEBMA
                    else -> null
                } ?: continue
                val type = when {
                    hasVideo && hasAudio -> ItagItem.ItagType.VIDEO
                    hasVideo -> ItagItem.ItagType.VIDEO_ONLY
                    else -> ItagItem.ItagType.AUDIO
                }
                if (hasVideo) ItagItem(itag, type, fmt, "${f.height}p", if (f.fps > 0) f.fps else 30)
                else ItagItem(itag, type, fmt, if (f.abr > 0) f.abr else 128)
            }
            if (f.height > 0) item.setHeight(f.height)
            if (f.width > 0) item.setWidth(f.width)
            if (f.tbr > 0) item.setBitrate(f.tbr * 1000)
            if (hasVideo) f.vcodec?.let { item.setCodec(it) } else f.acodec?.let { item.setCodec(it) }
            val size = if (f.fileSize > 0) f.fileSize else f.fileSizeApproximate
            if (size > 0) item.setContentLength(size)
            when {
                hasAudio && !hasVideo -> audios += AudioStream.Builder()
                    .setId(f.formatId!!).setContent(link, true).setMediaFormat(item.mediaFormat)
                    .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
                    .setAverageBitrate(if (f.abr > 0) f.abr else item.averageBitrate)
                    .setItagItem(item).build()
                hasVideo -> {
                    val v = VideoStream.Builder()
                        .setId(f.formatId!!).setContent(link, true).setMediaFormat(item.mediaFormat)
                        .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
                        .setIsVideoOnly(!hasAudio)
                        .setResolution(if (f.height > 0) "${f.height}p" else item.resolutionString ?: "")
                        .setItagItem(item).build()
                    if (hasAudio) muxed += v else videoOnly += v
                }
            }
        }
        android.util.Log.i(
            "YouTubeRepository",
            "yt-dlp: ${info.formats?.size ?: 0} formatum -> hang ${audios.size}, kep ${videoOnly.map { it.height }}, " +
                "egyben ${muxed.map { it.height }}, HLS ${hls.map { it.first }}" + if (cookies != null) " (bejelentkezve)" else ""
        )
        return Source(info.title ?: "", info.uploader ?: "", info.thumbnail, audios, videoOnly, muxed, hls)
    }

    private fun pickAudio(src: Source): AudioStream? =
        src.audios.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
            ?: src.audios.maxByOrNull { it.averageBitrate }

    /**
     * Stream-lejatszashoz. Ha nincs kulon (progressziv) hangsav, a hangot is tartalmazo
     * egybesutott videot jatssza (gyengebb minoseg, de szol). Blokkolo: hatter-szalrol.
     */
    fun resolvePlayback(url: String, maxVideoHeight: Int, video: Boolean): PlaybackStreams {
        val src = load(url)
        val audio = pickAudio(src)
        if (audio != null) {
            val videoOnly = if (!video) null else src.videoOnly
                .filter { it.height in 1..maxVideoHeight }
                .sortedWith(compareByDescending<VideoStream> { it.height }.thenBy { if (it.format == MediaFormat.MPEG_4) 0 else 1 })
                .firstOrNull()
            if (video && videoOnly == null) bestHls(src, maxVideoHeight)?.let { link ->
                // Nincs egyben letoltheto kep (gyakori a yt-dlp-nel): a HLS-listat jatsszuk, abban hang is van
                return PlaybackStreams(src.title, src.uploader, src.thumbnail, link, null, hls = true)
            }
            return PlaybackStreams(src.title, src.uploader, src.thumbnail, audio.content, videoOnly?.content)
        }
        if (video && src.muxed.isEmpty()) bestHls(src, maxVideoHeight)?.let { link ->
            return PlaybackStreams(src.title, src.uploader, src.thumbnail, link, null, hls = true)
        }
        val muxed = src.muxed
            .sortedWith(compareByDescending<VideoStream> { if (it.height <= maxVideoHeight) it.height else 0 }.thenBy { if (it.format == MediaFormat.MPEG_4) 0 else 1 })
            .firstOrNull() ?: error("Nem talalhato lejatszhato hangsav")
        return PlaybackStreams(src.title, src.uploader, src.thumbnail, muxed.content, null)
    }

    private fun bestHls(src: Source, maxVideoHeight: Int): String? =
        src.hls.filter { it.first <= maxVideoHeight }.maxByOrNull { it.first }?.second
            ?: src.hls.minByOrNull { it.first }?.second

    /** Letolteshez es a DJ-hez. Blokkolo hivas: hatter-szalrol hivando. */
    fun resolve(url: String, maxVideoHeight: Int = 1080): ResolvedStreams {
        var src = load(url)
        // A letoltesnek kulon hangsav kell; ha a NewPipe csak egybesutottet adott, a yt-dlp-t kerdezzuk
        if (pickAudio(src) == null) src = runCatching { fromYtDlp(url) }.getOrNull()?.takeIf { pickAudio(it) != null } ?: src
        val audio = pickAudio(src) ?: error("Nem talalhato lejatszhato hangsav")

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

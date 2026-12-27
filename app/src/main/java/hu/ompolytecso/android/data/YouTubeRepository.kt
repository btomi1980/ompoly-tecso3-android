package hu.ompolytecso.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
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
    val audioUrl: String, val videoUrl: String?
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

    /**
     * Stream-lejatszashoz. Ha nincs kulon (progressziv) hangsav, a hangot is tartalmazo
     * egybesutott videot jatssza (gyengebb minoseg, de szol). Blokkolo: hatter-szalrol.
     */
    fun resolvePlayback(url: String, maxVideoHeight: Int, video: Boolean): PlaybackStreams {
        val info = StreamInfo.getInfo(service, url)
        val audios = info.audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        val audio = audios.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
            ?: audios.maxByOrNull { it.averageBitrate }
        val thumb = info.thumbnails.maxByOrNull { it.height }?.url
        if (audio != null) {
            val videoOnly = if (!video) null else info.videoOnlyStreams
                .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.height in 1..maxVideoHeight }
                .sortedWith(compareByDescending<VideoStream> { it.height }.thenBy { if (it.format == MediaFormat.MPEG_4) 0 else 1 })
                .firstOrNull()
            return PlaybackStreams(info.name, info.uploaderName ?: "", thumb, audio.content, videoOnly?.content)
        }
        val muxed = info.videoStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .sortedWith(compareByDescending<VideoStream> { if (it.height <= maxVideoHeight) it.height else 0 }.thenBy { if (it.format == MediaFormat.MPEG_4) 0 else 1 })
            .firstOrNull()
            ?: error("Nem talalhato lejatszhato hangsav")
        return PlaybackStreams(info.name, info.uploaderName ?: "", thumb, muxed.content, null)
    }

    /** Blokkolo hivas: hatter-szalrol hivando. */
    fun resolve(url: String, maxVideoHeight: Int = 1080): ResolvedStreams {
        val info = StreamInfo.getInfo(service, url)

        val audios = info.audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        // M4A elonyben (jobb kompatibilitas), azon belul a legjobb bitrata
        val audio = audios.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
            ?: audios.maxByOrNull { it.averageBitrate }
            ?: error("Nem talalhato lejatszhato hangsav")

        val videoOnly = info.videoOnlyStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.height in 1..maxVideoHeight }
            .sortedWith(compareByDescending<VideoStream> { it.height }.thenBy { if (it.format == MediaFormat.MPEG_4) 0 else 1 })
            .firstOrNull()

        // Letolteshez: a legnagyobb felbontas a hataron belul; azonos felbontasnal
        // H.264 > VP9 > AV1 (1080p folott a YouTube csak VP9/AV1 kepet ad)
        val downloadVideo = info.videoOnlyStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.height in 1..maxVideoHeight }
            .sortedWith(compareByDescending<VideoStream> { it.height }.thenBy { codecRank(it.codec) }.thenByDescending { it.bitrate })
            .firstOrNull()

        return ResolvedStreams(
            title = info.name,
            uploader = info.uploaderName ?: "",
            thumbnail = info.thumbnails.maxByOrNull { it.height }?.url,
            audio = audio,
            videoOnly = videoOnly,
            downloadVideo = downloadVideo
        )
    }
}

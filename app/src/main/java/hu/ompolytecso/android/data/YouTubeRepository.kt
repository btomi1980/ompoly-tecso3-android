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
data class ResolvedStreams(
    val title: String,
    val uploader: String,
    val thumbnail: String?,
    val audio: AudioStream,
    /** Csak-kep stream (a hanggal futas kozben osszefuzve). */
    val videoOnly: VideoStream?,
    /** Csak-kep MP4 (H.264) stream letolteshez; a hanggal MP4-be fuzzuk. */
    val videoOnlyMp4: VideoStream?
)

object YouTubeRepository {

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

        val videoOnlyMp4 = info.videoOnlyStreams
            .filter {
                it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                    it.format == MediaFormat.MPEG_4 && it.height in 1..maxVideoHeight
            }
            .maxByOrNull { it.height }

        return ResolvedStreams(
            title = info.name,
            uploader = info.uploaderName ?: "",
            thumbnail = info.thumbnails.maxByOrNull { it.height }?.url,
            audio = audio,
            videoOnly = videoOnly,
            videoOnlyMp4 = videoOnlyMp4
        )
    }
}

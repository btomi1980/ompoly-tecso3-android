package hu.ompolytecso.android.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/** A lejatszando elem kulon hang- es kepsav linkje. */
data class StreamTag(val videoUrl: String?)

/**
 * A YouTube a jobb minosegu videot kulon kep- es hangsavban adja:
 * ilyenkor a ket sávot lejatszas kozben fuzzuk ossze.
 */
@OptIn(UnstableApi::class)
class YouTubeMediaSourceFactory(dataSourceFactory: DataSource.Factory) : MediaSource.Factory {

    private val progressive = ProgressiveMediaSource.Factory(dataSourceFactory)
    private val hls = androidx.media3.exoplayer.hls.HlsMediaSource.Factory(dataSourceFactory)

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory {
        progressive.setDrmSessionManagerProvider(provider)
        hls.setDrmSessionManagerProvider(provider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory {
        progressive.setLoadErrorHandlingPolicy(policy)
        hls.setLoadErrorHandlingPolicy(policy)
        return this
    }

    override fun getSupportedTypes(): IntArray = intArrayOf(C.CONTENT_TYPE_OTHER, C.CONTENT_TYPE_HLS)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        // HLS-lista (yt-dlp tartalek): kep es hang egy forrasban
        if (mediaItem.localConfiguration?.mimeType == androidx.media3.common.MimeTypes.APPLICATION_M3U8) {
            return hls.createMediaSource(mediaItem)
        }
        // Az elso forras adja a metaadatot (cim, eloado), ezert a hang jon elore
        val audio = progressive.createMediaSource(mediaItem)
        val videoUrl = (mediaItem.localConfiguration?.tag as? StreamTag)?.videoUrl ?: return audio
        val video = progressive.createMediaSource(MediaItem.fromUri(videoUrl))
        return MergingMediaSource(true, audio, video)
    }
}

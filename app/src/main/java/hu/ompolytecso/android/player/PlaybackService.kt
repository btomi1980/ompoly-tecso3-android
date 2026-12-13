package hu.ompolytecso.android.player

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import hu.ompolytecso.android.data.OkHttpDownloader
import hu.ompolytecso.android.data.Settings
import hu.ompolytecso.android.quiet.QuietMode
import hu.ompolytecso.android.data.YouTubeRepository
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Hatterben is szolo lejatszo. A felulet csak "audio:<url>" vagy "video:<url>"
 * mediaId-t kuld; a stream-linkeket itt, a szolgaltatasban oldjuk fel,
 * igy lejart link eseten itt is tudjuk ujrakerni.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private val mainHandler = Handler(Looper.getMainLooper())
    private var retriedMediaId: String? = null
    private val quietOff = Runnable { QuietMode.set(this, false) }

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(OkHttpDownloader.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)

        val player = ExoPlayer.Builder(this)
            // YouTube: darabolt letoltes (nem akad meg); helyi fajl: normal olvasas
            .setMediaSourceFactory(
                YouTubeMediaSourceFactory(
                    YouTubeChunkedDataSource.Factory(http, DefaultDataSource.Factory(this, http))
                )
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // Lejart vagy elutasitott link: egyszer ujra feloldjuk
                val cause = error.cause
                if (cause is HttpDataSource.InvalidResponseCodeException && cause.responseCode == 403) {
                    val item = player.currentMediaItem ?: return
                    if (retriedMediaId == item.mediaId) return
                    retriedMediaId = item.mediaId
                    val index = player.currentMediaItemIndex
                    val position = player.currentPosition
                    executor.execute {
                        runCatching { resolveItem(item) }.onSuccess { fresh ->
                            mainHandler.post {
                                player.replaceMediaItem(index, fresh)
                                player.seekTo(index, position)
                                player.prepare()
                                player.play()
                            }
                        }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // Zene alatt nemitjuk a tobbi app ertesitesi hangjat (ha be van kapcsolva).
                // Megalláskor par masodperc turelem, hogy szamvaltasnal ne kapcsolgasson.
                mainHandler.removeCallbacks(quietOff)
                if (isPlaying) QuietMode.set(this@PlaybackService, true)
                else mainHandler.postDelayed(quietOff, 3000)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                retriedMediaId = null
            }
        })

        session = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> =
                    executor.submit(Callable { mediaItems.map { resolveItem(it) }.toMutableList() })
            })
            .build()
    }

    private fun resolveItem(item: MediaItem): MediaItem {
        val (mode, url) = parseMediaId(item.mediaId)
        if (mode == MODE_FILE_AUDIO || mode == MODE_FILE_VIDEO) {
            // Letoltott fajl lejatszasa a Lombkorona lejatszoban
            return MediaItem.Builder()
                .setMediaId(item.mediaId)
                .setUri(Uri.parse(url))
                .setMediaMetadata(item.mediaMetadata)
                .build()
        }
        val streams = YouTubeRepository.resolve(url, Settings.current.streamMaxHeight)
        val videoUrl = if (mode == MODE_VIDEO) streams.videoOnly?.content else null
        return MediaItem.Builder()
            .setMediaId(item.mediaId)
            .setUri(streams.audio.content)
            .setTag(StreamTag(videoUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(streams.title)
                    .setArtist(streams.uploader)
                    .setArtworkUri(streams.thumbnail?.let(Uri::parse))
                    .build()
            )
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(quietOff)
        QuietMode.set(this, false)
        session?.run {
            player.release()
            release()
        }
        session = null
        executor.shutdown()
        super.onDestroy()
    }

    companion object {
        const val MODE_AUDIO = "audio"
        const val MODE_VIDEO = "video"
        const val MODE_FILE_AUDIO = "file-audio"
        const val MODE_FILE_VIDEO = "file-video"

        fun isVideoMode(mode: String) = mode == MODE_VIDEO || mode == MODE_FILE_VIDEO

        fun mediaId(mode: String, url: String) = "$mode:$url"

        fun parseMediaId(id: String): Pair<String, String> {
            val sep = id.indexOf(':')
            return id.substring(0, sep) to id.substring(sep + 1)
        }
    }
}

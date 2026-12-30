package hu.ompolytecso.android.player

import hu.ompolytecso.android.i18n.tr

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
import hu.ompolytecso.android.ui.Notice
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
import hu.ompolytecso.android.data.NoInternet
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
    // Stream-akadas kezelese: friss link kerese es folytatas ugyanonnan (lasd recover)
    // Videok, amelyeknel a NewPipe-linkeket a YouTube 3x is tiltotta: ezeknel (csak ebben a futasban)
    // az ujrakapcsolodas mar a yt-dlp-vel megy
    private val ytDlpOnly = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    // Az utolso ismert lejatszasi pozicio (masodpercenkent), a hiba utani folytatashoz
    private var lastPos = 0L
    private var lastPosId: String? = null
    private val positionTick = object : Runnable {
        override fun run() {
            val p = exo
            if (p.isPlaying) {
                lastPos = p.currentPosition
                lastPosId = p.currentMediaItem?.mediaId
                mainHandler.postDelayed(this, 1000)
            }
        }
    }
    private var recoverMediaId: String? = null
    private var recoverCount = 0
    private var recoverPosition = 0L
    private var stallCheck: Runnable? = null
    private lateinit var exo: ExoPlayer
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

        exo = player
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // Barmilyen stream-hiba (lejart link, 403, idotullepes, megszakadt kapcsolat):
                // friss link es folytatas ugyanonnan - nem all meg csendben.
                recover(manual = false)
            }

            override fun onPlaybackStateChanged(state: Int) {
                // Diagnosztika a hibajelenteshez: hol all a lejatszas es mennyi van elore betoltve
                android.util.Log.i(
                    "PlaybackService",
                    "Allapot: " + when (state) { Player.STATE_BUFFERING -> "TOLTES"; Player.STATE_READY -> "KESZ"; Player.STATE_ENDED -> "VEGE"; else -> "URES" } +
                        " @ ${exo.currentPosition / 1000}s, elore betoltve ${(exo.bufferedPosition - exo.currentPosition) / 1000}s"
                )
                if (state == Player.STATE_READY) { StreamLoading.done(); if (player.playWhenReady) NoInternet.hide() }
                // Akadasfigyelo: ha a lejatszas 12 mp-nel tovabb tolt, friss linket kerunk
                stallCheck?.let { mainHandler.removeCallbacks(it) }
                stallCheck = null
                if (state == Player.STATE_BUFFERING && player.playWhenReady) {
                    val at = player.currentPosition
                    val check = Runnable {
                        if (player.playbackState == Player.STATE_BUFFERING && player.playWhenReady &&
                            player.currentPosition == at
                        ) recover(manual = false)
                    }
                    stallCheck = check
                    mainHandler.postDelayed(check, 12_000)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // Zene alatt nemitjuk a tobbi app ertesitesi hangjat (ha be van kapcsolva).
                // Megalláskor par masodperc turelem, hogy szamvaltasnal ne kapcsolgasson.
                mainHandler.removeCallbacks(quietOff)
                mainHandler.removeCallbacks(positionTick)
                if (isPlaying) mainHandler.post(positionTick)
                if (isPlaying) QuietMode.set(this@PlaybackService, true)
                else mainHandler.postDelayed(quietOff, 3000)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem?.mediaId != recoverMediaId) { recoverMediaId = null; recoverCount = 0 }
            }
        })

        // Az ertesites (es a zarolt kepernyo) elozo / kovetkezo gombja a talalati listaban lep.
        val forwarding = object : androidx.media3.common.ForwardingPlayer(player) {
            private val extra = listOf(
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
            )
            override fun getAvailableCommands(): Player.Commands =
                super.getAvailableCommands().buildUpon().addAll(*extra.toIntArray()).build()
            override fun isCommandAvailable(command: Int) = command in extra || super.isCommandAvailable(command)
            override fun hasNextMediaItem() = currentUrl()?.let { StreamQueue.neighbour(it, 1) } != null
            override fun hasPreviousMediaItem() = true
            override fun seekToNext() { step(1) }
            override fun seekToNextMediaItem() { step(1) }
            override fun seekToPrevious() { if (currentPosition > 3000 || !step(-1, quiet = true)) seekTo(0) }
            override fun seekToPreviousMediaItem() { if (!step(-1, quiet = true)) seekTo(0) }

            // Hiba utan a Play friss linket ker (a regi, mar nem mukodo link helyett)
            override fun play() {
                if (player.playerError != null && recover(manual = true)) return
                super.play()
            }

            private fun currentUrl() = currentMediaItem?.mediaId?.let { parseMediaId(it).second }

            private fun step(dir: Int, quiet: Boolean = false): Boolean {
                val item = currentMediaItem ?: return false
                val (mode, url) = parseMediaId(item.mediaId)
                if (mode == MODE_FILE_AUDIO || mode == MODE_FILE_VIDEO) return false
                val next = StreamQueue.neighbour(url, dir) ?: return false
                val req = MediaItem.Builder().setMediaId(mediaId(mode, next)).build()
                StreamLoading.start(next, "")
                executor.execute {
                    runCatching { resolveItem(req) }.onSuccess { fresh ->
                        mainHandler.post { player.setMediaItem(fresh); player.prepare(); player.play() }
                    }.onFailure { e -> mainHandler.post { StreamLoading.done(next); showStreamFail(e) }; offerReport(next, e) }
                }
                return true
            }
        }
        val close = androidx.media3.session.SessionCommand(CMD_CLOSE, android.os.Bundle.EMPTY)
        @Suppress("DEPRECATION")
        val closeButton = androidx.media3.session.CommandButton.Builder()
            .setDisplayName(tr("Bezárás"))
            .setIconResId(hu.ompolytecso.android.R.drawable.ic_notif_close)
            .setSessionCommand(close)
            .build()

        session = MediaSession.Builder(this, forwarding)
            .setCustomLayout(com.google.common.collect.ImmutableList.of(closeButton))
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession, controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult =
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(
                            MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(close).build()
                        )
                        .build()

                override fun onCustomCommand(
                    session: MediaSession, controller: MediaSession.ControllerInfo,
                    customCommand: androidx.media3.session.SessionCommand, args: android.os.Bundle
                ): ListenableFuture<androidx.media3.session.SessionResult> {
                    if (customCommand.customAction == CMD_CLOSE) {
                        // X: leallitas, az ertesites eltunik
                        StreamLoading.done()
                        player.stop()
                        player.clearMediaItems()
                        stopSelf()
                    }
                    return com.google.common.util.concurrent.Futures.immediateFuture(
                        androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS)
                    )
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> =
                    executor.submit(Callable {
                        try {
                            mediaItems.map { resolveItem(it) }.toMutableList()
                        } catch (e: Exception) {
                            // Eddig itt csendben elveszett a hiba: a gomb "nem reagalt semmit"
                            android.util.Log.w("PlaybackService", "Stream inditasa sikertelen", e)
                            mainHandler.post { StreamLoading.done(); showStreamFail(e) }
                            offerReport(mediaItems.firstOrNull()?.mediaId?.let { parseMediaId(it).second }, e)
                            throw e
                        }
                    })
            })
            .build()
    }

    /**
     * YouTube-stream akadasa: friss link (resolveItem) es folytatas ugyanonnan.
     * Legfeljebb 3 automatikus probalkozas egymas utan (ha kozben 30 mp-nel tobbet ment,
     * ujraindul a szamlalo); utana a felhasznalo a Play gombbal indithatja ujra.
     * Vissza: true, ha elindult az ujrakapcsolodas.
     */
    private fun recover(manual: Boolean): Boolean {
        val player = exo
        val item = player.currentMediaItem ?: return false
        val (mode, _) = parseMediaId(item.mediaId)
        if (mode == MODE_FILE_AUDIO || mode == MODE_FILE_VIDEO) return false
        // Hiba utan a jelentett pozicio neha 0: ilyenkor az utolso ismert helyrol folytatjuk
        val position = if (player.currentPosition < 1000 && lastPosId == item.mediaId) lastPos else player.currentPosition
        // Nincs net: megallunk es egyertelmuen szolunk; a Play gomb innen folytatja. Nem szamit probalkozasnak.
        if (NoInternet.isCause(if (manual) null else player.playerError)) {
            stopOffline()
            return true
        }
        if (manual || item.mediaId != recoverMediaId || position - recoverPosition > 30_000) {
            recoverMediaId = item.mediaId
            recoverCount = 0
        }
        // 3x friss NewPipe-link; ha a YouTube tovabbra is tiltja (pl. 403), a 4. probalkozas a yt-dlp-vel
        if (recoverCount >= 4) {
            Notice.show(tr("A stream megszakadt – nyomd meg újra a lejátszást."))
            offerReport(parseMediaId(item.mediaId).second, player.playerError)
            return false
        }
        recoverCount++
        if (recoverCount == 4) ytDlpOnly += item.mediaId
        recoverPosition = position
        Notice.show(tr("Akadozik a YouTube-stream – újrakapcsolódás…"))
        android.util.Log.i("PlaybackService", "Ujrakapcsolodas: ${item.mediaId} @ $position ms (${player.playerError?.errorCodeName})")
        StreamLoading.start(parseMediaId(item.mediaId).second, item.mediaMetadata.title?.toString() ?: "")
        val index = player.currentMediaItemIndex
        executor.execute {
            runCatching { resolveItem(item, forceYtDlp = item.mediaId in ytDlpOnly) }
                .onSuccess { fresh ->
                    mainHandler.post {
                        if (player.currentMediaItem?.mediaId != item.mediaId) return@post
                        player.replaceMediaItem(index, fresh)
                        player.seekTo(index, position)
                        player.prepare()
                        player.play()
                    }
                }
                .onFailure { e ->
                    if (NoInternet.isCause(e)) {
                        mainHandler.post { stopOffline() }
                        return@onFailure
                    }
                    offerReport(parseMediaId(item.mediaId).second, e)
                    mainHandler.post { StreamLoading.done(); Notice.show(unplayable(e) ?: tr("A stream megszakadt – nyomd meg újra a lejátszást.")) }
                }
        }
        return true
    }

    private fun resolveItem(item: MediaItem, forceYtDlp: Boolean = false): MediaItem {
        val (mode, url) = parseMediaId(item.mediaId)
        if (mode == MODE_FILE_AUDIO || mode == MODE_FILE_VIDEO) {
            // Letoltott fajl lejatszasa a Lombkorona lejatszoban
            return MediaItem.Builder()
                .setMediaId(item.mediaId)
                .setUri(Uri.parse(url))
                .setMediaMetadata(item.mediaMetadata)
                .build()
        }
        // A NewPipe utan szukseg eseten a yt-dlp is probalkozik (YouTubeRepository.load)
        val streams = YouTubeRepository.resolvePlayback(url, Settings.current.streamMaxHeight, mode == MODE_VIDEO, forceYtDlp)
        return MediaItem.Builder()
            .setMediaId(item.mediaId)
            .setUri(streams.audioUrl)
            .apply { if (streams.hls) setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8) }
            .setTag(StreamTag(streams.videoUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(streams.title)
                    .setArtist(streams.uploader)
                    .setArtworkUri(streams.thumbnail?.let(Uri::parse))
                    .build()
            )
            .build()
    }

    /** Olyan YouTube-hiba, amin az ujraprobalas sem segit: a felhasznalonak szolo ok, kulonben null. */
    private fun unplayable(e: Throwable): String? {
        var t: Throwable? = e
        while (t != null) {
            when (t.javaClass.simpleName) {
                "AgeRestrictedContentException", "AgeRestrictedException" ->
                    return tr("Ez a videó korhatáros, bejelentkezés nélkül nem játszható le.")
                "LoginFailedException" ->
                    return tr("A YouTube a bejelentkezéssel sem adta ki: a fiók nincs nagykorúnak igazolva, vagy a bejelentkezés lejárt. Jelentkezz be újra a Beállításokban.")
                "GeographicRestrictionException" -> return tr("Ez a videó ebben az országban nem érhető el.")
                "PrivateContentException" -> return tr("Ez a videó privát.")
                "PaidContentException", "YoutubeMusicPremiumContentException" -> return tr("Ez a videó csak előfizetéssel nézhető.")
                "SignInConfirmNotBotException", "ReCaptchaException" -> return tr("A YouTube most ellenőrzést kér (robot-szűrő). Próbáld újra kicsit később.")
                "ContentNotAvailableException" -> return tr("Ez a videó nem érhető el.")
            }
            t = t.cause
        }
        return null
    }

    /** Hibajelentes-ajanlat egy vegleg sikertelen streamhez. */
    private fun offerReport(url: String?, e: Throwable?) {
        // Ismert ok (korhatáros, privat, orszagkorlat stb.): nem programhiba, nem kerunk jelentest
        if (e != null && unplayable(e) != null) return
        if (NoInternet.isCause(e)) return
        val chain = generateSequence(e) { it.cause }.take(4)
            .joinToString(" <- ") { "${it.javaClass.simpleName}: ${it.message?.take(300)}" }
        hu.ompolytecso.android.data.ErrorReports.offer(
            "android-stream", tr("Nem indult el a stream"),
            mapOf("url" to (url ?: "-"), "error" to chain.ifEmpty { "-" })
        )
    }

    /** Nincs internet: a lejatszas megall (a pozicio megmarad), az uzenet bezarasig latszik. */
    private fun stopOffline() {
        StreamLoading.done()
        exo.pause()
        NoInternet.show()
    }

    private fun showStreamFail(e: Throwable) {
        if (NoInternet.isCause(e)) NoInternet.show() else Notice.show(streamFailMessage(e))
    }

    /** A Stream gomb hibaja: soha ne maradjon csendben. */
    private fun streamFailMessage(e: Throwable): String =
        unplayable(e) ?: tr("Ezt a videót nem sikerült elindítani. Próbáld újra, vagy válassz másikat.")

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
        const val CMD_CLOSE = "hu.ompolytecso.CLOSE"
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

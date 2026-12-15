package hu.ompolytecso.android.dj

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * A deck "tukre" a rendszer mediavezerlojenek (ertesites, zarolt kepernyo): cim, eloado,
 * borito, hossz, pozicio es lejatszas / szunet / tekeres. A hangot a [DeckPlayer] adja.
 */
@OptIn(UnstableApi::class)
class DeckSessionPlayer(private val d: Deck) : SimpleBasePlayer(Looper.getMainLooper()) {

    override fun getState(): State {
        val cmds = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_METADATA,
            Player.COMMAND_GET_TIMELINE, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_STOP,
            Player.COMMAND_RELEASE
        ).build()
        val b = State.Builder()
            .setAvailableCommands(cmds)
            .setPlayWhenReady(d.playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        val t = d.track
        if (t == null) return b.setPlaybackState(Player.STATE_IDLE).build()
        val md = MediaMetadata.Builder()
            .setTitle(t.title).setArtist(t.artist)
            .setArtworkUri(t.thumbnail?.let { android.net.Uri.parse(it) })
            .build()
        val item = MediaItem.Builder().setMediaId(t.id).setMediaMetadata(md).build()
        return b.setPlaylist(listOf(
                MediaItemData.Builder(t.id).setMediaItem(item).setMediaMetadata(md)
                    .setDurationUs(d.durationMs * 1000).setIsSeekable(true).build()
            ))
            .setCurrentMediaItemIndex(0)
            .setPlaybackState(Player.STATE_READY)
            .setContentPositionMs { d.player.currentPosition }
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) DjEngine.play(d) else DjEngine.pause(d)
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        if (positionMs >= 0) d.player.seekTo(positionMs)
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        DjEngine.pause(d)
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()

    /** Az allapot ujraolvastatasa (a szolgaltatas felevmasodpercenkent hivja). */
    fun refresh() = invalidateState()
}

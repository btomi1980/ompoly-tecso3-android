package hu.ompolytecso.android.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Stream betoltese folyamatban: a lejatszo ezalatt kiirja a szam cimet es hogy dolgozik.
 * [backup]: a NewPipe nem boldogult, a yt-dlp tolti (lassabb, kb. 20 mp).
 */
object StreamLoading {
    data class State(val url: String, val title: String, val backup: Boolean = false)

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> get() = _state

    fun start(url: String, title: String) { _state.value = State(url, title) }

    fun backup(url: String) { _state.update { if (it?.url == url) it.copy(backup = true) else it } }

    /** [url] null: barmelyik betoltes vege. */
    fun done(url: String? = null) { _state.update { if (url == null || it?.url == url) null else it } }
}

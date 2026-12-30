package hu.ompolytecso.android.ui

import hu.ompolytecso.android.i18n.tr

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hu.ompolytecso.android.data.SearchHit
import hu.ompolytecso.android.data.Settings
import hu.ompolytecso.android.data.YouTubeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class SearchState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<SearchHit> = emptyList(),
    val error: String? = null,
    /** A talalat egy YouTube-linkbol jott (megosztas vagy beillesztes), nem keresesbol. */
    val fromLink: Boolean = false
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state

    fun onQueryChange(q: String) {
        _state.value = _state.value.copy(query = q)
    }

    /** Vissza gomb: a talalatok es a keresoszoveg torlese. */
    fun clearSearch() {
        _state.value = SearchState()
    }

    fun search() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        _state.value = _state.value.copy(loading = true, error = null, fromLink = false)
        // (2026-12-18) YouTube-link: nem keresunk, hanem egyetlen kartyan mutatjuk a videot.
        val link = YouTubeRepository.youtubeVideoUrl(q)
        if (link != null) {
            viewModelScope.launch {
                runCatching { YouTubeRepository.hitFromUrl(link) }
                    .onSuccess { _state.value = _state.value.copy(loading = false, results = listOf(it), fromLink = true) }
                    .onFailure {
                        _state.value = _state.value.copy(
                            loading = false,
                            error = if (hu.ompolytecso.android.data.NoInternet.isCause(it)) hu.ompolytecso.android.data.NoInternet.message()
                                else tr("Ez a YouTube-link nem nyitható meg: {0}", it.message ?: it.javaClass.simpleName)
                        )
                    }
            }
            return
        }
        viewModelScope.launch {
            runCatching { YouTubeRepository.search(q, Settings.current.searchResults) }
                .onSuccess { _state.value = _state.value.copy(loading = false, results = it) }
                .onFailure {
                    _state.value = _state.value.copy(
                        loading = false,
                        error = if (hu.ompolytecso.android.data.NoInternet.isCause(it)) hu.ompolytecso.android.data.NoInternet.message()
                        else tr("Hiba a keresésben: {0}", it.message ?: it.javaClass.simpleName)
                    )
                }
        }
    }
}

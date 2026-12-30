package hu.ompolytecso.android.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import hu.ompolytecso.android.i18n.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.IOException
import java.text.DateFormat
import java.util.Date

/**
 * "Nincs internetkapcsolat": felismeres es egyertelmu uzenet. Az app nem var es nem probalkozik:
 * szol, a tobbi (Wi-Fi, mobilnet) a felhasznalo dolga. Az uzenet addig marad kint, amig be nem
 * zarja, vagy el nem indul egy lejatszas; az idopont mutatja, mikor tortent.
 */
object NoInternet {
    class OfflineException(cause: Throwable? = null) : IOException("No internet connection", cause)

    private var app: Context? = null

    /** A kint levo uzenet idopontja (pl. "3:22"), vagy null. */
    private val _shownAt = MutableStateFlow<String?>(null)
    val shownAt: StateFlow<String?> get() = _shownAt

    fun init(ctx: Context) { app = ctx.applicationContext }

    fun show() {
        android.util.Log.i("NoInternet", "Nincs internetkapcsolat")
        _shownAt.value = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
    }

    fun hide() { _shownAt.value = null }

    /** Van-e most internetes halozat. Ha nem tudjuk megallapitani: igen (ne riasszunk feleslegesen). */
    fun connected(): Boolean {
        val cm = app?.getSystemService(ConnectivityManager::class.java) ?: return true
        return runCatching {
            cm.getNetworkCapabilities(cm.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ?: false
        }.getOrDefault(true)
    }

    /** A hiba (ha van) az internetkapcsolat hianya miatt tortent-e. */
    fun isCause(e: Throwable?): Boolean = causedByOffline(e) || !connected()

    /** Csak a hiba alapjan: a cimfeloldas (DNS) sem ment, vagyis nincs hasznalhato net. */
    fun causedByOffline(e: Throwable?): Boolean = generateSequence(e) { it.cause }.take(10).any { t ->
        t is OfflineException || t is java.net.UnknownHostException ||
            "no address associated with hostname" in (t.message?.lowercase() ?: "")
    }

    fun message(): String =
        tr("Nincs internetkapcsolat") + ". " + tr("Az app nem éri el az internetet. Ellenőrizd a Wi-Fi-t vagy a mobilnetet, aztán próbáld újra.")
}

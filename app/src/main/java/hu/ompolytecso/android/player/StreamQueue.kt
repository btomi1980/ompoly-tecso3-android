package hu.ompolytecso.android.player

/**
 * A stream-lejatszas "sora": az a talalati lista, amelybol a szamot inditottak.
 * Az ertesitesben (zarolt kepernyon, hatterben) az elozo / kovetkezo gomb ebben lep.
 */
object StreamQueue {
    @Volatile var urls: List<String> = emptyList()

    fun neighbour(current: String?, step: Int): String? {
        val i = urls.indexOf(current ?: return null)
        if (i < 0) return null
        return urls.getOrNull(i + step)
    }
}

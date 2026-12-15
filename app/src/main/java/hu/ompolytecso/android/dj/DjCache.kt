package hu.ompolytecso.android.dj

import android.content.Context
import hu.ompolytecso.android.data.Settings
import java.io.File

/**
 * A "+ DJ" gombbal letoltott hangsavok gyorsitotara (cacheDir/dj). Felso hatara a
 * beallitasokban allithato; ha betelik, a legregebben hasznalt szamok torlodnek elsokent.
 * A deckeken es a sorban levo szamok, valamint a folyamatban levo letoltesek sosem.
 */
object DjCache {
    fun dir(ctx: Context) = File(ctx.cacheDir, "dj").apply { mkdirs() }

    fun sizeBytes(ctx: Context): Long = dir(ctx).listFiles()?.sumOf { it.length() } ?: 0L

    /** Hasznalatkor "frissitjuk" a fajlt, igy a takaritas a regen hasznaltakkal kezd. */
    fun touch(f: File) { runCatching { f.setLastModified(System.currentTimeMillis()) } }

    private fun protectedPaths(): Set<String> {
        val out = HashSet<String>()
        if (DjEngine.initialized) for (d in DjEngine.decks) d.track?.let { t ->
            t.localUri?.path?.let { out += it }; t.pcmFile?.path?.let { out += it }
        }
        for (t in DjEngine.queue.toList()) { t.localUri?.path?.let { out += it }; t.pcmFile?.path?.let { out += it } }
        return out
    }

    private fun audioFiles(ctx: Context) =
        dir(ctx).listFiles()?.filter { it.isFile && (it.name.endsWith(".m4a") || it.name.endsWith(".raw")) } ?: emptyList()

    /** A beallitott meret ala visz: legregebbi hasznalat szerint torol. */
    @Synchronized
    fun trim(ctx: Context) {
        val limit = Settings.state.value.djCacheMb.toLong() * 1024 * 1024
        var total = sizeBytes(ctx)
        if (total <= limit) return
        val keep = protectedPaths()
        for (f in audioFiles(ctx).sortedBy { it.lastModified() }) {
            if (total <= limit) break
            if (f.path in keep) continue
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    /** Mindent torol, ami nincs a deckeken vagy a sorban. Visszaadja a felszabadult bajtokat. */
    @Synchronized
    fun clear(ctx: Context): Long {
        val keep = protectedPaths()
        var freed = 0L
        for (f in audioFiles(ctx)) {
            if (f.path in keep) continue
            val len = f.length()
            if (f.delete()) freed += len
        }
        return freed
    }
}

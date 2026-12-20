package hu.ompolytecso.android.tag

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.work.WorkInfo
import androidx.work.WorkManager
import hu.ompolytecso.android.download.DownloadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * A letoltott MP3-ak (Music/Ompoly-Tecso 3) felismerese a keresesi talalatok kozott,
 * a YouTube-azonosito ("kozos kulcs") alapjan - a PC-s mp3-library.js mintajara.
 *
 * A mappa a forras: minden lekereskor frissen kerdezzuk a MediaStore-t (nev, meret,
 * datum); a cimket csak az uj vagy megvaltozott fajloknal olvassuk be (a fajl elejet).
 * A gyorsitotar (files/mp3-library.json) barmikor torolheto, magatol ujraepul.
 * Ha egy fajlt kezzel torolnek, a kovetkezo kereses mar nem talalja.
 *
 * A pecset elotti (regi) letoltesekben nincs kulcs: azokat a Letoltesek lista
 * adataibol (link + fajl) ismerjuk fel, amig ott szerepelnek.
 */
object Mp3Library {
    const val FOLDER = "Music/Ompoly-Tecso 3"

    private class Entry(val size: Long, val modified: Long, val id: String, val genre: String)

    private val mutex = Mutex()
    private var cache: MutableMap<Long, Entry>? = null

    /** videoId -> fajl; a felulet ezt figyeli (a kartyak "MP3 megvan" jelzese). */
    private val _owned = MutableStateFlow<Map<String, Uri>>(emptyMap())
    val owned: StateFlow<Map<String, Uri>> = _owned

    private fun cacheFile(ctx: Context) = File(ctx.filesDir, "mp3-library.json")

    private fun load(ctx: Context): MutableMap<Long, Entry> {
        cache?.let { return it }
        val map = HashMap<Long, Entry>()
        runCatching {
            val root = JSONObject(cacheFile(ctx).readText())
            for (key in root.keys()) {
                val o = root.getJSONObject(key)
                map[key.toLong()] = Entry(o.getLong("s"), o.getLong("m"), o.optString("id"), o.optString("g"))
            }
        }
        cache = map
        return map
    }

    private fun save(ctx: Context, map: Map<Long, Entry>) {
        runCatching {
            val root = JSONObject()
            for ((k, e) in map) root.put(k.toString(), JSONObject().put("s", e.size).put("m", e.modified).put("id", e.id).put("g", e.genre))
            cacheFile(ctx).writeText(root.toString())
        }
    }

    private fun collection(): Uri = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /**
     * A mappa bejarasa + uj/valtozott fajlok cimkeje. Vissza: videoId -> fajl.
     * A [wanted] azonositoknal (pl. a keresesi talalatok) a fajlt tenylegesen meg is
     * nyitjuk: ha a MediaStore-bejegyzes mogott nincs fajl (kezzel torolt, vagy osszeakadt
     * nyilvantartas), nem jelezzuk "megvan"-nak, es a hibas bejegyzest kitakaritjuk.
     */
    suspend fun refresh(ctx: Context, wanted: Set<String> = emptySet()): Map<String, Uri> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val resolver = ctx.contentResolver
            val map = load(ctx)
            val seen = HashSet<Long>()
            val result = HashMap<String, Pair<Uri, Long>>()
            var changed = false
            val projection = arrayOf(
                MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED
            )
            val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
            val args = arrayOf("$FOLDER%", "%.mp3")
            runCatching {
                resolver.query(collection(), projection, selection, args, null)?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val size = c.getLong(1)
                        val mod = c.getLong(2)
                        seen += id
                        val uri = ContentUris.withAppendedId(collection(), id)
                        var e = map[id]
                        if (e == null || e.size != size || e.modified != mod) {
                            val tag = runCatching {
                                resolver.openInputStream(uri)?.use { Id3.readTagBlock(it) }?.let { Id3.parseBlock(it) }
                            }.getOrNull() ?: Id3.Tag()
                            e = Entry(size, mod, tag.youtubeId(), tag.text("TCON"))
                            map[id] = e
                            changed = true
                        }
                        if (e.id.isNotEmpty()) {
                            val prev = result[e.id]
                            if (prev == null || mod > prev.second) result[e.id] = uri to mod
                        }
                    }
                }
            }
            if (map.keys.retainAll(seen)) changed = true
            if (changed) save(ctx, map)

            // Regi (pecset elotti) letoltesek: a Letoltesek lista linkje + fajlja
            runCatching {
                val infos = WorkManager.getInstance(ctx).getWorkInfosByTag(DownloadWorker.TAG).get()
                for (info in infos) {
                    if (info.state != WorkInfo.State.SUCCEEDED) continue
                    if (info.tags.none { it == "mode:${DownloadWorker.MODE_AUDIO}" }) continue
                    val url = info.tags.firstOrNull { it.startsWith("url:") }?.removePrefix("url:") ?: continue
                    val vid = Id3.youtubeIdFromText(url)
                    val uriText = info.outputData.getString(DownloadWorker.KEY_URI) ?: continue
                    if (vid.isEmpty() || result.containsKey(vid)) continue
                    val uri = Uri.parse(uriText)
                    val fileId = runCatching { ContentUris.parseId(uri) }.getOrNull() ?: continue
                    if (fileId in seen) result[vid] = uri to 0L
                }
            }

            for (vid in wanted) {
                val uri = result[vid]?.first ?: continue
                val ok = runCatching { resolver.openFileDescriptor(uri, "r")?.use { true } ?: false }.getOrDefault(false)
                if (!ok) {
                    result.remove(vid)
                    val fileId = runCatching { ContentUris.parseId(uri) }.getOrNull()
                    if (fileId != null && map.remove(fileId) != null) save(ctx, map)
                    // a sajat, fajl nelkuli bejegyzes torolheto (mas app bejegyzesehez nem nyulunk)
                    runCatching { resolver.delete(uri, null, null) }
                }
            }

            val owned = result.mapValues { it.value.first }
            _owned.value = owned
            owned
        }
    }

    /** A mar hasznalt mufajok (gyakorisag szerint) - csak a gyorsitotarbol, bejaras nelkul. */
    fun cachedGenres(ctx: Context): List<String> =
        load(ctx).values.map { it.genre }.filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
}

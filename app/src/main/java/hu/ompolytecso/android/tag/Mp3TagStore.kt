package hu.ompolytecso.android.tag

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import hu.ompolytecso.android.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * MP3 cimke-szerkeszto adatretege: olvasas, javaslatok, mentes es atnevezes a
 * MediaStore-on keresztul, valamint a boritokepek elokeszitese.
 */
object Mp3TagStore {
    const val COVER_MAX = 1000

    class Values(
        var fileName: String = "", var title: String = "", var artist: String = "", var album: String = "",
        var year: String = "", var track: String = "", var genre: String = ""
    )

    /** Egy lap (Elol / Hatul / Lemez) valtozasa mentesnel. */
    sealed class CoverChange {
        object Remove : CoverChange()
        class Set(val mime: String, val data: ByteArray) : CoverChange()
    }

    class Loaded(val values: Values, val covers: Map<Int, Id3.Picture?>, val genres: List<String>, val videoId: String)

    /** A rendszer engedelyt ker (pl. ujratelepites utan mar nem az app "sajat" fajlja). */
    class NeedsPermission(val intentSender: IntentSender) : Exception()

    val GENRES = listOf(
        "Pop", "Rock", "Hard Rock", "Metal", "Punk", "Alternatív",
        "Disco", "Dance", "House", "Techno", "Trance", "Drum & Bass", "Electronic",
        "Hip-Hop", "R&B", "Soul / Funk", "Reggae", "Latin",
        "Jazz", "Blues", "Country", "Folk", "Népzene",
        "Mulatós", "Lakodalmas", "Retro", "Sanzon", "Operett / Musical",
        "Klasszikus", "Filmzene", "Chill / Ambient", "Gyerekdal", "Karácsonyi"
    )

    private val YOUTUBE_CATEGORIES = setOf(
        "music", "entertainment", "people & blogs", "film & animation", "gaming", "comedy", "education",
        "howto & style", "news & politics", "nonprofits & activism", "science & technology", "sports",
        "travel & events", "autos & vehicles", "pets & animals"
    )

    private val TITLE_NOISE = Regex(
        "\\s*[(\\[]\\s*(?:official\\s+)?(?:music\\s+)?(?:video\\s*clip|videoclip|vid[eé]oklip|video|audio|lyric\\s+video|lyrics?|visualizer|full\\s+hd|hd|hq|4k)\\s*[)\\]]",
        RegexOption.IGNORE_CASE
    )
    private val INVALID_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")

    fun sanitizeFileName(value: String): String =
        value.replace(Regex("\\.mp3$", RegexOption.IGNORE_CASE), "").replace(INVALID_FILE_CHARS, "")
            .replace(Regex("\\s{2,}"), " ").trimEnd('.', ' ').trim().take(180)

    fun cleanUploader(value: String): String =
        value.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*VEVO$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*Official$", RegexOption.IGNORE_CASE), "").trim()

    fun cleanTitle(value: String): String =
        value.replace(TITLE_NOISE, "").replace(Regex("\\s*\\|.*$"), "").replace(Regex("\\s{2,}"), " ").trim()

    /** Javaslat: "Eloado - Cim" / "Eloado: Cim" szetbontasa, ha nem "Topic" csatornarol jott. */
    fun suggest(title: String, rawArtist: String, uploader: String): Pair<String, String> {
        val topic = Regex("-\\s*Topic$", RegexOption.IGNORE_CASE).containsMatchIn(uploader) ||
            Regex("-\\s*Topic$", RegexOption.IGNORE_CASE).containsMatchIn(rawArtist)
        // A letolteskor eloadonak a csatornanev kerul: a " - Topic", "VEVO", "Official" nem resze
        val artist = cleanUploader(rawArtist)
        val clean = cleanTitle(title)
        if (topic) return clean to artist
        val dash = Regex("^(.+?)\\s+[-–—]\\s+(.+)$").find(clean)
        val colon = if (dash == null) Regex("^([^:]{2,40}):\\s+(.+)$").find(clean) else null
        val m = dash ?: colon ?: return clean to artist
        return m.groupValues[2].trim() to m.groupValues[1].trim()
    }

    private fun displayName(ctx: Context, uri: Uri): String =
        ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: ""

    suspend fun read(ctx: Context, uri: Uri, uploader: String): Loaded = withContext(Dispatchers.IO) {
        val stream = try {
            ctx.contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            // a pontos ok is latsszon (hibakereseshez)
            throw IllegalStateException(tr("A fájl nem érhető el – lehet, hogy törölték.") + "\n(" + e.javaClass.simpleName + ": " + (e.message ?: "") + ")")
        } ?: throw IllegalStateException(tr("A fájl nem érhető el – lehet, hogy törölték.") + "\n(null stream)")
        val block = stream.use { Id3.readTagBlock(it) }
        val tag = block?.let { Id3.parseBlock(it) } ?: Id3.Tag()
        val (title, artist) = suggest(tag.text("TIT2"), tag.text("TPE1"), uploader)
        val genre = tag.text("TCON").takeUnless { it.lowercase() in YOUTUBE_CATEGORIES } ?: ""
        val year = Regex("\\d{4}").find(tag.text("TYER").ifBlank { tag.text("TDRC") })?.value ?: ""
        val pics = tag.pictures()
        val covers = mapOf(
            Id3.FRONT to (pics.firstOrNull { it.type == Id3.FRONT } ?: pics.firstOrNull { it.type == 0 }),
            Id3.BACK to pics.firstOrNull { it.type == Id3.BACK },
            Id3.DISC to pics.firstOrNull { it.type == Id3.DISC }
        )
        val genres = (Mp3Library.cachedGenres(ctx).map { tr(it) } + GENRES.map { tr(it) }).distinct()
        Loaded(
            Values(displayName(ctx, uri).replace(Regex("\\.mp3$", RegexOption.IGNORE_CASE), ""), title, artist,
                tag.text("TALB"), year, tag.text("TRCK"), genre),
            covers, genres, tag.youtubeId()
        )
    }

    /**
     * Mentes. A teljes fajlt ujrairjuk (a cimke merete valtozhat); elobb egy atmeneti
     * masolat keszul a gyorsitotarban. Ha az Android engedelyt ker, NeedsPermission.
     * Vissza: a fajl (atnevezes utan is ugyanaz az Uri).
     */
    suspend fun write(
        ctx: Context, uri: Uri, values: Values, covers: Map<Int, CoverChange>, knownVideoId: String
    ): Uri = withContext(Dispatchers.IO) {
        val resolver = ctx.contentResolver
        val source = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException(tr("A fájl nem érhető el – lehet, hogy törölték."))
        val (tag, audioStart) = Id3.parse(source)
        val videoId = tag.youtubeId().ifEmpty { knownVideoId }

        tag.setText("TIT2", values.title)
        tag.setText("TPE1", values.artist)
        tag.setText("TALB", values.album)
        tag.setText("TDRC", "")
        tag.setText("TYER", Regex("\\d{4}").find(values.year)?.value ?: "")
        tag.setText("TRCK", values.track.replace(Regex("[^\\d/]"), ""))
        tag.setText("TCON", values.genre)

        val pics = tag.pictures().toMutableList()
        val slots = HashMap<Int, Id3.Picture?>()
        slots[Id3.FRONT] = pics.firstOrNull { it.type == Id3.FRONT } ?: pics.firstOrNull { it.type == 0 }
        slots[Id3.BACK] = pics.firstOrNull { it.type == Id3.BACK }
        slots[Id3.DISC] = pics.firstOrNull { it.type == Id3.DISC }
        for ((type, change) in covers) {
            slots[type] = when (change) {
                is CoverChange.Remove -> null
                is CoverChange.Set -> Id3.Picture(type, change.mime, change.data)
            }
        }
        val used = slots.values.filterNotNull().toSet()
        val others = pics.filter { it !in used && it.type !in setOf(Id3.FRONT, Id3.BACK, Id3.DISC) }
        tag.setPictures(listOfNotNull(
            slots[Id3.FRONT]?.let { Id3.Picture(Id3.FRONT, it.mime, it.data) },
            slots[Id3.BACK]?.let { Id3.Picture(Id3.BACK, it.mime, it.data) },
            slots[Id3.DISC]?.let { Id3.Picture(Id3.DISC, it.mime, it.data) }
        ) + others)
        tag.stamp(videoId, "")

        // Atnevezes elott ellenorzes, hogy mentes utan ne maradjon felbe
        val newName = sanitizeFileName(values.fileName).ifEmpty { throw IllegalArgumentException(tr("A fájlnév nem lehet üres.")) } + ".mp3"
        val oldName = displayName(ctx, uri)
        val renaming = !newName.equals(oldName, ignoreCase = false)
        if (renaming && !newName.equals(oldName, ignoreCase = true) && nameTaken(ctx, newName)) {
            throw IllegalArgumentException(tr("Már van ilyen nevű fájl: {0}", newName))
        }

        val output = tag.toBytes() + source.copyOfRange(audioStart, source.size)
        val backup = File(ctx.cacheDir, "tag_backup.mp3").apply { writeBytes(output) }
        try {
            if (!renaming) {
                guarded(ctx, uri) { resolver.openOutputStream(uri, "wt")?.use { it.write(output) } ?: error(tr("A tagek mentése nem sikerült.")) }
                uri
            } else {
                // Atnevezes: uj fajl az uj neven, majd a regi torlese. (A MediaStore-bejegyzes
                // kozvetlen atnevezese egyes telefonokon osszeakad: a bejegyzes nem letezo
                // fajlra mutat - ENOENT.)
                // Elobb a regi fajl kapja meg a teljes uj tartalmat (igy semmilyen hibanal nem
                // vesz el adat), utana keszul az uj nevu fajl.
                guarded(ctx, uri) { resolver.openOutputStream(uri, "wt")?.use { it.write(output) } ?: error(tr("A tagek mentése nem sikerült.")) }
                val folder = relativePath(ctx, uri) ?: "${Mp3Library.FOLDER}/"
                val newUri = resolver.insert(
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, newName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                ) ?: error(tr("A tagek mentése nem sikerült."))
                try {
                    resolver.openOutputStream(newUri, "w")?.use { it.write(output) } ?: error(tr("A tagek mentése nem sikerült."))
                    resolver.update(newUri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(newUri, null, null) }
                    throw e
                }
                // A regi fajl torlese. Ha nem sikerul, az uj marad meg, a regi tartalma pedig
                // a felulirt (uj tagekkel ellatott) valtozat - adat nem vesz el.
                runCatching { resolver.delete(uri, null, null) }
                newUri
            }
        } finally {
            backup.delete()
        }
    }

    private fun relativePath(ctx: Context, uri: Uri): String? =
        ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun nameTaken(ctx: Context, name: String): Boolean =
        ctx.contentResolver.query(
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
            arrayOf("${Mp3Library.FOLDER}%", name), null
        )?.use { it.count > 0 } ?: false

    /** Ha a fajl nem az appe (pl. ujratelepites utan), az Android engedelyt ker. */
    private fun <T> guarded(ctx: Context, uri: Uri, block: () -> T): T = try {
        block()
    } catch (e: RecoverableSecurityException) {
        throw NeedsPermission(e.userAction.actionIntent.intentSender)
    } catch (e: SecurityException) {
        if (Build.VERSION.SDK_INT >= 30) {
            throw NeedsPermission(MediaStore.createWriteRequest(ctx.contentResolver, listOf(uri)).intentSender)
        } else throw e
    }

    // ------------------------------------------------------------ boritokepek

    /** Betoltott, meg nem mentett kep (egy laphoz). */
    class CoverSource(val bitmap: Bitmap, val mime: String, val bytes: ByteArray) {
        val isJpeg get() = mime == "image/jpeg"
        val isSquare get() = bitmap.width == bitmap.height
    }

    /** JPG, PNG, WEBP, GIF, BMP, HEIF - amit az Android dekodolni tud. SVG-t nem. */
    suspend fun loadCover(ctx: Context, uri: Uri): CoverSource = withContext(Dispatchers.IO) {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException(tr("A kép nem olvasható."))
        fromBytes(bytes, ctx.contentResolver.getType(uri))
    }

    fun fromBytes(bytes: ByteArray, typeHint: String?): CoverSource {
        val bitmap = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { d, _, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull() ?: throw IllegalStateException(tr("A kép nem olvasható."))
        return CoverSource(bitmap, sniffMime(bytes) ?: typeHint ?: "image/unknown", bytes)
    }

    private fun sniffMime(b: ByteArray): String? = when {
        b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "image/jpeg"
        b.size > 8 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() -> "image/png"
        b.size > 12 && String(b, 8, 4, Charsets.ISO_8859_1) == "WEBP" -> "image/webp"
        b.size > 3 && String(b, 0, 3, Charsets.ISO_8859_1) == "GIF" -> "image/gif"
        b.size > 2 && b[0] == 'B'.code.toByte() && b[1] == 'M'.code.toByte() -> "image/bmp"
        else -> null
    }

    fun formatLabel(mime: String): String = when (mime) {
        "image/jpeg" -> "JPG"; "image/png" -> "PNG"; "image/webp" -> "WEBP"; "image/gif" -> "GIF"; "image/bmp" -> "BMP"
        else -> mime.substringAfter('/').uppercase()
    }

    fun hasTransparency(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        val small = Bitmap.createScaledBitmap(bitmap, 64, 64, false)
        for (y in 0 until 64) for (x in 0 until 64) if ((small.getPixel(x, y) ushr 24) < 250) return true
        return false
    }

    /**
     * Mentesi formatum: legfeljebb 1000 px, negyzetre vagva (ha kertek), JPG eseten
     * fekete hatterrel, 90-es minoseggel. A kicsi, vagas nelkuli JPG valtozatlan marad.
     */
    fun encode(src: CoverSource, png: Boolean, crop: Boolean): Pair<String, ByteArray> {
        val w = src.bitmap.width
        val h = src.bitmap.height
        val square = crop && w != h
        if (!png && src.isJpeg && !square && maxOf(w, h) <= COVER_MAX) return "image/jpeg" to src.bytes
        val side = minOf(w, h)
        val from = if (square) Rect((w - side) / 2, (h - side) / 2, (w - side) / 2 + side, (h - side) / 2 + side) else Rect(0, 0, w, h)
        val scale = minOf(1f, COVER_MAX.toFloat() / maxOf(from.width(), from.height()))
        val outW = maxOf(1, (from.width() * scale).toInt())
        val outH = maxOf(1, (from.height() * scale).toInt())
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (!png) canvas.drawColor(android.graphics.Color.BLACK)
        canvas.drawBitmap(src.bitmap, from, Rect(0, 0, outW, outH), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        val stream = ByteArrayOutputStream()
        out.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, stream)
        return (if (png) "image/png" else "image/jpeg") to stream.toByteArray()
    }

    fun isSquare(data: ByteArray): Boolean {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, o)
        return o.outWidth > 0 && o.outWidth == o.outHeight
    }
}

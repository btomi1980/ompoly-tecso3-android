package hu.ompolytecso.android.tag

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * ID3v2 cimke olvasasa es irasa (a PC-s id3-tag-editor.js mintajara).
 * Mindig ID3v2.3-at ir, a szovegeket UTF-16-tal (ekezetek). Az ismeretlen
 * kereteket valtozatlanul megtartja.
 *
 * Borito: tobb kep is lehet, tipus szerint (3 = elolap, 4 = hatlap, 6 = lemez);
 * az elolap mindig elsonek kerul a cimkebe, mert a "buta" lejatszok az elso
 * kepet mutatjak.
 *
 * Rejtett kulcs: TXXX "YouTube ID" - errol ismeri fel a program a letoltott
 * MP3-at a keresesi talalatok kozott. A felhasznalo az appban nem latja.
 */
object Id3 {
    const val YOUTUBE_ID_DESC = "YouTube ID"
    const val OMPOLY_URL = "https://www.ompolytecso.hu"
    const val FRONT = 3
    const val BACK = 4
    const val DISC = 6

    class Frame(val id: String, var body: ByteArray)
    class Picture(val type: Int, val mime: String, val data: ByteArray)

    class Tag(val frames: MutableList<Frame> = mutableListOf()) {
        fun text(id: String): String = frames.firstOrNull { it.id == id }?.let { decodeText(it.body) } ?: ""

        /** Ures ertek = a keret torlese. */
        fun setText(id: String, value: String) {
            frames.removeAll { it.id == id }
            if (value.isNotBlank()) frames += Frame(id, textBody(value.trim()))
        }

        fun userText(desc: String): String =
            frames.filter { it.id == "TXXX" }.map { parseTxxx(it.body) }.firstOrNull { it.first == desc }?.second ?: ""

        fun setUserText(desc: String, value: String) {
            frames.removeAll { it.id == "TXXX" && parseTxxx(it.body).first == desc }
            if (value.isNotBlank()) frames += Frame("TXXX", txxxBody(desc, value))
        }

        fun allUserTexts(): List<String> = frames.filter { it.id == "TXXX" }.map { parseTxxx(it.body).second }

        fun comment(): String = frames.firstOrNull { it.id == "COMM" }?.let { parseComm(it.body) } ?: ""

        fun setComment(value: String) {
            frames.removeAll { it.id == "COMM" }
            if (value.isNotBlank()) frames += Frame("COMM", commBody(value))
        }

        /** Az Ompoly-Tecso URL (WXXX, ures leirassal) - pontosan egy peldanyban. */
        fun setOmpolyUrl() {
            frames.removeAll { it.id == "WXXX" && parseWxxx(it.body).first.isEmpty() }
            frames += Frame("WXXX", wxxxBody("", OMPOLY_URL))
        }

        fun urls(): List<String> = frames.filter { it.id == "WXXX" }.map { parseWxxx(it.body).second }

        fun pictures(): List<Picture> = frames.filter { it.id == "APIC" }.mapNotNull { parseApic(it.body) }

        /** A kepeket mindig elolap, hatlap, lemez sorrendben irjuk, utana a tobbi. */
        fun setPictures(list: List<Picture>) {
            frames.removeAll { it.id == "APIC" }
            val ordered = list.sortedBy { when (it.type) { FRONT -> 0; BACK -> 1; DISC -> 2; else -> 3 } }
            frames += ordered.map { Frame("APIC", apicBody(it)) }
        }

        /** Kulcs: elobb a rejtett TXXX, aztan barmilyen YouTube-link a cimkeben. */
        fun youtubeId(): String {
            youtubeIdFromText(userText(YOUTUBE_ID_DESC)).let { if (it.isNotEmpty()) return it }
            val candidates = listOf(comment()) + allUserTexts() + urls()
            for (c in candidates) {
                if (!c.contains("youtu", ignoreCase = true)) continue
                val id = youtubeIdFromText(c)
                if (id.isNotEmpty()) return id
            }
            return ""
        }

        /** Letolteskori pecset: rejtett kulcs, link a Megjegyzesben, Ompoly-Tecso URL. */
        fun stamp(videoId: String, url: String) {
            if (videoId.isNotEmpty()) setUserText(YOUTUBE_ID_DESC, videoId)
            if (url.isNotBlank() && comment().isBlank()) setComment(url)
            setOmpolyUrl()
        }

        fun toBytes(): ByteArray {
            val content = ByteArrayOutputStream()
            for (f in frames) {
                val s = f.body.size
                content.write(f.id.toByteArray(Charsets.ISO_8859_1))
                content.write(byteArrayOf((s ushr 24).toByte(), (s ushr 16).toByte(), (s ushr 8).toByte(), s.toByte(), 0, 0))
                content.write(f.body)
            }
            val size = content.size()
            val header = byteArrayOf(
                'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0,
                ((size shr 21) and 0x7F).toByte(), ((size shr 14) and 0x7F).toByte(),
                ((size shr 7) and 0x7F).toByte(), (size and 0x7F).toByte()
            )
            return header + content.toByteArray()
        }
    }

    // ------------------------------------------------------------ beolvasas

    /** A cimke teljes merete bajtban (fejlec + keretek), vagy 0, ha nincs ID3v2. */
    fun tagSize(head: ByteArray): Int {
        if (head.size < 10 || head[0] != 'I'.code.toByte() || head[1] != 'D'.code.toByte() || head[2] != '3'.code.toByte()) return 0
        val footer = if ((head[5].toInt() and 0x10) != 0) 10 else 0
        return 10 + syncsafe(head, 6) + footer
    }

    /** Csak a cimkeblokk beolvasasa egy folyambol (nem az egesz MP3). */
    fun readTagBlock(input: InputStream): ByteArray? {
        val head = ByteArray(10)
        if (readFully(input, head) < 10) return null
        val total = tagSize(head)
        if (total <= 10) return null
        val rest = ByteArray(total - 10)
        val n = readFully(input, rest)
        return head + rest.copyOf(n)
    }

    /** Teljes fajl -> (cimke, a hang kezdete). Ha nincs cimke, ures Tag. */
    fun parse(file: ByteArray): Pair<Tag, Int> {
        val total = tagSize(file)
        if (total == 0) return Tag() to 0
        return parseBlock(file) to minOf(total, file.size)
    }

    fun parseBlock(buf: ByteArray): Tag {
        val tag = Tag()
        if (buf.size < 10) return tag
        val version = buf[3].toInt()
        val flags = buf[5].toInt()
        // v2.2 es "unsynchronisation": nem bontjuk, ures cimkekent kezeljuk
        if (version < 3 || (flags and 0x80) != 0) return tag
        val end = minOf(buf.size, 10 + syncsafe(buf, 6))
        var off = 10
        if ((flags and 0x40) != 0) off += if (version == 4) syncsafe(buf, 10) else u32(buf, 10) + 4
        while (off + 10 <= end) {
            val id = String(buf, off, 4, Charsets.ISO_8859_1)
            if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) break
            val size = if (version == 4) syncsafe(buf, off + 4) else u32(buf, off + 4)
            if (size <= 0 || off + 10 + size > end) break
            var body = buf.copyOfRange(off + 10, off + 10 + size)
            // v2.4 szovegkeret UTF-8-cal: v2.3-ban UTF-16-ra alakitjuk
            if (version == 4 && id.startsWith("T") && id != "TXXX" && body.isNotEmpty() && body[0].toInt() == 3) {
                body = textBody(decodeText(body))
            }
            tag.frames += Frame(id, body)
            off += 10 + size
        }
        return tag
    }

    fun youtubeIdFromText(value: String): String {
        val t = value.trim()
        Regex("(?:[?&]v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])").find(t)?.let { return it.groupValues[1] }
        return if (Regex("^[A-Za-z0-9_-]{11}$").matches(t)) t else ""
    }

    // ------------------------------------------------------------ keretek

    private fun textBody(text: String): ByteArray =
        byteArrayOf(1, 0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)

    private fun txxxBody(desc: String, value: String): ByteArray =
        byteArrayOf(1) + utf16z(desc) + utf16(value)

    private fun commBody(text: String): ByteArray =
        byteArrayOf(1) + "eng".toByteArray(Charsets.ISO_8859_1) + utf16z("") + utf16(text)

    private fun wxxxBody(desc: String, url: String): ByteArray =
        byteArrayOf(0) + desc.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) + url.toByteArray(Charsets.ISO_8859_1)

    private fun apicBody(p: Picture): ByteArray =
        byteArrayOf(0) + p.mime.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0, p.type.toByte(), 0) + p.data

    private fun utf16(s: String) = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + s.toByteArray(Charsets.UTF_16LE)
    private fun utf16z(s: String) = utf16(s) + byteArrayOf(0, 0)

    /** Szoveg dekodolasa a kodolasi bajt szerint (0 = Latin-1, 1/2 = UTF-16, 3 = UTF-8). */
    private fun decode(enc: Int, b: ByteArray, from: Int, to: Int): String {
        if (from >= to) return ""
        return when (enc) {
            1 -> String(b, from, to - from, Charsets.UTF_16)
            2 -> String(b, from, to - from, Charsets.UTF_16BE)
            3 -> String(b, from, to - from, Charsets.UTF_8)
            else -> String(b, from, to - from, Charsets.ISO_8859_1)
        }.trimEnd('\u0000')
    }

    /** A lezaro nulla(k) helye: UTF-16-nal paros pozicion ket nulla. */
    private fun terminator(enc: Int, b: ByteArray, from: Int): Int {
        if (enc == 1 || enc == 2) {
            var i = from
            while (i + 1 < b.size) { if (b[i].toInt() == 0 && b[i + 1].toInt() == 0) return i; i += 2 }
            return b.size
        }
        var i = from
        while (i < b.size) { if (b[i].toInt() == 0) return i; i++ }
        return b.size
    }

    private fun nullSize(enc: Int) = if (enc == 1 || enc == 2) 2 else 1

    private fun decodeText(body: ByteArray): String {
        if (body.isEmpty()) return ""
        val enc = body[0].toInt()
        // tobb erteket (nullaval elvalasztva) az elsore szukitunk
        val end = terminator(enc, body, 1)
        return decode(enc, body, 1, end).trim()
    }

    private fun parseTxxx(body: ByteArray): Pair<String, String> {
        if (body.isEmpty()) return "" to ""
        val enc = body[0].toInt()
        val dEnd = terminator(enc, body, 1)
        val vStart = minOf(body.size, dEnd + nullSize(enc))
        return decode(enc, body, 1, dEnd) to decode(enc, body, vStart, terminator(enc, body, vStart))
    }

    private fun parseComm(body: ByteArray): String {
        if (body.size < 4) return ""
        val enc = body[0].toInt()
        val dEnd = terminator(enc, body, 4)
        val vStart = minOf(body.size, dEnd + nullSize(enc))
        return decode(enc, body, vStart, body.size).trim()
    }

    private fun parseWxxx(body: ByteArray): Pair<String, String> {
        if (body.isEmpty()) return "" to ""
        val enc = body[0].toInt()
        val dEnd = terminator(enc, body, 1)
        val uStart = minOf(body.size, dEnd + nullSize(enc))
        return decode(enc, body, 1, dEnd) to decode(0, body, uStart, body.size)
    }

    private fun parseApic(body: ByteArray): Picture? {
        if (body.size < 4) return null
        val enc = body[0].toInt()
        val mimeEnd = terminator(0, body, 1)
        if (mimeEnd + 2 > body.size) return null
        var mime = String(body, 1, mimeEnd - 1, Charsets.ISO_8859_1).trim().lowercase()
        if (!mime.contains('/')) mime = "image/" + (if (mime == "jpg" || mime.isEmpty()) "jpeg" else mime)
        if (mime == "image/jpg") mime = "image/jpeg"
        val type = body[mimeEnd + 1].toInt() and 0xFF
        val dEnd = terminator(enc, body, mimeEnd + 2)
        val dataStart = minOf(body.size, dEnd + nullSize(enc))
        val data = body.copyOfRange(dataStart, body.size)
        return if (data.isEmpty()) null else Picture(type, mime, data)
    }

    private fun syncsafe(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0x7F) shl 21) or ((b[o + 1].toInt() and 0x7F) shl 14) or
            ((b[o + 2].toInt() and 0x7F) shl 7) or (b[o + 3].toInt() and 0x7F)

    private fun u32(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or
            ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)

    private fun readFully(input: InputStream, buf: ByteArray): Int {
        var n = 0
        while (n < buf.size) {
            val r = input.read(buf, n, buf.size - n)
            if (r < 0) break
            n += r
        }
        return n
    }
}

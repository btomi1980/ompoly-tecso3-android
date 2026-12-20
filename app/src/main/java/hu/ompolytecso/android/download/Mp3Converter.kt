package hu.ompolytecso.android.download

import hu.ompolytecso.android.tag.Id3
import hu.ompolytecso.android.i18n.tr

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder

/**
 * Hangfajl -> MP3 (LAME, allando bitrata: 128 / 192 / 256 / 320 kbps).
 * A telefon dekodolja (MediaCodec), a LAME kodolja; ID3v2.3 cimke cimmel,
 * eloadoval es boritokeppel, a vegen pontos Xing/LAME fejleccel.
 */
object Mp3Converter {

    fun convert(
        input: File,
        output: File,
        title: String,
        artist: String,
        coverJpeg: ByteArray?,
        bitrateKbps: Int = 320,
        url: String = "",
        onProgress: (Float) -> Unit
    ) {
        val ex = MediaExtractor()
        ex.setDataSource(input.absolutePath)
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error(tr("Nincs hangsáv a fájlban"))
        ex.selectTrack(track)
        val inFmt = ex.getTrackFormat(track)
        val durUs = if (inFmt.containsKey(MediaFormat.KEY_DURATION)) inFmt.getLong(MediaFormat.KEY_DURATION) else 0L

        var rate = inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var srcChannels = inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var isFloat = false

        val codec = MediaCodec.createDecoderByType(inFmt.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(inFmt, null, null, 0)
        codec.start()

        var lame: LameEncoder? = null
        var outBuf = ByteArray(64 * 1024)
        val info = MediaCodec.BufferInfo()

        try {
            RandomAccessFile(output, "rw").use { raf ->
                raf.setLength(0)
                raf.write(id3v2(title, artist, coverJpeg, url))
                val audioStart = raf.filePointer

                var inDone = false
                var outDone = false
                while (!outDone) {
                    if (!inDone) {
                        val i = codec.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            val buf = codec.getInputBuffer(i)!!
                            val n = ex.readSampleData(buf, 0)
                            if (n < 0) {
                                codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inDone = true
                            } else {
                                codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                                ex.advance()
                            }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, 10_000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        srcChannels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    } else if (o >= 0) {
                        if (info.size > 0) {
                            val buf = codec.getOutputBuffer(o)!!
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            buf.order(ByteOrder.LITTLE_ENDIAN)
                            val raw: ShortArray = if (isFloat) {
                                val fb = buf.asFloatBuffer()
                                ShortArray(fb.remaining()) { (fb.get().coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
                            } else {
                                val sb = buf.asShortBuffer()
                                ShortArray(sb.remaining()).also { sb.get(it) }
                            }
                            val outCh = if (srcChannels >= 2) 2 else 1
                            val pcm = if (srcChannels > 2) downmix(raw, srcChannels) else raw
                            val frames = pcm.size / outCh
                            val enc = lame ?: LameEncoder(rate, outCh, bitrateKbps).also { lame = it }
                            val need = (frames * 1.25).toInt() + 7200
                            if (outBuf.size < need) outBuf = ByteArray(need)
                            val n = enc.encode(pcm, frames, outBuf)
                            if (n < 0) error(tr("MP3-kódolási hiba ({0})", n))
                            raf.write(outBuf, 0, n)
                            if (durUs > 0) onProgress((info.presentationTimeUs.toFloat() / durUs).coerceIn(0f, 1f))
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                    }
                }

                val enc = lame ?: error(tr("Üres hangsáv"))
                val n = enc.flush(outBuf)
                if (n > 0) raf.write(outBuf, 0, n)
                // A helyorzo Xing-keret helyere a vegleges fejlec
                val tagLen = enc.lameTag(outBuf)
                if (tagLen > 0) {
                    raf.seek(audioStart)
                    raf.write(outBuf, 0, tagLen)
                }
            }
        } finally {
            lame?.close()
            runCatching { codec.stop() }
            codec.release()
            ex.release()
        }
    }

    /** Tobbcsatornas hangbol az elso ket csatorna. */
    private fun downmix(src: ShortArray, ch: Int): ShortArray {
        val frames = src.size / ch
        return ShortArray(frames * 2) { i -> src[(i / 2) * ch + (i % 2)] }
    }

    // ------------------------------------------------------------ ID3v2.3

    /**
     * Cim, eloado, elolap - es a "pecset": a rejtett YouTube-kulcs (TXXX), a videolink
     * a Megjegyzesben es az Ompoly-Tecso URL (WXXX). A kulcsrol ismeri fel a program a
     * letoltott MP3-at a keresesi talalatok kozott (lasd tag/Mp3Library).
     */
    private fun id3v2(title: String, artist: String, coverJpeg: ByteArray?, url: String): ByteArray {
        val tag = Id3.Tag()
        tag.setText("TIT2", title)
        tag.setText("TPE1", artist)
        tag.stamp(Id3.youtubeIdFromText(url), url)
        if (coverJpeg != null) tag.setPictures(listOf(Id3.Picture(Id3.FRONT, "image/jpeg", coverJpeg)))
        return tag.toBytes()
    }
}

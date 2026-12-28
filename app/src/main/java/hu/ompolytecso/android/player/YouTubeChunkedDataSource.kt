package hu.ompolytecso.android.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource

/**
 * YouTube-stream darabokban (a NewPipe modszere).
 *
 * A googlevideo.com a nagy, egyben kert letoltest lelassitja vagy megszakitja –
 * ettol akad meg a lejatszas nehany masodperc utan. Ezert a stream-et kis
 * darabokban kerjuk: "&range=kezdet-veg&rn=sorszam" parameterrel, egymas utan.
 * Mas cimeknel (pl. helyi fajl) a kerest valtozatlanul tovabbadjuk.
 */
@OptIn(UnstableApi::class)
class YouTubeChunkedDataSource(
    private val http: HttpDataSource,
    private val fallback: DataSource
) : BaseDataSource(true) {

    private var delegate: DataSource? = null      // nem YouTube-cimnel
    private var uri: Uri? = null
    private var baseUrl: String = ""
    private var position = 0L                     // a kovetkezo olvasando bajt
    private var end = C.LENGTH_UNSET.toLong()     // kizarolagos vege, ha ismert
    private var chunkOpen = false
    private var chunkEnd = 0L
    private var requestNo = 0
    private var transferring = false              // transferStarted() utan, transferEnded()-ig

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        val host = dataSpec.uri.host ?: ""
        // Csak az egyben letoltheto stream-linkeket daraboljuk (?...itag=...); a HLS-lista es
        // -darabok (utvonalban kodolt parameterek) valtozatlanul mennek
        if (!host.endsWith("googlevideo.com") || dataSpec.uri.getQueryParameter("itag") == null) {
            val d = fallback
            delegate = d
            return d.open(dataSpec)
        }
        transferInitializing(dataSpec)
        baseUrl = dataSpec.uri.toString()
        position = dataSpec.position
        // A teljes meret a "clen" parameterben van
        val total = dataSpec.uri.getQueryParameter("clen")?.toLongOrNull()
        end = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> position + dataSpec.length
            total != null -> total
            else -> C.LENGTH_UNSET.toLong()
        }
        openChunk()
        transferStarted(dataSpec)
        transferring = true
        return if (end != C.LENGTH_UNSET.toLong()) end - position else C.LENGTH_UNSET.toLong()
    }

    private fun openChunk() {
        val last = if (end != C.LENGTH_UNSET.toLong()) minOf(position + CHUNK, end) - 1 else position + CHUNK - 1
        val sep = if (baseUrl.contains('?')) '&' else '?'
        val url = "$baseUrl${sep}range=$position-$last&rn=${requestNo++}"
        http.open(DataSpec.Builder().setUri(url).build())
        chunkEnd = last + 1
        chunkOpen = true
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        delegate?.let { return it.read(buffer, offset, length) }
        if (length == 0) return 0
        while (true) {
            if (end != C.LENGTH_UNSET.toLong() && position >= end) return C.RESULT_END_OF_INPUT
            if (!chunkOpen) openChunk()
            val n = http.read(buffer, offset, length)
            if (n == C.RESULT_END_OF_INPUT) {
                http.close()
                chunkOpen = false
                // A darab rovidebb lett a kertnel: ismeretlen meretnel ez a vege
                if (end == C.LENGTH_UNSET.toLong() && position < chunkEnd) return C.RESULT_END_OF_INPUT
                continue
            }
            position += n
            bytesTransferred(n)
            return n
        }
    }

    override fun getUri(): Uri? = delegate?.uri ?: uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegate?.responseHeaders ?: http.responseHeaders

    override fun close() {
        uri = null
        delegate?.let {
            delegate = null
            it.close()
            return
        }
        if (chunkOpen) {
            chunkOpen = false
            http.close()
        }
        // Csak a sajat (darabolt) atvitelnel, es csak egyszer: a HLS-darabok a fallback-en mennek,
        // es a lejatszo tobbszor is hivhatja a close()-t (ez okozta a NullPointerExceptiont)
        if (transferring) {
            transferring = false
            transferEnded()
        }
    }

    class Factory(
        private val httpFactory: HttpDataSource.Factory,
        private val fallbackFactory: DataSource.Factory
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            YouTubeChunkedDataSource(httpFactory.createDataSource(), fallbackFactory.createDataSource())
    }

    companion object {
        /** 1 MB-os darabok: gyors indulas, a YouTube nem fojtja vissza. */
        private const val CHUNK = 1L * 1024 * 1024
    }
}

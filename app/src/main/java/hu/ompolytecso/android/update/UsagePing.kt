package hu.ompolytecso.android.update

import android.content.Context
import hu.ompolytecso.android.BuildConfig
import hu.ompolytecso.android.data.OkHttpDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID

/**
 * Nevtelen hasznalati jelzes (2026-12-18), a PC-s src/main/usage-ping.js mintajara.
 * Minden inditaskor egy jelzes megy a NAS-nak: elso inditas-e, az appverzio es egy
 * VELETLEN telepitesi szam. Ez semmibol nem szarmazik (nem a telefonbol, nem a
 * fiokbol); ujratelepiteskor uj szam keletkezik. A Beallitasok Nevjegy resze mutatja,
 * hogy tiltakozaskor meg lehessen adni. Az orszagot es a varost a Cloudflare adja a
 * kereshez; az IP-cim nem tarolodik. Hiba eseten csendben kimarad.
 */
object UsagePing {
    private const val URL = "https://ompolytecso.hu/api/v1/ping"
    private val ID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("usage_ping", Context.MODE_PRIVATE)

    /** A telepitesi szam: ha meg nincs, most keletkezik (es elmentodik). */
    fun installId(ctx: Context): String {
        val p = prefs(ctx)
        p.getString("id", null)?.takeIf { ID.matches(it) }?.let { return it }
        val id = UUID.randomUUID().toString()
        p.edit().putString("id", id).apply()
        return id
    }

    suspend fun send(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val p = prefs(ctx)
            val id = installId(ctx)
            val first = !p.getBoolean("installedSent", false)
            val body = JSONObject()
                .put("first", first)
                .put("version", BuildConfig.VERSION_NAME)
                .put("id", id)
                .put("platform", "android")
                .toString()
                .toRequestBody("application/json".toMediaType())
            val req = Request.Builder().url(URL).post(body)
                .header("User-Agent", "Ompoly-Tecso-3-Android")
                .build()
            OkHttpDownloader.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching false
            }
            p.edit().putBoolean("installedSent", true).apply()
            true
        }.getOrDefault(false)
    }
}

package hu.ompolytecso.android.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * A plazma-csuszkak fenye savonkent (PC: dj-settings-v2.js, plasma.profiles).
 * Minden savnak sajat hullam / sebesseg / feny / szinintenzitas / vastagsag erteke van,
 * es iranyonkent (main, tempon negative / positive, crossfaderen left / right) 1-3 szine.
 * A Master nem allithato: mindig zold - sarga - piros.
 */
data class PlasmaScheme(val mode: Int, val colors: List<String>) {
    fun active(): List<String> = colors.take(mode.coerceIn(1, 3))
}

data class PlasmaProfile(
    val wave: Int = 4, val speed: Int = 20, val glow: Int = 32, val intensity: Int = 100, val thickness: Int = 4,
    val schemes: Map<String, PlasmaScheme>
)

object PlasmaSettings {
    /** Szerkesztheto savok: kulcs, felirat, iranyok (kulcs, felirat). */
    val TARGETS: List<Triple<String, String, List<Pair<String, String>>>> = listOf(
        Triple("playA", "[A] Indító", listOf("main" to "")),
        Triple("volA", "[A] Hangerő", listOf("main" to "")),
        Triple("tempoA", "[A] Tempó", listOf("negative" to "− irány", "positive" to "+ irány")),
        Triple("playB", "[B] Indító", listOf("main" to "")),
        Triple("volB", "[B] Hangerő", listOf("main" to "")),
        Triple("tempoB", "[B] Tempó", listOf("negative" to "− irány", "positive" to "+ irány")),
        Triple("cross", "Crossfader", listOf("left" to "A / bal", "right" to "B / jobb")),
        Triple("master", "Master", listOf("main" to ""))
    )

    val MASTER: PlasmaProfile = PlasmaProfile(schemes = mapOf("main" to PlasmaScheme(3, listOf("#2bd97c", "#ffe24a", "#ff4a37"))))

    private fun scheme(vararg c: String) = PlasmaScheme(c.size, c.toList() + List(3 - c.size) { c.last() })

    val DEFAULTS: Map<String, PlasmaProfile> = mapOf(
        "playA" to PlasmaProfile(schemes = mapOf("main" to scheme("#4fe3ff"))),
        "playB" to PlasmaProfile(schemes = mapOf("main" to scheme("#4fe3ff"))),
        "volA" to PlasmaProfile(schemes = mapOf("main" to scheme("#2bd97c", "#44ff9c"))),
        "volB" to PlasmaProfile(schemes = mapOf("main" to scheme("#2bd97c", "#44ff9c"))),
        "tempoA" to PlasmaProfile(schemes = mapOf("negative" to scheme("#4da8ff"), "positive" to scheme("#45ff9c"))),
        "tempoB" to PlasmaProfile(schemes = mapOf("negative" to scheme("#4da8ff"), "positive" to scheme("#45ff9c"))),
        "cross" to PlasmaProfile(schemes = mapOf("left" to scheme("#2bff88"), "right" to scheme("#6ec1ff"))),
        "master" to MASTER
    )

    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(DEFAULTS)
    val state: StateFlow<Map<String, PlasmaProfile>> = _state

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("plasma", Context.MODE_PRIVATE)
        val raw = prefs.getString("profiles", null) ?: return
        runCatching {
            val o = JSONObject(raw)
            val out = DEFAULTS.toMutableMap()
            for ((key, def) in DEFAULTS) {
                val p = o.optJSONObject(key) ?: continue
                val sch = p.optJSONObject("schemes")
                val schemes = def.schemes.mapValues { (dir, d) ->
                    val s = sch?.optJSONObject(dir) ?: return@mapValues d
                    val arr = s.optJSONArray("colors")
                    val cols = (0 until 3).map { i -> arr?.optString(i)?.takeIf { it.startsWith("#") } ?: d.colors[i] }
                    PlasmaScheme(s.optInt("mode", d.mode).coerceIn(1, 3), cols)
                }
                out[key] = PlasmaProfile(
                    p.optInt("wave", 4), p.optInt("speed", 20), p.optInt("glow", 32),
                    p.optInt("intensity", 100), p.optInt("thickness", 4), if (key == "master") MASTER.schemes else schemes
                )
            }
            _state.value = out
        }
    }

    fun update(key: String, profile: PlasmaProfile) {
        // a Master szinei fixek: zold - sarga - piros, csak a mozgasa allithato
        val fixed = if (key == "master") profile.copy(schemes = MASTER.schemes) else profile
        val next = _state.value + (key to fixed)
        _state.value = next
        if (!::prefs.isInitialized) return
        val o = JSONObject()
        for ((k, p) in next) {
            val sch = JSONObject()
            for ((dir, s) in p.schemes) sch.put(dir, JSONObject().put("mode", s.mode).put("colors", JSONArray(s.colors)))
            o.put(k, JSONObject().put("wave", p.wave).put("speed", p.speed).put("glow", p.glow)
                .put("intensity", p.intensity).put("thickness", p.thickness).put("schemes", sch))
        }
        prefs.edit().putString("profiles", o.toString()).apply()
    }

}

package hu.ompolytecso.android.i18n

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * Forditas a PC-s mintajara: a program magyarul van megirva, a magyar szoveg maga a kulcs
 * (szokozok osszevonva); {0}, {1}… a valtozo reszek helye. Nyelvenkent egy szotar:
 * assets/i18n/<kod>.json ({"magyar": "forditas"}). A hianyzo szovegeket a
 * files/i18n-missing-<kod>.txt gyujti (mint a PC-n).
 */
object I18n {
    class Lang(val code: String, val name: String, val flag: String)

    /** A PC-s 23 nyelv + magyar, a nyelvek sajat nevevel. */
    val LANGS = listOf(
        Lang("hu", "Magyar", "🇭🇺"), Lang("en", "English", "🇬🇧"), Lang("de", "Deutsch", "🇩🇪"),
        Lang("fr", "Français", "🇫🇷"), Lang("es", "Español", "🇪🇸"), Lang("it", "Italiano", "🇮🇹"),
        Lang("pt", "Português", "🇵🇹"), Lang("nl", "Nederlands", "🇳🇱"), Lang("pl", "Polski", "🇵🇱"),
        Lang("cs", "Čeština", "🇨🇿"), Lang("hr", "Hrvatski", "🇭🇷"), Lang("sl", "Slovenščina", "🇸🇮"),
        Lang("sr", "Српски", "🇷🇸"), Lang("bg", "Български", "🇧🇬"), Lang("ru", "Русский", "🇷🇺"),
        Lang("el", "Ελληνικά", "🇬🇷"), Lang("tr", "Türkçe", "🇹🇷"), Lang("sv", "Svenska", "🇸🇪"),
        Lang("no", "Norsk", "🇳🇴"), Lang("da", "Dansk", "🇩🇰"), Lang("fi", "Suomi", "🇫🇮"),
        Lang("et", "Eesti", "🇪🇪"), Lang("lv", "Latviešu", "🇱🇻"), Lang("lt", "Lietuvių", "🇱🇹")
    )

    /** Az aktualis nyelv kodja (allapot: a felulet valtaskor magatol ujrarajzolodik). */
    var lang by mutableStateOf("hu")
        private set
    private var dict: Map<String, String> = emptyMap()
    private var app: Context? = null
    private val missing = HashSet<String>()
    private val WS = Regex("\\s+")

    fun init(ctx: Context) {
        app = ctx.applicationContext
        val saved = prefs()?.getString("lang", null)
        // elso indulaskor a telefon nyelve (ha a 24 kozott van), kulonben angol
        val code = saved ?: detect()
        load(code)
        lang = code
    }

    private fun prefs() = app?.getSharedPreferences("i18n", Context.MODE_PRIVATE)

    private fun detect(): String {
        val sys = android.content.res.Resources.getSystem().configuration.locales[0].language
        val c = when (sys) { "nb", "nn" -> "no"; else -> sys }
        return if (LANGS.any { it.code == c }) c else "en"
    }

    fun set(code: String) {
        if (LANGS.none { it.code == code }) return
        prefs()?.edit()?.putString("lang", code)?.apply()
        load(code)
        lang = code
    }

    fun current(): Lang = LANGS.firstOrNull { it.code == lang } ?: LANGS[0]

    private fun load(code: String) {
        missing.clear()
        dict = if (code == "hu") emptyMap() else runCatching {
            val text = app!!.assets.open("i18n/$code.json").bufferedReader().use { it.readText() }
            val o = JSONObject(text)
            buildMap { for (k in o.keys()) put(k, o.getString(k)) }
        }.getOrDefault(emptyMap())
    }

    /** A magyar szoveg forditasa; {0}, {1}… helyere az [args] kerul. */
    fun tr(text: String, vararg args: Any?): String {
        val l = lang   // allapot-olvasas: nyelvvaltaskor ujrarajzol
        val key = text.replace(WS, " ").trim()
        var out = if (l == "hu") text else dict[key]?.let { t ->
            // a forrasszoveg szeli szokozei megmaradnak (pl. "MP3 LETÖLTÉS · " + nev)
            val lead = if (t.firstOrNull()?.isWhitespace() == true) "" else text.takeWhile { it.isWhitespace() }
            val trail = if (t.lastOrNull()?.isWhitespace() == true) "" else text.takeLastWhile { it.isWhitespace() }
            lead + t + trail
        } ?: run { noteMissing(l, key); text }
        for (i in args.indices) out = out.replace("{$i}", args[i]?.toString() ?: "")
        return out
    }

    private fun noteMissing(l: String, key: String) {
        if (key.isEmpty() || !missing.add(key)) return
        runCatching { java.io.File(app!!.filesDir, "i18n-missing-$l.txt").appendText(key + "\n") }
    }
}

/** Rovid alak: tr("magyar szoveg {0}", ertek). */
fun tr(text: String, vararg args: Any?): String = I18n.tr(text, *args)

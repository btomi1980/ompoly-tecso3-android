package hu.ompolytecso.android.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.webkit.CookieManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Opcionalis YouTube-bejelentkezes (Google-fiok) a korhatáros videokhoz.
 * A jelszot az app nem latja: a Google sajat oldalan lep be a felhasznalo, mi csak a
 * YouTube-sutit mentjuk, titkositva (Android Keystore). A sutit CSAK korhatáros videonal
 * hasznaljuk (yt-dlp --cookies); a telefont nem hagyja el, a hibajelentesbe nem kerul.
 */
object YouTubeAuth {
    private const val KEY_ALIAS = "ompoly_yt_cookies"
    private const val FILE = "yt-cookies.bin"
    const val LOGIN_URL =
        "https://accounts.google.com/ServiceLogin?service=youtube&passive=true&continue=https%3A%2F%2Fm.youtube.com%2F"

    private lateinit var app: Context
    private val _loggedIn = MutableStateFlow(false)
    val loggedIn: StateFlow<Boolean> get() = _loggedIn

    /** Korhatáros videonal a fokepernyo felajanlja a bejelentkezest. */
    enum class Prompt { LOGIN, RELOGIN }
    private val _prompt = MutableStateFlow<Prompt?>(null)
    val prompt: StateFlow<Prompt?> get() = _prompt
    fun askLogin() { _prompt.value = Prompt.LOGIN }
    fun askRelogin() { _prompt.value = Prompt.RELOGIN }
    fun hidePrompt() { _prompt.value = null }

    /** Bejelentkezve, de a YouTube a sutivel sem adta ki (lejart, vagy nincs korellenorzes). */
    class LoginFailedException(cause: Throwable?) : Exception("YouTube login did not unlock the video", cause)

    fun init(ctx: Context) {
        app = ctx.applicationContext
        _loggedIn.value = file().exists()
    }

    private fun file() = File(app.noBackupFilesDir, FILE)

    /** A WebView sutijeibol: be van-e jelentkezve a YouTube-on. */
    fun webViewHasLogin(): Boolean {
        val c = CookieManager.getInstance().getCookie("https://www.youtube.com") ?: return false
        return LOGIN_COOKIES.any { name -> c.split(';').any { it.trim().startsWith("$name=") } }
    }

    /** A WebView YouTube-sutijeinek mentese (Netscape cookies.txt, titkositva). */
    fun saveFromWebView(): Boolean {
        val cm = CookieManager.getInstance()
        cm.flush()
        val raw = cm.getCookie("https://www.youtube.com") ?: return false
        val expiry = System.currentTimeMillis() / 1000 + 180L * 24 * 3600
        val lines = raw.split(';').mapNotNull { part ->
            val p = part.trim()
            val i = p.indexOf('=')
            if (i <= 0) null else ".youtube.com\tTRUE\t/\tTRUE\t$expiry\t${p.substring(0, i)}\t${p.substring(i + 1)}"
        }
        if (lines.none { l -> LOGIN_COOKIES.any { l.contains("\t$it\t") } }) return false
        writeEncrypted(("# Netscape HTTP Cookie File\n" + lines.joinToString("\n") + "\n").toByteArray())
        _loggedIn.value = true
        _prompt.value = null
        return true
    }

    fun logout() {
        file().delete()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        _loggedIn.value = false
    }

    /**
     * A sutifajl ideiglenesen, sima szovegkent a yt-dlp-nek (az frissitheti is);
     * utana visszatitkositjuk es a sima fajlt toroljuk.
     */
    fun <T> withCookieFile(block: (File) -> T): T? {
        val data = readEncrypted() ?: return null
        val tmp = File(app.noBackupFilesDir, "yt-cookies-${System.nanoTime()}.txt")
        return try {
            tmp.writeBytes(data)
            block(tmp)
        } finally {
            runCatching { if (tmp.length() > 0) writeEncrypted(tmp.readBytes()) }
            tmp.delete()
        }
    }

    // ---------------------------------------------------------------- titkositas

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    private fun writeEncrypted(plain: ByteArray) {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(plain)
        file().writeBytes(byteArrayOf(c.iv.size.toByte()) + out)
    }

    private fun readEncrypted(): ByteArray? = runCatching {
        val all = file().readBytes()
        val ivLen = all[0].toInt()
        val iv = all.copyOfRange(1, 1 + ivLen)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        c.doFinal(all.copyOfRange(1 + ivLen, all.size))
    }.getOrNull()

    private val LOGIN_COOKIES = listOf("SAPISID", "__Secure-3PAPISID", "LOGIN_INFO")
}

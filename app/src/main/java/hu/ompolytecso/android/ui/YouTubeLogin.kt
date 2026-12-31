package hu.ompolytecso.android.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import hu.ompolytecso.android.data.YouTubeAuth
import hu.ompolytecso.android.i18n.tr

/** A YouTube-bejelentkezo reteg nyitva van-e. */
object LoginHost {
    var open by mutableStateOf(false)
}

/** Beallitasok: "YouTube-fiok (korhatáros videokhoz)". */
@Composable
fun YouTubeAccountBlock() {
    val logged by YouTubeAuth.loggedIn.collectAsState()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(androidx.compose.ui.graphics.Color(0xCC112419))
            .border(1.dp, OmpolyColors.Line, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(tr("YouTube-fiók (korhatáros videókhoz)"), color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (logged) tr("Bejelentkezve") else tr("Nincs bejelentkezve"),
            color = if (logged) OmpolyColors.Accent else OmpolyColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        if (logged) PillButton(tr("Kijelentkezés")) { YouTubeAuth.logout() }
        else PillButton(tr("Bejelentkezés Google-fiókkal"), filled = true) { LoginHost.open = true }
        Spacer(Modifier.height(6.dp))
        Text(
            tr("Csak korhatáros videóknál használjuk, a többi bejelentkezés nélkül megy. Ajánlott egy másodlagos Google-fiók. A jelszavadat az app nem látja."),
            color = OmpolyColors.Muted, fontSize = 11.sp, lineHeight = 15.sp
        )
    }
}

/** Korhatáros videó utan: ajanlat a fokepernyo aljan. */
@Composable
fun LoginPromptCard(modifier: Modifier = Modifier) {
    val prompt by YouTubeAuth.prompt.collectAsState()
    if (prompt == null || LoginHost.open) return
    val again = prompt == YouTubeAuth.Prompt.RELOGIN
    Column(
        modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(OmpolyColors.PanelSolid)
            .border(1.dp, OmpolyColors.Accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Text(tr("Ez a videó korhatáros"), color = OmpolyColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(
            if (again) tr("A YouTube nem fogadta el a bejelentkezésedet. Lépj be újra. Ha így sem indul, a fiókod nincs nagykorúnak igazolva a YouTube-on.")
            else tr("A YouTube-fiókoddal bejelentkezve elindul (a fióknak nagykorúnak kell lennie)."),
            color = OmpolyColors.Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(tr("Bejelentkezés"), filled = true) {
                // Ujra-belepesnel a regi (ervenytelen) sutiket elobb toroljuk, kulonben azokat mentenenk vissza
                if (again) YouTubeAuth.logout()
                YouTubeAuth.hidePrompt()
                LoginHost.open = true
            }
            PillButton(tr("Most nem")) { YouTubeAuth.hidePrompt() }
        }
    }
}

/** Teljes kepernyos bejelentkezes a Google sajat oldalan. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeLoginScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Column(
        Modifier.fillMaxSize().background(OmpolyColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Bejelentkezés Google-fiókkal"), color = OmpolyColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Icon(
                Icons.Filled.Close, tr("Bezárás"), tint = OmpolyColors.Muted,
                modifier = Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onClose).padding(3.dp)
            )
        }
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        // A Google a beagyazott bongeszot ("wv") gyakran nem engedi: sima mobil Chrome-kent jelentkezunk
                        settings.userAgentString = settings.userAgentString.replace("; wv", "").replace(Regex("Version/\\S+ "), "")
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                val host = android.net.Uri.parse(url).host ?: ""
                                if (host.endsWith("youtube.com") && YouTubeAuth.webViewHasLogin()) {
                                    if (YouTubeAuth.saveFromWebView()) {
                                        Notice.show(tr("Bejelentkezve – a korhatáros videók is elindulnak."))
                                        onClose()
                                    }
                                }
                            }
                        }
                        loadUrl(YouTubeAuth.LOGIN_URL)
                    }
                },
                onRelease = { it.stopLoading(); it.destroy() }
            )
        }
    }
}

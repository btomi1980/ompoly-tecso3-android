package hu.ompolytecso.android.ui

import hu.ompolytecso.android.i18n.tr

import android.app.RecoverableSecurityException
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.work.WorkInfo
import androidx.work.WorkManager
import hu.ompolytecso.android.BuildConfig
import hu.ompolytecso.android.data.PLAYER_ASK
import hu.ompolytecso.android.data.PLAYER_DEFAULT
import hu.ompolytecso.android.data.Settings
import hu.ompolytecso.android.download.DownloadWorker
import hu.ompolytecso.android.player.PlaybackService
import hu.ompolytecso.android.update.UpdateInfo
import hu.ompolytecso.android.quiet.QuietMode
import android.service.notification.ZenPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import hu.ompolytecso.android.update.Updater
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- kozos elemek

@Composable
fun PanelHeader(title: String, onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Text(
            title, modifier = Modifier.align(Alignment.Center),
            color = OmpolyColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp
        )
        Icon(
            Icons.Filled.Close, tr("Bezárás"), tint = OmpolyColors.Muted,
            modifier = Modifier.align(Alignment.CenterEnd).size(22.dp).clip(CircleShape).clickable(onClick = onClose)
        )
    }
}

@Composable
fun PillButton(label: String, color: Color = OmpolyColors.Text, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (filled) OmpolyColors.Coral else Color(0xFF1A3326))
            .border(1.dp, OmpolyColors.Line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (filled) Color(0xFF1B0E08) else color,
            fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1
        )
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) OmpolyColors.Background else OmpolyColors.Text,
        fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) OmpolyColors.Accent else Color(0xFF1A3326))
            .border(1.dp, if (selected) OmpolyColors.Accent else OmpolyColors.Line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Option(
    title: String, hint: String?, options: List<Pair<T, String>>, value: T,
    trailing: (@Composable () -> Unit)? = null, onSelect: (T) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC112419))
            .border(1.dp, OmpolyColors.Line, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(title, color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        if (hint != null) Text(hint, color = OmpolyColors.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (v, label) -> Chip(label, v == value) { onSelect(v) } }
            trailing?.invoke()
        }
    }
}

// ---------------------------------------------------------------- Beallitasok

@Composable
fun SettingsPanel(onClose: () -> Unit, onUpdateFound: (UpdateInfo) -> Unit, onCredits: () -> Unit = {}, onSupport: () -> Unit = {}) {
    val s by Settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    var updateMsg by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val audioApps = remember { playerApps(ctx, "audio/mpeg") }
    // A "Ne zavarjanak" engedelyt minden visszateréskor ujra megnezzuk
    var quietAccess by remember { mutableStateOf(QuietMode.hasAccess(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { quietAccess = QuietMode.hasAccess(ctx) }
    val videoApps = remember { playerApps(ctx, "video/mp4") }

    PanelHeader(tr("BEÁLLÍTÁSOK"), onClose)
    Spacer(Modifier.height(10.dp))
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LanguagePicker()
        Option(
            tr("Keresési találatok száma"), null,
            listOf(20 to "20", 40 to "40", 60 to "60", 100 to "100"), s.searchResults
        ) { v -> Settings.update { it.copy(searchResults = v) } }

        Option(
            tr("Stream videóminőség (legfeljebb)"), null,
            listOf(480 to "480p", 720 to "720p", 1080 to "1080p"), s.streamMaxHeight
        ) { v -> Settings.update { it.copy(streamMaxHeight = v) } }

        Option(
            tr("Lombkorona lejátszó ébren tartása"), tr("Videónézéshez hasznos; a zene lezárt képernyővel is szól."),
            listOf(1 to tr("Lejátszás közben"), 2 to tr("Mindig"), 0 to tr("Soha")), s.playerKeepScreen
        ) { v -> Settings.update { it.copy(playerKeepScreen = v) } }

        Option(
            tr("Elrendezés fekvő módban"), tr("Két oszlop: balra a lejátszó, jobbra a kereső. Egy oszlop: a lejátszó felgörgethető, alatta a lista."),
            listOf(LANDSCAPE_TWO_COLUMNS to tr("Két oszlop"), LANDSCAPE_ONE_COLUMN to tr("Egy oszlop")), s.landscapeLayout
        ) { v -> Settings.update { it.copy(landscapeLayout = v) } }

        Option(
            tr("Forgatáskor teljes képernyős videó"), tr("Ha videó szól és elforgatod a telefont, teljes képernyőre vált."),
            listOf(true to tr("Be"), false to tr("Ki")), s.rotateFullscreen
        ) { v -> Settings.update { it.copy(rotateFullscreen = v) } }

        Option(
            tr("MP4 letöltés minősége (legfeljebb)"), tr("1080p fölött a YouTube VP9/AV1 képet ad: a 4K fájl nagy, és régebbi telefonon nem minden lejátszó viszi."),
            listOf(480 to "480p", 720 to "720p", 1080 to "1080p", 1440 to "1440p", 2160 to "4K"), s.downloadMaxHeight
        ) { v -> Settings.update { it.copy(downloadMaxHeight = v) } }

        Option(
            tr("MP3 minőség"), null,
            listOf(128 to "128 kbps", 192 to "192 kbps", 256 to "256 kbps", 320 to "320 kbps"), s.mp3Bitrate
        ) { v -> Settings.update { it.copy(mp3Bitrate = v) } }

        Option(
            tr("Letöltött zene lejátszása"), tr("A Letöltések / Zene fülön a Lejátszás gomb ezzel indítja."),
            playerOptions(audioApps), s.audioPlayer
        ) { v -> Settings.update { it.copy(audioPlayer = v) } }

        Option(
            tr("Letöltött videó lejátszása"), tr("A Letöltések / Videó fülön a Lejátszás gomb ezzel indítja."),
            playerOptions(videoApps), s.videoPlayer
        ) { v -> Settings.update { it.copy(videoPlayer = v) } }

        // ---- Hangjelzések zene közben
        Option(
            tr("Más alkalmazások hangjelzései zene közben"),
            tr("Némításnál csak lejátszás alatt hallgatnak el, utána minden visszaáll. Az értesítés látszik, csak nem szól. Az ébresztő mindig szól."),
            listOf(false to tr("Szólhatnak"), true to tr("Némítás")), s.quietDuringPlayback
        ) { v -> Settings.update { it.copy(quietDuringPlayback = v) } }

        if (s.quietDuringPlayback) {
            if (!quietAccess) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xCC2A1E0E))
                        .border(1.dp, OmpolyColors.Warning.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        tr("A némításhoz engedély kell: a megnyíló listában kapcsold be az Ompoly-Tecső 3-at („Ne zavarjanak” hozzáférés), majd lépj vissza."),
                        color = OmpolyColors.Warning, fontSize = 12.sp, lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    PillButton(tr("Engedély megadása"), filled = true) { QuietMode.requestAccess(ctx) }
                }
            }
            val people = listOf(
                ZenPolicy.PEOPLE_TYPE_ANYONE to tr("Mindenki"),
                ZenPolicy.PEOPLE_TYPE_CONTACTS to tr("Névjegyek"),
                ZenPolicy.PEOPLE_TYPE_STARRED to tr("Kedvencek"),
                ZenPolicy.PEOPLE_TYPE_NONE to tr("Senki")
            )
            Option(tr("Hívások zene közben"), tr("Ki hívhat úgy, hogy a csengés megszólal."), people, s.quietCalls) { v ->
                Settings.update { it.copy(quietCalls = v) }
            }
            Option(tr("SMS és üzenetek zene közben"), tr("Kinek az üzenete szólalhat meg."), people, s.quietMessages) { v ->
                Settings.update { it.copy(quietMessages = v) }
            }
        }

        Option(
            tr("Programfrissítés keresése induláskor"), null,
            listOf(true to tr("Be"), false to tr("Ki")), s.checkUpdates
        ) { v -> Settings.update { it.copy(checkUpdates = v) } }

        YouTubeAccountBlock()

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xCC112419))
                .border(1.dp, OmpolyColors.Line, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Text(tr("Névjegy"), color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            val ytdlp by hu.ompolytecso.android.data.YtDlp.version.collectAsState()
            Text(
                tr("Verzió: {0}", BuildConfig.VERSION_NAME) + "\n" + tr("YouTube-motor: {0}", "NewPipeExtractor " + BuildConfig.EXTRACTOR_VERSION) +
                    "\n" + tr("Tartalék motor: {0}", "yt-dlp " + (ytdlp ?: tr("első használatkor"))) + " · " + tr("automatikusan frissül") +
                    "\nMP3: LAME 3.100",
                color = OmpolyColors.Muted, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp)
            )
            // (2026-12-18) A nevtelen hasznalati jelzes telepitesi szama (tiltakozaskor kell); koppintasra masolodik
            val installId = remember { hu.ompolytecso.android.update.UsagePing.installId(ctx) }
            Text(
                tr("Telepítési szám: {0}", installId),
                color = OmpolyColors.Muted, fontSize = 11.sp, lineHeight = 16.sp,
                modifier = Modifier.clickable {
                    ctx.getSystemService(android.content.ClipboardManager::class.java)
                        .setPrimaryClip(android.content.ClipData.newPlainText(tr("Telepítési szám"), installId))
                }
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PillButton(tr("Frissítés keresése most")) {
                    updateMsg = tr("Keresés…")
                    scope.launch {
                        updateMsg = runCatching { Updater.check() }.fold(
                            onSuccess = { info ->
                                if (info != null) { onUpdateFound(info); null }
                                else tr("Ez a legfrissebb verzió.")
                            },
                            onFailure = { tr("Nem sikerült ellenőrizni: {0}", it.message) }
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                updateMsg?.let { Text(it, color = OmpolyColors.Muted, fontSize = 11.sp) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            PillButton("Credits", color = OmpolyColors.Accent, onClick = onCredits)
            PillButton(tr("Támogatás"), color = OmpolyColors.Warning, onClick = onSupport)
            PillButton(tr("Hibajelentés"), color = OmpolyColors.Danger) {
                ReportHost.open = hu.ompolytecso.android.data.ErrorReports.manual()
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun playerOptions(apps: List<PlayerApp>): List<Pair<String, String>> =
    listOf(PLAYER_DEFAULT to tr("Android alapértelmezett"), PLAYER_ASK to tr("Mindig kérdezzen")) +
        apps.map { it.packageName to it.label }

// ---------------------------------------------------------------- Letoltesek

private fun titleOfWork(info: WorkInfo) =
    info.progress.getString(DownloadWorker.KEY_TITLE)
        ?: info.outputData.getString(DownloadWorker.KEY_TITLE)
        ?: info.tags.firstOrNull { it.startsWith("title:") }?.removePrefix("title:") ?: ""

fun workTitle(info: WorkInfo) = titleOfWork(info)

private fun tagValue(info: WorkInfo, prefix: String) =
    info.tags.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadsPanel(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val s by Settings.state.collectAsState()
    val all by WorkManager.getInstance(ctx)
        .getWorkInfosByTagFlow(DownloadWorker.TAG)
        .collectAsState(initial = emptyList())
    var videoTab by remember { mutableStateOf(false) }
    val infos = all.filter {
        it.id.toString() !in s.hiddenDownloads &&
            it.tags.contains("mode:${DownloadWorker.MODE_VIDEO}") == videoTab
    }
    var confirmId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    // Ha az Android jovahagyast ker a torleshez (pl. ujratelepites utan)
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val id = pendingDeleteId
        if (res.resultCode == android.app.Activity.RESULT_OK && id != null) Settings.hideDownload(id)
        pendingDeleteId = null
    }

    PanelHeader(tr("LETÖLTÉSEK"), onClose)
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip("♫  Zene", !videoTab) { videoTab = false; confirmId = null }
        Chip(tr("▶  Videó"), videoTab) { videoTab = true; confirmId = null }
        Spacer(Modifier.weight(1f))
        PillButton(tr("Mappa megnyitása"), OmpolyColors.Water) { openFolder(ctx, if (videoTab) VIDEO_FOLDER else MUSIC_FOLDER) }
    }
    Spacer(Modifier.height(10.dp))
    if (infos.isEmpty()) {
        Text(
            if (videoTab) tr("Még nincs videó letöltés.") else tr("Még nincs zene letöltés."),
            color = OmpolyColors.Muted, modifier = Modifier.padding(8.dp)
        )
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(infos, key = { it.id }) { info ->
            val id = info.id.toString()
            val isVideo = videoTab
            val pct = info.progress.getInt(DownloadWorker.KEY_PROGRESS, 0)
            val fileName = info.outputData.getString(DownloadWorker.KEY_FILE)
            val fmt = fileName?.substringAfterLast('.', "")?.uppercase()?.takeIf { it.isNotEmpty() } ?: if (isVideo) "MP4" else "MP3"
            // Uj letoltesnel a fajl helye ismert; regebbieknel nev alapjan keressuk meg
            val uri: Uri? = remember(id, info.state) {
                info.outputData.getString(DownloadWorker.KEY_URI)?.takeIf { it.isNotEmpty() }?.let(Uri::parse)
                    ?: fileName?.let { findDownloaded(ctx, it, isVideo) }
            }
            val mime = info.outputData.getString(DownloadWorker.KEY_MIME)?.takeIf { it.isNotEmpty() }
                ?: mimeOf(fileName ?: "", isVideo)
            val converting = info.progress.getString(DownloadWorker.KEY_PHASE) == DownloadWorker.PHASE_CONVERT
            val (status, color) = when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> tr("Várakozik · {0}", fmt) to OmpolyColors.Muted
                WorkInfo.State.RUNNING ->
                    when {
                        !converting -> tr("Letöltés: {0}% · {1}", pct, fmt) to OmpolyColors.DlYellow
                        isVideo -> tr("Összefűzés: {0}% · {1}", pct, fmt) to OmpolyColors.DlOrange
                        else -> tr("Átalakítás MP3-ra: {0}%", pct) to OmpolyColors.DlOrange
                    }
                WorkInfo.State.SUCCEEDED ->
                    if (uri == null) tr("A fájl már nincs meg a telefonon · {0}", fmt) to OmpolyColors.Muted
                    else "✓ " + tr("Kész · {0} · {1}", fmt, if (isVideo) VIDEO_FOLDER else MUSIC_FOLDER) to OmpolyColors.DlDone
                WorkInfo.State.FAILED ->
                    "Hiba: " + (info.outputData.getString(DownloadWorker.KEY_ERROR) ?: "") to OmpolyColors.Danger
                WorkInfo.State.CANCELLED -> tr("Megszakítva") to OmpolyColors.Muted
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC112419))
                    .border(1.dp, OmpolyColors.Line, RoundedCornerShape(14.dp))
                    .padding(10.dp)
            ) {
                Text(
                    titleOfWork(info), color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(status, color = color, fontSize = 11.sp)
                if (info.state == WorkInfo.State.RUNNING) {
                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        color = color,
                        trackColor = OmpolyColors.LineStrong,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (confirmId == id && uri != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr("Törlöd a fájlt a telefonról is?"), color = OmpolyColors.Warning, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        PillButton(tr("Törlés"), filled = true) {
                            confirmId = null
                            val sender = deleteFile(ctx, uri)
                            if (sender == null) Settings.hideDownload(id)
                            else { pendingDeleteId = id; deleteLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                        }
                        PillButton(tr("Mégse")) { confirmId = null }
                    }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        when (info.state) {
                            WorkInfo.State.SUCCEEDED -> {
                                if (uri != null) {
                                    PillButton(tr("▶  Lejátszás"), OmpolyColors.Coral) {
                                        openDownloaded(ctx, uri, mime, if (isVideo) s.videoPlayer else s.audioPlayer)
                                    }
                                    if (!isVideo) PillButton("+ DJ", OmpolyColors.Accent) {
                                        hu.ompolytecso.android.dj.DjEngine.addLocal(uri, titleOfWork(info))
                                        Notice.show(tr("Felkerült a mixer sorába · {0}", titleOfWork(info)))
                                    }
                                    PillButton(tr("Fájl törlése")) { confirmId = id }
                                }
                                PillButton(tr("Csak a listából"), OmpolyColors.Muted) { Settings.hideDownload(id) }
                            }
                            WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
                                PillButton(tr("Megszakítás"), OmpolyColors.Danger) { WorkManager.getInstance(ctx).cancelWorkById(info.id) }
                            else -> {
                                val url = tagValue(info, "url:")
                                if (url != null) PillButton(tr("Újra"), OmpolyColors.Coral) {
                                    Settings.hideDownload(id)
                                    DownloadWorker.enqueue(ctx, url, titleOfWork(info), if (isVideo) DownloadWorker.MODE_VIDEO else DownloadWorker.MODE_AUDIO)
                                }
                                PillButton(tr("Csak a listából"), OmpolyColors.Muted) { Settings.hideDownload(id) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Frissites ablak

@Composable
fun UpdateDialog(info: UpdateInfo, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var apk by remember { mutableStateOf<java.io.File?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }

    Box(
        Modifier.fillMaxSize().background(Color(0xB3000000)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(OmpolyColors.PanelSolid)
                .border(1.dp, OmpolyColors.LineStrong, RoundedCornerShape(22.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(tr("PROGRAMFRISSÍTÉS"), color = OmpolyColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                tr("Új verzió érhető el: {0}\n(jelenlegi: {1})", info.versionName, BuildConfig.VERSION_NAME),
                color = OmpolyColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
            )
            // (2026-12-18) A Play Protect a nem Play Aruhazbol jovo uj verziot "karteknynak" jelolheti.
            Spacer(Modifier.height(8.dp))
            Text(
                tr("Ha a Google Play Protect figyelmeztet, válaszd a „Telepítés mégis” lehetőséget. A frissítés az Ompoly-Tecső hivatalos oldaláról jön, a program nyílt forráskódú."),
                color = OmpolyColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center
            )
            msg?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = OmpolyColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(14.dp))
            val p = progress
            if (p != null && apk == null) {
                LinearProgressIndicator(
                    progress = { p }, color = OmpolyColors.Accent, trackColor = OmpolyColors.LineStrong,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                )
                Text("${(p * 100).toInt()}%", color = OmpolyColors.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(if (apk == null) tr("Frissítés") else tr("Telepítés"), filled = true) {
                        val file = apk
                        if (file != null) {
                            if (!Updater.install(ctx, file)) msg = tr("Engedélyezd az „Ismeretlen alkalmazások telepítése” beállítást, majd nyomd meg újra a Telepítés gombot.")
                            return@PillButton
                        }
                        progress = 0f
                        msg = null
                        scope.launch {
                            runCatching { Updater.download(ctx, info) { progress = it } }
                                .onSuccess { f ->
                                    apk = f
                                    if (!Updater.install(ctx, f)) msg = tr("Engedélyezd az „Ismeretlen alkalmazások telepítése” beállítást, majd nyomd meg a Telepítés gombot.")
                                }
                                .onFailure { progress = null; msg = tr("Letöltési hiba: {0}. Próbáld újra.", it.message) }
                        }
                    }
                    PillButton(tr("Mégsem"), onClick = onDismiss)
                }
            }
        }
    }
}


/** Nyelvvalaszto (zaszlo + a nyelv sajat neve), lenyithato listaval. */
@Composable
private fun LanguagePicker() {
    var open by remember { mutableStateOf(false) }
    val cur = hu.ompolytecso.android.i18n.I18n.current()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(OmpolyColors.Panel2)
            .border(1.dp, OmpolyColors.Line, RoundedCornerShape(14.dp)).padding(12.dp)
    ) {
        Text(hu.ompolytecso.android.i18n.tr("Nyelv"), color = OmpolyColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Box {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(OmpolyColors.PanelSolid)
                    .border(1.dp, OmpolyColors.Accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { open = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(cur.flag, fontSize = 18.sp)
                Spacer(Modifier.width(8.dp))
                Text(cur.name, color = OmpolyColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text("▾", color = OmpolyColors.Muted, fontSize = 14.sp)
            }
            androidx.compose.material3.DropdownMenu(
                expanded = open, onDismissRequest = { open = false },
                modifier = Modifier.background(OmpolyColors.PanelSolid).heightIn(max = 420.dp)
            ) {
                for (l in hu.ompolytecso.android.i18n.I18n.LANGS) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(l.flag, fontSize = 18.sp)
                                Spacer(Modifier.width(10.dp))
                                Text(l.name, color = if (l.code == cur.code) OmpolyColors.Accent else OmpolyColors.Text, fontSize = 14.sp)
                            }
                        },
                        onClick = { open = false; hu.ompolytecso.android.i18n.I18n.set(l.code) }
                    )
                }
            }
        }
    }
}

package hu.ompolytecso.android.ui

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
import hu.ompolytecso.android.data.OpenWith
import hu.ompolytecso.android.data.Settings
import hu.ompolytecso.android.download.DownloadWorker
import hu.ompolytecso.android.player.PlaybackService
import hu.ompolytecso.android.update.UpdateInfo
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
            Icons.Filled.Close, "Bezárás", tint = OmpolyColors.Muted,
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
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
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
private fun <T> Option(title: String, hint: String?, options: List<Pair<T, String>>, value: T, onSelect: (T) -> Unit) {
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
        }
    }
}

// ---------------------------------------------------------------- Beallitasok

@Composable
fun SettingsPanel(onClose: () -> Unit, onUpdateFound: (UpdateInfo) -> Unit) {
    val s by Settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    var updateMsg by remember { mutableStateOf<String?>(null) }

    PanelHeader("BEÁLLÍTÁSOK", onClose)
    Spacer(Modifier.height(10.dp))
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Option(
            "Keresési találatok száma", null,
            listOf(20 to "20", 40 to "40", 60 to "60", 100 to "100"), s.searchResults
        ) { v -> Settings.update { it.copy(searchResults = v) } }

        Option(
            "Stream lejátszás", "Csak hang módban kevesebb mobiladat fogy.",
            listOf(true to "Videó", false to "Csak hang"), s.streamVideo
        ) { v -> Settings.update { it.copy(streamVideo = v) } }

        Option(
            "Stream videóminőség (legfeljebb)", null,
            listOf(480 to "480p", 720 to "720p", 1080 to "1080p"), s.streamMaxHeight
        ) { v -> Settings.update { it.copy(streamMaxHeight = v) } }

        Option(
            "MP4 letöltés minősége (legfeljebb)", null,
            listOf(480 to "480p", 720 to "720p", 1080 to "1080p"), s.downloadMaxHeight
        ) { v -> Settings.update { it.copy(downloadMaxHeight = v) } }

        Option(
            "MP3 minőség", "A V0 ugyanaz, mint a PC-s változatban.",
            listOf(0 to "V0 · ~245 kbps", 2 to "V2 · ~190 kbps", 4 to "V4 · ~165 kbps"), s.mp3Quality
        ) { v -> Settings.update { it.copy(mp3Quality = v) } }

        Option(
            "Letöltött fájl megnyitása", "Az alapértelmezett lejátszót az Android beállításaiban lehet módosítani.",
            listOf(
                OpenWith.SYSTEM to "Alapértelmezett lejátszó",
                OpenWith.CHOOSER to "Mindig kérdezzen",
                OpenWith.INTERNAL to "Lombkorona lejátszó"
            ),
            s.openWith
        ) { v -> Settings.update { it.copy(openWith = v) } }

        Option(
            "Programfrissítés keresése induláskor", null,
            listOf(true to "Be", false to "Ki"), s.checkUpdates
        ) { v -> Settings.update { it.copy(checkUpdates = v) } }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xCC112419))
                .border(1.dp, OmpolyColors.Line, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Text("Névjegy", color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "Verzió: ${BuildConfig.VERSION_NAME}\nYouTube-motor: NewPipeExtractor ${BuildConfig.EXTRACTOR_VERSION}\nMP3: LAME 3.100",
                color = OmpolyColors.Muted, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PillButton("Frissítés keresése most") {
                    updateMsg = "Keresés…"
                    scope.launch {
                        updateMsg = runCatching { Updater.check() }.fold(
                            onSuccess = { info ->
                                if (info != null) { onUpdateFound(info); null }
                                else "Ez a legfrissebb verzió."
                            },
                            onFailure = { "Nem sikerült ellenőrizni: ${it.message}" }
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                updateMsg?.let { Text(it, color = OmpolyColors.Muted, fontSize = 11.sp) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ---------------------------------------------------------------- Letoltesek

private fun titleOfWork(info: WorkInfo) =
    info.progress.getString(DownloadWorker.KEY_TITLE)
        ?: info.outputData.getString(DownloadWorker.KEY_TITLE)
        ?: info.tags.firstOrNull { it.startsWith("title:") }?.removePrefix("title:") ?: ""

fun workTitle(info: WorkInfo) = titleOfWork(info)

private fun tagValue(info: WorkInfo, prefix: String) =
    info.tags.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)

@Composable
fun DownloadsPanel(controller: MediaController?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val s by Settings.state.collectAsState()
    val all by WorkManager.getInstance(ctx)
        .getWorkInfosByTagFlow(DownloadWorker.TAG)
        .collectAsState(initial = emptyList())
    val infos = all.filter { it.id.toString() !in s.hiddenDownloads }
    var confirmId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    // Ha az Android jovahagyast ker a torleshez (pl. ujratelepites utan)
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val id = pendingDeleteId
        if (res.resultCode == android.app.Activity.RESULT_OK && id != null) Settings.hideDownload(id)
        pendingDeleteId = null
    }

    PanelHeader("LETÖLTÉSEK", onClose)
    Spacer(Modifier.height(10.dp))
    if (infos.isEmpty()) {
        Text("Még nincs letöltés.", color = OmpolyColors.Muted, modifier = Modifier.padding(8.dp))
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(infos, key = { it.id }) { info ->
            val id = info.id.toString()
            val isVideo = info.tags.contains("mode:${DownloadWorker.MODE_VIDEO}")
            val fmt = if (isVideo) "MP4" else "MP3"
            val pct = info.progress.getInt(DownloadWorker.KEY_PROGRESS, 0)
            val uri = info.outputData.getString(DownloadWorker.KEY_URI)?.takeIf { it.isNotEmpty() }
            val mime = info.outputData.getString(DownloadWorker.KEY_MIME) ?: if (isVideo) "video/mp4" else "audio/mpeg"
            val (status, color) = when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> "Várakozik · $fmt" to OmpolyColors.Muted
                WorkInfo.State.RUNNING ->
                    (if (pct >= (if (isVideo) 92 else 80)) "Átalakítás · $fmt" else "Letöltés: $pct% · $fmt") to OmpolyColors.Accent
                WorkInfo.State.SUCCEEDED ->
                    "Kész · $fmt · ${if (isVideo) "Movies" else "Music"}/Ompoly-Tecso 3" to OmpolyColors.Water
                WorkInfo.State.FAILED ->
                    "Hiba: " + (info.outputData.getString(DownloadWorker.KEY_ERROR) ?: "") to OmpolyColors.Danger
                WorkInfo.State.CANCELLED -> "Megszakítva" to OmpolyColors.Muted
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
                        color = OmpolyColors.Accent,
                        trackColor = OmpolyColors.LineStrong,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (confirmId == id) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Törlöd a fájlt a telefonról?", color = OmpolyColors.Warning, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        PillButton("Törlés", filled = true) {
                            confirmId = null
                            if (uri == null) { Settings.hideDownload(id); return@PillButton }
                            val sender = deleteFile(ctx, Uri.parse(uri))
                            if (sender == null) Settings.hideDownload(id)
                            else { pendingDeleteId = id; deleteLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                        }
                        PillButton("Mégse") { confirmId = null }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        when (info.state) {
                            WorkInfo.State.SUCCEEDED -> {
                                if (uri != null) {
                                    PillButton("▶  Megnyitás", OmpolyColors.Coral) {
                                        openFile(ctx, controller, Uri.parse(uri), mime, titleOfWork(info), isVideo, s.openWith)
                                    }
                                    PillButton("Törlés") { confirmId = id }
                                }
                                PillButton("Eltávolítás a listából", OmpolyColors.Muted) { Settings.hideDownload(id) }
                            }
                            WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
                                PillButton("Megszakítás", OmpolyColors.Danger) { WorkManager.getInstance(ctx).cancelWorkById(info.id) }
                            else -> {
                                val url = tagValue(info, "url:")
                                if (url != null) PillButton("Újra", OmpolyColors.Coral) {
                                    Settings.hideDownload(id)
                                    DownloadWorker.enqueue(ctx, url, titleOfWork(info), if (isVideo) DownloadWorker.MODE_VIDEO else DownloadWorker.MODE_AUDIO)
                                }
                                PillButton("Eltávolítás a listából", OmpolyColors.Muted) { Settings.hideDownload(id) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Torles; ha az Android kulon jovahagyast ker, az ahhoz tartozo IntentSendert adja vissza. */
private fun deleteFile(ctx: Context, uri: Uri): IntentSender? = try {
    ctx.contentResolver.delete(uri, null, null)
    null
} catch (e: SecurityException) {
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            MediaStore.createDeleteRequest(ctx.contentResolver, listOf(uri)).intentSender
        e is RecoverableSecurityException -> e.userAction.actionIntent.intentSender
        else -> {
            Toast.makeText(ctx, "A fájl nem törölhető.", Toast.LENGTH_SHORT).show()
            null
        }
    }
}

private fun fileExists(ctx: Context, uri: Uri): Boolean =
    runCatching { ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.count > 0 } }
        .getOrNull() == true

private fun openFile(
    ctx: Context, controller: MediaController?, uri: Uri, mime: String,
    title: String, isVideo: Boolean, openWith: OpenWith
) {
    if (!fileExists(ctx, uri)) {
        Toast.makeText(ctx, "A fájl már nem található a telefonon.", Toast.LENGTH_SHORT).show()
        return
    }
    if (openWith == OpenWith.INTERNAL) {
        val c = controller ?: return
        val mode = if (isVideo) PlaybackService.MODE_FILE_VIDEO else PlaybackService.MODE_FILE_AUDIO
        c.setMediaItem(
            MediaItem.Builder()
                .setMediaId(PlaybackService.mediaId(mode, uri.toString()))
                .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
                .build()
        )
        c.prepare()
        c.play()
        return
    }
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val intent = if (openWith == OpenWith.CHOOSER) Intent.createChooser(view, "Megnyitás ezzel") else view
    try {
        ctx.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Nincs ilyen fájlt lejátszó alkalmazás.", Toast.LENGTH_SHORT).show()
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
            Text("PROGRAMFRISSÍTÉS", color = OmpolyColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                "Új verzió érhető el: ${info.versionName}\n(jelenlegi: ${BuildConfig.VERSION_NAME})",
                color = OmpolyColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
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
                    PillButton(if (apk == null) "Frissítés" else "Telepítés", filled = true) {
                        val file = apk
                        if (file != null) {
                            if (!Updater.install(ctx, file)) msg = "Engedélyezd az „Ismeretlen alkalmazások telepítése” beállítást, majd nyomd meg újra a Telepítés gombot."
                            return@PillButton
                        }
                        progress = 0f
                        msg = null
                        scope.launch {
                            runCatching { Updater.download(ctx, info) { progress = it } }
                                .onSuccess { f ->
                                    apk = f
                                    if (!Updater.install(ctx, f)) msg = "Engedélyezd az „Ismeretlen alkalmazások telepítése” beállítást, majd nyomd meg a Telepítés gombot."
                                }
                                .onFailure { progress = null; msg = "Letöltési hiba: ${it.message}. Próbáld újra." }
                        }
                    }
                    PillButton("Mégsem", onClick = onDismiss)
                }
            }
        }
    }
}

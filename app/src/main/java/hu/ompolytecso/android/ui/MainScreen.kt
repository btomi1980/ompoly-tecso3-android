package hu.ompolytecso.android.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView
import androidx.work.WorkInfo
import androidx.work.WorkManager
import coil.compose.AsyncImage
import hu.ompolytecso.android.data.SearchHit
import hu.ompolytecso.android.download.DownloadWorker
import hu.ompolytecso.android.player.PlaybackService

@Composable
fun MainScreen(vm: MainViewModel, controller: MediaController?) {
    var tab by remember { mutableIntStateOf(0) }
    Column(
        Modifier
            .fillMaxSize()
            .background(OmpolyColors.Background)
            .statusBarsPadding()
    ) {
        PlayerArea(controller)
        TabRow(selectedTabIndex = tab, containerColor = OmpolyColors.Surface) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Keresés") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Letöltések") })
        }
        when (tab) {
            0 -> SearchTab(vm, controller)
            else -> DownloadsTab()
        }
    }
}

/** Lejátszó: csak akkor látszik, ha van betöltött szám. */
@OptIn(UnstableApi::class)
@Composable
private fun PlayerArea(controller: MediaController?) {
    if (controller == null) return
    var hasItem by remember { mutableStateOf(controller.mediaItemCount > 0) }
    var isVideo by remember { mutableStateOf(false) }

    DisposableEffect(controller) {
        fun refresh() {
            hasItem = controller.mediaItemCount > 0
            isVideo = controller.currentMediaItem?.mediaId?.startsWith(PlaybackService.MODE_VIDEO) == true
        }
        refresh()
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = refresh()
        }
        controller.addListener(listener)
        onDispose { controller.removeListener(listener) }
    }

    if (!hasItem) return
    val mod = if (isVideo) Modifier.fillMaxWidth().aspectRatio(16f / 9f)
    else Modifier.fillMaxWidth().height(160.dp)
    AndroidView(
        modifier = mod.background(OmpolyColors.Background),
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = controller
                setShowNextButton(false)
                setShowPreviousButton(false)
            }
        },
        update = { it.player = controller }
    )
}

@Composable
private fun SearchTab(vm: MainViewModel, controller: MediaController?) {
    val state by vm.state.collectAsState()
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = vm::onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            singleLine = true,
            placeholder = { Text("Keresés a YouTube-on vagy link beillesztése") },
            trailingIcon = {
                IconButton(onClick = vm::search) { Icon(Icons.Filled.Search, "Keresés") }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() })
        )
        when {
            state.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                CircularProgressIndicator()
            }
            state.error != null -> Text(
                state.error!!, color = OmpolyColors.Accent2,
                modifier = Modifier.padding(16.dp)
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.results, key = { it.url }) { hit ->
                ResultRow(hit, controller)
            }
        }
    }
}

@Composable
private fun ResultRow(hit: SearchHit, controller: MediaController?) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }

    fun play(mode: String) {
        val c = controller ?: return
        c.setMediaItem(
            MediaItem.Builder().setMediaId(PlaybackService.mediaId(mode, hit.url)).build()
        )
        c.prepare()
        c.play()
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clickable { play(PlaybackService.MODE_AUDIO) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            AsyncImage(
                model = hit.thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(120.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(OmpolyColors.Surface)
            )
            Text(
                formatDuration(hit.durationSec),
                color = OmpolyColors.Text,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(OmpolyColors.Background.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                hit.title, color = OmpolyColors.Text, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(hit.uploader, color = OmpolyColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { play(PlaybackService.MODE_AUDIO) }) {
            Icon(Icons.Filled.MusicNote, "Stream (hang)", tint = OmpolyColors.Accent)
        }
        IconButton(onClick = { play(PlaybackService.MODE_VIDEO) }) {
            Icon(Icons.Filled.Movie, "Stream (videó)", tint = OmpolyColors.Accent)
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.Download, "Letöltés", tint = OmpolyColors.Accent2)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Letöltés – hang") }, onClick = {
                    menu = false
                    DownloadWorker.enqueue(ctx, hit.url, hit.title, DownloadWorker.MODE_AUDIO)
                })
                DropdownMenuItem(text = { Text("Letöltés – videó") }, onClick = {
                    menu = false
                    DownloadWorker.enqueue(ctx, hit.url, hit.title, DownloadWorker.MODE_VIDEO)
                })
            }
        }
    }
}

@Composable
private fun DownloadsTab() {
    val ctx = LocalContext.current
    val infos by WorkManager.getInstance(ctx)
        .getWorkInfosByTagFlow(DownloadWorker.TAG)
        .collectAsState(initial = emptyList())

    if (infos.isEmpty()) {
        Text("Még nincs letöltés.", color = OmpolyColors.TextDim, modifier = Modifier.padding(16.dp))
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(infos.sortedByDescending { it.id.toString() }, key = { it.id }) { info ->
            val title = info.tags.firstOrNull { it.startsWith("title:") }?.removePrefix("title:") ?: ""
            val mode = if (info.tags.contains("mode:${DownloadWorker.MODE_VIDEO}")) "videó" else "hang"
            val pct = info.progress.getInt(DownloadWorker.KEY_PROGRESS, 0)
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(title, color = OmpolyColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val status = when (info.state) {
                    WorkInfo.State.ENQUEUED -> "Várakozik ($mode)"
                    WorkInfo.State.RUNNING -> "Letöltés: $pct% ($mode)"
                    WorkInfo.State.SUCCEEDED -> "Kész ($mode) – Zene / Videók mappa: Ompoly-Tecso 3"
                    WorkInfo.State.FAILED -> "Hiba: " + (info.outputData.getString(DownloadWorker.KEY_ERROR) ?: "")
                    WorkInfo.State.CANCELLED -> "Megszakítva"
                    WorkInfo.State.BLOCKED -> "Várakozik"
                }
                Text(status, color = OmpolyColors.TextDim)
                if (info.state == WorkInfo.State.RUNNING) {
                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp)
                    )
                }
            }
        }
    }
}

private fun formatDuration(sec: Long): String {
    if (sec <= 0) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

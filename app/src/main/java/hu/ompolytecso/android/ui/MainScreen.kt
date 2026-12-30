package hu.ompolytecso.android.ui

import android.content.pm.ActivityInfo
import android.view.ViewGroup
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import hu.ompolytecso.android.i18n.tr

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView
import androidx.work.WorkInfo
import androidx.work.WorkManager
import coil.compose.AsyncImage
import hu.ompolytecso.android.R
import hu.ompolytecso.android.data.SearchHit
import hu.ompolytecso.android.download.DownloadWorker
import hu.ompolytecso.android.player.PlaybackService
import hu.ompolytecso.android.data.Settings
import hu.ompolytecso.android.update.UpdateInfo
import hu.ompolytecso.android.update.Updater

private val PanelShape = RoundedCornerShape(22.dp)

/** A lejatszo allapota a felulet szamara. */
private data class NowPlaying(val url: String?, val isVideo: Boolean, val title: String, val isFile: Boolean)

private enum class Panel { SEARCH, DOWNLOADS, SETTINGS }

@Composable
fun MainScreen(vm: MainViewModel, controller: MediaController?) {
    var panel by remember { mutableStateOf(Panel.SEARCH) }
    var now by remember { mutableStateOf(NowPlaying(null, false, "", false)) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    var showMixer by remember { mutableStateOf(false) }
    var showCredits by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var showSupport by remember { mutableStateOf(false) }
    // az Expert Jam mediavezerlojerol nyitva egybol a keverore lepunk
    LaunchedEffect(UiNav.openMixer) {
        if (UiNav.openMixer) { showMixer = true; showCredits = false; UiNav.openMixer = false }
    }
    // Elozo osszeomlas hibaja (ha volt)
    val crashCtx = LocalContext.current
    var crash by remember {
        mutableStateOf(runCatching { java.io.File(crashCtx.filesDir, "crash.txt").takeIf { it.exists() }?.readText() }.getOrNull())
    }

    // Programfrissites keresese inditaskor (a PC-s valtozathoz hasonloan, a hatterben)
    // ...es minden visszatereskor is (legfeljebb 10 percenkent), mert az Android
    // a hatterbe tett appot nem inditja ujra
    val scope = rememberCoroutineScope()
    var lastCheck by remember { mutableStateOf(0L) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val now = System.currentTimeMillis()
        if (Settings.current.checkUpdates && update == null && now - lastCheck > 10 * 60_000L) {
            lastCheck = now
            scope.launch { runCatching { Updater.check() }.getOrNull()?.let { update = it } }
        }
    }

    DisposableEffect(controller) {
        val c = controller ?: return@DisposableEffect onDispose { }
        fun refresh() {
            playing = c.isPlaying
            val item = c.currentMediaItem
            now = if (item == null || c.mediaItemCount == 0) NowPlaying(null, false, "", false)
            else {
                val (mode, url) = PlaybackService.parseMediaId(item.mediaId)
                NowPlaying(
                    url, PlaybackService.isVideoMode(mode), item.mediaMetadata.title?.toString() ?: "",
                    mode == PlaybackService.MODE_FILE_AUDIO || mode == PlaybackService.MODE_FILE_VIDEO
                )
            }
        }
        refresh()
        val l = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = refresh()
        }
        c.addListener(l)
        onDispose { c.removeListener(l) }
    }

    // Lombkorona lejatszo ebren tartasa (kulon az Expert Jam sajat beallitasatol):
    // amig a mixer nyitva van, az o beallitasa dont, ez nem tartja ebren a kepernyot
    val playerKeep = Settings.state.collectAsState().value.playerKeepScreen
    val playerAwake = !showMixer && now.url != null &&
        (playerKeep == 2 || (playerKeep == 1 && playing))
    val hostActivity = LocalContext.current as? android.app.Activity
    DisposableEffect(playerAwake, hostActivity) {
        val w = hostActivity?.window
        if (playerAwake) w?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Teljes kepernyos video: itt tartjuk, hogy forgataskor (elrendezes-valtaskor) se vesszen el.
    val settingsNow = Settings.state.collectAsState().value
    val confNow = androidx.compose.ui.platform.LocalConfiguration.current
    val isLandscape = confNow.screenWidthDp > confNow.screenHeightDp
    var fullscreen by remember { mutableStateOf(false) }
    var autoDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(isLandscape) { if (!isLandscape) autoDismissed = false }
    LaunchedEffect(now.url) { if (now.url == null) fullscreen = false }
    // "Forgataskor teljes kepernyos video": fekvo mod + szolo video -> teljes kepernyo, X/kilepes utan
    // ebben a fekvo helyzetben mar nem jon vissza; allo modba forditva kilep.
    val autoFull = settingsNow.rotateFullscreen && isLandscape && now.isVideo && now.url != null &&
        playing && !autoDismissed && !showMixer
    val showFull = controller != null && now.isVideo && now.url != null && (fullscreen || autoFull)

    // Rendszer Vissza gomb – lepcsozetes kiurites:
    // 1. frissitesi ablak / panel bezarasa, 2. talalatok torlese,
    // 3. "Nyomd meg meg egyszer" – a masodikra (2 mp-en belul) hatterbe kerul (a zene szol tovabb).
    // A Lombkorona lejatszot a Vissza nem zarja be, csak a sajat X gombja.
    val search by vm.state.collectAsState()
    val activity = LocalContext.current as? android.app.Activity
    var exitHintUntil by remember { mutableStateOf(0L) }
    BackHandler {
        when {
            update != null -> update = null
            panel != Panel.SEARCH -> panel = Panel.SEARCH
            search.results.isNotEmpty() || search.query.isNotEmpty() || search.error != null -> vm.clearSearch()
            System.currentTimeMillis() < exitHintUntil -> {
                exitHintUntil = 0L
                activity?.moveTaskToBack(true)
            }
            else -> exitHintUntil = System.currentTimeMillis() + 2000
        }
    }
    LaunchedEffect(exitHintUntil) {
        if (exitHintUntil > 0L) {
            kotlinx.coroutines.delay(2000)
            exitHintUntil = 0L
        }
    }

    Box(Modifier.fillMaxSize().background(OmpolyColors.Background)) {
        JungleBackground()
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp)
        ) {
            TopBar(
                onMixerClick = {
                    controller?.pause()   // a Lombkorona elhallgat, a mixer veszi at
                    showMixer = true
                },
                onDownloadsClick = { panel = if (panel == Panel.DOWNLOADS) Panel.SEARCH else Panel.DOWNLOADS },
                onSettingsClick = { panel = if (panel == Panel.SETTINGS) Panel.SEARCH else Panel.SETTINGS },
                onLogoClick = { panel = Panel.SEARCH; update = null }
            )
            Spacer(Modifier.height(10.dp))
            val conf = androidx.compose.ui.platform.LocalConfiguration.current
            val landscape = conf.screenWidthDp > conf.screenHeightDp
            val loading by hu.ompolytecso.android.player.StreamLoading.state.collectAsState()
            val hasPlayer = controller != null && (now.url != null || loading != null)
            val closePlayer = {
                hu.ompolytecso.android.player.StreamLoading.done()
                controller?.stop(); controller?.clearMediaItems(); Unit
            }
            MainBody(
                landscape = landscape,
                layout = settingsNow.landscapeLayout,
                hasPlayer = hasPlayer,
                playerHeader = { m -> PlayerHeaderCard(closePlayer, m) },
                player = { showHeader, area ->
                    if (controller != null) PlayerPanel(
                        controller, now, loading, showHeader, area,
                        release = showFull, onFullscreen = { fullscreen = true }, onClose = closePlayer
                    )
                }
            ) {
                when (panel) {
                    Panel.SEARCH -> SearchContent(vm, controller, now)
                    Panel.DOWNLOADS -> DownloadsPanel { panel = Panel.SEARCH }
                    Panel.SETTINGS -> {
                        // 25%-kal kisebb leptek, mint az Expert Jam beallitasainal
                        val dens = androidx.compose.ui.platform.LocalDensity.current
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(dens.density * 0.75f, dens.fontScale)
                        ) { SettingsPanel(onClose = { panel = Panel.SEARCH }, onUpdateFound = { update = it }, onCredits = { showCredits = true }, onSupport = { showSupport = true }) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        // A sarok-kameleon a panelek FOLOTT (PC: position fixed, z-index 1), kulonben
        // a panel hattere eltakarja. Kattintast nem fog el, mert nincs rajta kezelo.
        CornerChameleon()
        if (exitHintUntil > 0L) {
            Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 28.dp), contentAlignment = Alignment.BottomCenter) {
                Text(
                    tr("Nyomd meg még egyszer a kilépéshez"),
                    color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(OmpolyColors.PanelSolid)
                        .border(1.dp, OmpolyColors.Accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
        NoticeHost(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp, start = 16.dp, end = 16.dp))
        // Hibajelentes-ajanlat (felismert hiba utan) es a megnyitott jelentes
        if (!showMixer) LoginPromptCard(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp, start = 16.dp, end = 16.dp))
        if (!showMixer) ReportOfferCard(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp, start = 16.dp, end = 16.dp))
        if (showMixer) MixerScreen(onClose = { showMixer = false })
        if (showCredits) CreditsScreen(onClose = { showCredits = false })
        if (showSupport) SupportScreen(onClose = { showSupport = false })
        // MP3 tag-szerkeszto: teljes kepernyos reteg (a talalati kartya "Tag" gombjarol)
        TagEditorHost.request?.let { r ->
            TagEditorDialog(hit = r.hit, uri = r.uri, videoId = r.videoId, onClose = { TagEditorHost.request = null })
        }
        if (showFull && controller != null) FullscreenVideo(
            controller,
            lockLandscape = fullscreen,
            onExit = { if (!fullscreen) autoDismissed = true; fullscreen = false },
            onClose = { fullscreen = false; autoDismissed = true; controller.stop(); controller.clearMediaItems() }
        )
        update?.let { UpdateDialog(it) { update = null } }
        ReportHost.open?.let { r -> ReportDialog(r) { ReportHost.open = null } }
        NoInternetCard(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp, start = 16.dp, end = 16.dp))
        if (LoginHost.open) YouTubeLoginScreen { LoginHost.open = false }
        crash?.let { text ->
            CrashDialog(text) {
                java.io.File(crashCtx.filesDir, "crash.txt").delete()
                crash = null
            }
        }
    }
}

// ---------------------------------------------------------------- hatter, fejlec

@Composable
private fun JungleBackground() {
    // PC: filter: saturate(.92) brightness(.72); opacity .82
    val dim = ColorMatrix().apply {
        setToSaturation(0.92f)
        val b = 0.72f
        timesAssign(ColorMatrix(floatArrayOf(b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
    }
    Image(
        painter = painterResource(R.drawable.jungle_frame),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alpha = 0.82f,
        colorFilter = ColorFilter.colorMatrix(dim),
        modifier = Modifier.fillMaxSize()
    )
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0x8806100C), Color(0x3306100C), Color(0x9906100C)))
        )
    )
}

// PC (.corner-chameleon): jobb also sarok, 95 px szeles, right -7 px, bottom -6 px,
// atlatszosag .92.
@Composable
private fun CornerChameleon() {
    Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.BottomEnd) {
        Image(
            painter = painterResource(R.drawable.corner_chameleon),
            contentDescription = null,
            alpha = 0.92f,
            modifier = Modifier
                .offset(x = 7.dp, y = 6.dp)
                .width(95.dp)
        )
    }
}

internal fun Modifier.glassPanel() = this
    .clip(PanelShape)
    .background(OmpolyColors.Panel)
    .border(1.dp, OmpolyColors.Line, PanelShape)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TopBar(onMixerClick: () -> Unit, onDownloadsClick: () -> Unit, onSettingsClick: () -> Unit, onLogoClick: () -> Unit = {}) {
    val ctx = LocalContext.current
    val infos by WorkManager.getInstance(ctx)
        .getWorkInfosByTagFlow(DownloadWorker.TAG)
        .collectAsState(initial = emptyList())
    val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
    val queued = infos.count { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }
    val converting = running?.progress?.getString(DownloadWorker.KEY_PHASE) == DownloadWorker.PHASE_CONVERT
    val phaseColor = if (converting) OmpolyColors.DlOrange else OmpolyColors.DlYellow
    // Frissen elkeszult letoltes: a karika par masodpercig zold pipat mutat. Csak olyan
    // letoltesnel, amit ebben a futasban mi lattunk futni vagy varakozni (a korabban
    // befejezettek indulaskor ne villantsanak pipat).
    val activeIds = infos.filter { !it.state.isFinished }.map { it.id }.toSet()
    val doneIds = infos.filter { it.state == WorkInfo.State.SUCCEEDED }.map { it.id }.toSet()
    val seenActive = remember { mutableSetOf<java.util.UUID>() }
    seenActive += activeIds
    var showDone by remember { mutableStateOf(false) }
    var doneTick by remember { mutableStateOf(0) }
    val justDone = doneIds.filter { it in seenActive }
    if (justDone.isNotEmpty()) {
        seenActive -= justDone.toSet()
        SideEffect { doneTick++ }
    }
    LaunchedEffect(doneTick) {
        if (doneTick > 0) {
            showDone = true
            kotlinx.coroutines.delay(4000)
            showDone = false
        }
    }
    val barShape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)

    Row(
        Modifier
            .fillMaxWidth()
            .clip(barShape)
            .background(Brush.horizontalGradient(listOf(Color(0xC707130D), Color(0xAD08180F), Color(0xD107130D))))
            .border(1.dp, OmpolyColors.Line, barShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // a kameleonra koppintva mindig a fooldalra (kereses) ter vissza
        Box(Modifier.clip(CircleShape).clickable(onClick = onLogoClick)) { NeonBrandMark(50.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            NeonTitle("Ompoly-Tecső™ 3.", 16)
            // Futo letoltes: a PC fejlechez hasonloan kis felirattal a cim alatt
            if (running != null) {
                val isVideo = running.tags.contains("mode:${DownloadWorker.MODE_VIDEO}")
                val label = when {
                    !converting -> if (isVideo) tr("MP4 LETÖLTÉS · ") else tr("MP3 LETÖLTÉS · ")
                    isVideo -> tr("MP4 ÖSSZEFŰZÉS · ")
                    else -> tr("MP3 ÁTALAKÍTÁS · ")
                }
                Text(
                    label + workTitle(running),
                    color = phaseColor, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp).basicMarquee()
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.clip(CircleShape).clickable(onClick = onDownloadsClick)) {
            if (running != null) {
                val pct = running.progress.getInt(DownloadWorker.KEY_PROGRESS, 0)
                ProgressRing(pct / 100f, "$pct", phaseColor)
            } else if (queued > 0) {
                ProgressRing(null, null, OmpolyColors.DlYellow)
            } else if (showDone) {
                ProgressRing(1f, null, OmpolyColors.DlDone, done = true)
            } else {
                ProgressRing(0f, null)
            }
        }
        Spacer(Modifier.width(8.dp))
        // eXpert miXer (a PC-s V2 ikon sotetkek szinevel)
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .border(1.dp, Color(0xFF4F7DFF).copy(alpha = 0.7f), CircleShape)
                .clickable(onClick = onMixerClick),
            contentAlignment = Alignment.Center
        ) {
            ExpertJamIcon(Modifier.size(38.dp))
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .border(1.dp, OmpolyColors.LineStrong, CircleShape)
                .clickable(onClick = onSettingsClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.SettingsIcon, tr("Beállítások"), tint = OmpolyColors.Accent, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ProgressRing(progress: Float?, label: String?, color: Color = OmpolyColors.Accent, done: Boolean = false) {
    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
        if (progress == null) {
            CircularProgressIndicator(Modifier.fillMaxSize(), color = color, strokeWidth = 3.dp)
        } else {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxSize(),
                color = color,
                trackColor = OmpolyColors.LineStrong,
                strokeWidth = 3.dp
            )
        }
        if (done) Icon(Icons.Filled.Check, tr("Kész"), tint = OmpolyColors.DlDone, modifier = Modifier.size(20.dp))
        else if (label != null) Text(label, color = OmpolyColors.Text, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        else Icon(Icons.Filled.Download, tr("Letöltések"), tint = OmpolyColors.Accent, modifier = Modifier.size(18.dp))
    }
}

// ---------------------------------------------------------------- Lombkorona lejatszo

@OptIn(UnstableApi::class)
@Composable
private fun PlayerPanel(
    controller: MediaController, now: NowPlaying, loading: hu.ompolytecso.android.player.StreamLoading.State?,
    showHeader: Boolean, area: PlayerArea,
    release: Boolean, onFullscreen: () -> Unit, onClose: () -> Unit
) {
    val title = loading?.title?.takeIf { it.isNotBlank() } ?: now.title
    PlayerCard(title, now.isVideo || loading != null, showHeader, area, onClose) { mod ->
      Box(mod) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                }
            },
            update = { v ->
                // Teljes kepernyonel a kis lejatszo elengedi a kepet
                v.player = if (release) null else controller
                v.setFullscreenButtonClickListener(if (now.isVideo) PlayerView.FullscreenButtonClickListener { onFullscreen() } else null)
                v.setFullscreenButtonState(false)
            },
            onRelease = { it.player = null }
        )
        if (loading != null) LoadingOverlay(loading)
      }
    }
}

/** Betoltes kozben: a szam cime es hogy dolgozunk (a tartalek motornal tovabb tart). */
@Composable
private fun LoadingOverlay(state: hu.ompolytecso.android.player.StreamLoading.State) {
    Column(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f)).padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = OmpolyColors.Accent, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(12.dp))
        if (state.title.isNotBlank()) Text(
            state.title, color = OmpolyColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (state.backup) tr("Más úton töltöm be – ez akár 20 másodperc is lehet, kérlek várj…")
            else tr("Betöltés… kérlek várj"),
            color = OmpolyColors.Muted, fontSize = 12.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/**
 * Teljes kepernyos video, rejtett rendszersavokkal; Vissza = kilepes.
 * [lockLandscape]: a gombbal kert teljes kepernyo fekvo videonal fekvobe forgat; a forgatasra
 * nyilo nem rogzit, igy allo helyzetbe forditva kilep. A jobb felso X a vezerlokkel jelenik meg.
 */
@OptIn(UnstableApi::class)
@Composable
private fun FullscreenVideo(controller: MediaController, lockLandscape: Boolean, onExit: () -> Unit, onClose: () -> Unit) {
    val activity = LocalContext.current as? android.app.Activity
    var controls by remember { mutableStateOf(true) }
    Dialog(
        onDismissRequest = onExit,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(lockLandscape) {
            val oldOrientation = activity?.requestedOrientation
            val size = controller.videoSize
            if (lockLandscape && size.width > 0 && size.width >= size.height) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            window?.let { w ->
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                WindowCompat.getInsetsController(w, w.decorView).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }
            onDispose {
                if (lockLandscape && oldOrientation != null) activity?.requestedOrientation = oldOrientation
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        setShowNextButton(false)
                        setShowPreviousButton(false)
                        setFullscreenButtonState(true)
                        setFullscreenButtonClickListener { onExit() }
                        setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { vis ->
                            controls = vis == android.view.View.VISIBLE
                        })
                        player = controller
                    }
                },
                onRelease = { it.player = null }
            )
            NoInternetCard(Modifier.align(Alignment.Center).padding(24.dp))
            if (controls) Icon(
                Icons.Filled.Close, tr("Bezárás"), tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(onClick = onClose)
                    .padding(8.dp)
            )
        }
    }
}

private fun switchMode(c: MediaController, now: NowPlaying, mode: String) {
    val url = now.url ?: return
    if ((mode == PlaybackService.MODE_VIDEO) == now.isVideo) return
    val pos = c.currentPosition
    c.setMediaItem(MediaItem.Builder().setMediaId(PlaybackService.mediaId(mode, url)).build(), pos)
    c.prepare()
    c.play()
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) OmpolyColors.Background else OmpolyColors.Muted,
        fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) OmpolyColors.Accent else OmpolyColors.Panel2)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

// ---------------------------------------------------------------- kereses

/**
 * (2026-12-18) Helyorzo szoveg, amely legfeljebb ket sorba tordelve mindig teljesen kifer a
 * rendelkezesre allo helyen (szelesseg es magassag), minden nyelven: a legnagyobb olyan
 * betumeretet valasztja maxSize..minSize kozott, amelynel sem a sorok szama, sem a magassag
 * nem lep tul. Elore merve, igy nincs villanas.
 */
@Composable
private fun FitText(text: String, color: Color, maxSize: Float, minSize: Float) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        val c = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val style = remember(text, c) {
            var size = maxSize
            var st: TextStyle
            while (true) {
                st = TextStyle(fontFamily = Inter, fontSize = size.sp, lineHeight = (size * 1.15f).sp, color = color)
                val r = measurer.measure(text, st, maxLines = 2, constraints = c)
                if (!r.hasVisualOverflow || size <= minSize) break
                size -= 0.5f
            }
            st
        }
        Text(text, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SearchContent(vm: MainViewModel, controller: MediaController?, now: NowPlaying) {
    val state by vm.state.collectAsState()
    val focus = LocalFocusManager.current
    val doSearch = { focus.clearFocus(); vm.search() }
    val libCtx = LocalContext.current
    // Zene mappa (Music/Ompoly-Tecso 3) <-> talalatok: "MP3 megvan" es "Tag" gomb.
    // Frissul: uj kereseskor, es ha egy letoltes elkeszult.
    val ownedMp3 by hu.ompolytecso.android.tag.Mp3Library.owned.collectAsState()
    val doneDownloads by WorkManager.getInstance(libCtx)
        .getWorkInfosByTagFlow(DownloadWorker.TAG)
        .collectAsState(initial = emptyList())
    val doneCount = doneDownloads.count { it.state == WorkInfo.State.SUCCEEDED }
    LaunchedEffect(state.results, doneCount) {
        runCatching { hu.ompolytecso.android.tag.Mp3Library.refresh(libCtx, state.results.map { it.videoId() }.toSet()) }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0A1711))
                .border(1.dp, OmpolyColors.LineStrong, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, null, tint = OmpolyColors.Coral, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (state.query.isEmpty()) {
                    FitText(tr("Keresés a YouTube-on… vagy illeszd be a linket"), OmpolyColors.Muted, maxSize = 14f, minSize = 7f)
                }
                BasicTextField(
                    value = state.query,
                    onValueChange = vm::onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = OmpolyColors.Text),
                    cursorBrush = SolidColor(OmpolyColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (state.query.isNotEmpty()) {
                Icon(
                    Icons.Filled.Close, tr("Törlés"), tint = OmpolyColors.Muted,
                    modifier = Modifier.size(28.dp).clip(CircleShape).clickable { vm.clearSearch() }.padding(5.dp)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .height(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OmpolyColors.Coral)
                .clickable { doSearch() }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(tr("Keresés"), color = Color(0xFF1B0E08), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
    }

    when {
        state.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
            CircularProgressIndicator(color = OmpolyColors.Accent)
        }
        state.error != null -> Text(state.error!!, color = OmpolyColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
        state.results.isEmpty() -> JungleTitle()
        else -> {
            Text(
                if (state.fromLink) tr("Videó a YouTube-linkről") else tr("{0} találat a dzsungelben", state.results.size),
                color = OmpolyColors.Muted, fontSize = 11.sp,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp)
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(state.results, key = { it.url }) { hit ->
                    val owned = ownedMp3[hit.videoId()]
                    ResultCard(
                        hit, controller, selected = hit.url == now.url, queue = state.results,
                        ownedMp3 = owned,
                        onTag = { if (owned != null) TagEditorHost.request = TagEditorRequest(hit, owned, hit.videoId()) },
                        onReveal = { openFolder(libCtx, hu.ompolytecso.android.tag.Mp3Library.FOLDER) }
                    )
                }
            }
        }
    }
}

/** "YouTube dzsungel" felirat, mint a PC fooldalon. */
@Composable
private fun JungleTitle() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = OmpolyColors.Text, fontWeight = FontWeight.Normal)) { append("YouTube ") }
                withStyle(
                    SpanStyle(
                        color = OmpolyColors.Warning, fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold,
                        shadow = Shadow(OmpolyColors.Coral, blurRadius = 16f)
                    )
                ) { append(tr("dzsungel")) }
            },
            fontSize = 34.sp, textAlign = TextAlign.Center, letterSpacing = (-1).sp
        )
    }
}

@Composable
internal fun ResultCard(
    hit: SearchHit,
    controller: MediaController?,
    selected: Boolean,
    queue: List<SearchHit> = emptyList(),
    ownedMp3: android.net.Uri? = null,
    onTag: () -> Unit = {},
    onReveal: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(16.dp)

    fun play() {
        val c = controller ?: return
        hu.ompolytecso.android.player.StreamQueue.urls = queue.map { it.url }
        hu.ompolytecso.android.player.StreamLoading.start(hit.url, hit.title)
        c.setMediaItem(MediaItem.Builder().setMediaId(PlaybackService.mediaId(PlaybackService.MODE_VIDEO, hit.url)).build())
        c.prepare()
        c.play()
    }

    // A kartyan a betunagyitas legfeljebb 130%: e folott a gombsor egy sorban, fix
    // magassagu gombokkal nem ferne el (a telefon 200%-os betujevel szetesne).
    val baseDensity = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(baseDensity.density, minOf(baseDensity.fontScale, MAX_CARD_FONT_SCALE))
    ) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Color(0xFF15301F) else Color(0xCC112419))
            .border(
                BorderStroke(
                    if (selected) 1.5.dp else 1.dp,
                    if (selected) OmpolyColors.Accent.copy(alpha = 0.75f) else OmpolyColors.Line
                ),
                shape
            )
            .padding(8.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            // A belyegkepre koppintva ugyanaz tortenik, mint a Stream gombra: indul a Lombkorona lejatszo
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClickLabel = tr("▶  Stream lejátszás")) { play() }
                    .testTag("resultThumbnail")
            ) {
                AsyncImage(
                    model = hit.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(118.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(OmpolyColors.Panel2)
                )
                if (hit.durationSec > 0) Text(
                    formatDuration(hit.durationSec),
                    color = OmpolyColors.Text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    hit.title, color = OmpolyColors.Text, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                    lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                // Csatornanev + "MP3 megvan" cimke egy sorban: a nev kap "..."-ot, a cimke mindig teljes
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        hit.uploader, color = OmpolyColors.Muted, fontSize = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    if (ownedMp3 != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            tr("✓ MP3 megvan"), color = OmpolyColors.Accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                            maxLines = 1, softWrap = false,
                            modifier = Modifier
                                .testTag("ownedBadge")
                                .clip(RoundedCornerShape(50))
                                .background(OmpolyColors.AccentSoft)
                                .border(1.dp, OmpolyColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable(onClick = onReveal)
                                .padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // Szuk helyen (kis telefon, nagy betu, hosszu forditas) roviden: "▶ Stream"
            CardButton(tr("▶  Stream lejátszás"), OmpolyColors.Coral, Modifier.weight(2f), shortLabel = "▶  Stream") { play() }
            // A gombok szelesseget a sulyok adjak, nem a felirat: a "Tag" gomb pontosan
            // akkora es ott van, mint az MP3 gomb (kis telefonon, nagy betuvel is).
            if (ownedMp3 != null) {
                CardButton(tr("✎  Tag"), OmpolyColors.Accent, Modifier.weight(1f), onClick = onTag)
            } else {
                CardButton("♫  MP3", OmpolyColors.Text, Modifier.weight(1f)) {
                    DownloadWorker.enqueue(ctx, hit.url, hit.title, DownloadWorker.MODE_AUDIO)
                }
            }
            CardButton("↓  MP4", OmpolyColors.Text, Modifier.weight(1f)) {
                DownloadWorker.enqueue(ctx, hit.url, hit.title, DownloadWorker.MODE_VIDEO)
            }
            CardButton("+ DJ", OmpolyColors.Accent, Modifier.weight(0.85f)) {
                hu.ompolytecso.android.dj.DjEngine.addYouTube(hit.url, hit.title, hit.uploader, hit.thumbnail)
                Notice.show(tr("Felkerült a mixer sorába · {0}", hit.title))
            }
        }
    }
    }
}

/** A talalati kartya legnagyobb betunagyitasa (a rendszerbeallitas felett is). */
internal const val MAX_CARD_FONT_SCALE = 1.3f

@Composable
private fun CardButton(label: String, color: Color, modifier: Modifier, shortLabel: String? = null, onClick: () -> Unit) {
    Box(
        modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A3326))
            .border(1.dp, OmpolyColors.Line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ButtonLabel(label, color, 11f, shortLabel = shortLabel)
    }
}

/**
 * Egysoros felirat, ami mindig kifer a gombba: ha a betumeret (pl. a telefon nagyitott
 * betui miatt) tul nagy lenne, lepesenkent kisebb betuvel rajzolja - a gomb merete nem valtozik.
 */
@Composable
internal fun ButtonLabel(label: String, color: Color, maxSp: Float, minSp: Float = 7f, shortLabel: String? = null) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val maxPx = constraints.maxWidth
        // Ugyanaz a stilus a meresnel es a rajzolasnal (a tema betukoze is benne van)
        val base = LocalTextStyle.current.merge(TextStyle(color = color, fontWeight = FontWeight.ExtraBold, fontFamily = Inter))
        fun fit(text: String): Pair<Float, Boolean> {
            var sp = maxSp
            while (true) {
                val w = measurer.measure(text, base.copy(fontSize = sp.sp), maxLines = 1, softWrap = false).size.width
                if (w <= maxPx) return sp to true
                if (sp <= minSp) return sp to false
                sp -= 0.5f
            }
        }
        // Ha a teljes felirat csak nagyon apro betuvel ferne ki, a rovid valtozat jon
        val (shown, size, fits) = remember(label, shortLabel, maxPx, density, base) {
            val (sp, ok) = fit(label)
            if (shortLabel != null && (!ok || sp < maxSp * 0.8f)) {
                val (sp2, ok2) = fit(shortLabel)
                Triple(shortLabel, sp2, ok2)
            } else Triple(label, sp, ok)
        }
        // A kepernyo-galeria tesztje errol a jelolesrol tudja, ha egy felirat a legkisebb
        // betuvel sem fer ki.
        Text(
            shown, style = base.copy(fontSize = size.sp),
            maxLines = 1, softWrap = false,
            modifier = Modifier.testTag(if (fits) "cardButtonLabel" else "cardButtonLabelOverflow")
        )
    }
}

private fun formatDuration(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}


/** Az elozo osszeomlas leirasa: kepernyokep vagy masolas a fejlesztonek. */
@Composable
private fun CrashDialog(text: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .padding(16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(OmpolyColors.PanelSolid)
                .border(1.dp, OmpolyColors.Danger.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .padding(14.dp)
        ) {
            Text(tr("HIBA AZ ELŐZŐ FUTÁSBAN"), color = OmpolyColors.Danger, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            Spacer(Modifier.height(6.dp))
            Text(tr("A program váratlanul leállt. Küldd el ezt a leírást (képernyőkép vagy Másolás):"), color = OmpolyColors.Text, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                text.lines().take(18).joinToString("\n"),
                color = OmpolyColors.Muted, fontSize = 9.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                lineHeight = 11.sp,
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(tr("Másolás"), filled = true) {
                    val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                    cm.setPrimaryClip(android.content.ClipData.newPlainText(tr("Ompoly hiba"), text))
                }
                PillButton(tr("Jelentés küldése"), color = OmpolyColors.Warning) {
                    ReportHost.open = hu.ompolytecso.android.data.ErrorReports.crash(text)
                    onClose()
                }
                PillButton(tr("Bezárás"), onClick = onClose)
            }
        }
    }
}


/** Az Expert Jam ikonja: ket deck es alattuk a crossfader (64-es racson rajzolva). */
@Composable
private fun ExpertJamIcon(modifier: Modifier) {
    val c = Color(0xFF6E9BFF)
    androidx.compose.foundation.Canvas(modifier) {
        val u = size.minDimension / 64f
        val w = 2.5f * u
        for (x in listOf(21f, 43f)) {
            drawCircle(c, 9f * u, androidx.compose.ui.geometry.Offset(x * u, 28f * u), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawCircle(c, 2.5f * u, androidx.compose.ui.geometry.Offset(x * u, 28f * u))
        }
        drawLine(c, androidx.compose.ui.geometry.Offset(20f * u, 45f * u), androidx.compose.ui.geometry.Offset(44f * u, 45f * u), w,
            cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawRoundRect(c, androidx.compose.ui.geometry.Offset(29f * u, 41f * u), androidx.compose.ui.geometry.Size(6f * u, 8f * u),
            androidx.compose.ui.geometry.CornerRadius(1.5f * u))
    }
}

/** A talalat YouTube-azonositoja (a letoltott MP3 rejtett kulcsa ugyanez). */
internal fun SearchHit.videoId(): String = hu.ompolytecso.android.tag.Id3.youtubeIdFromText(url)

package hu.ompolytecso.android.ui

import hu.ompolytecso.android.i18n.tr

import android.content.res.Configuration
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Eject
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import hu.ompolytecso.android.R
import hu.ompolytecso.android.data.Settings
import hu.ompolytecso.android.dj.Deck
import hu.ompolytecso.android.dj.DeckProcessor
import hu.ompolytecso.android.dj.DjEngine
import hu.ompolytecso.android.dj.DjState
import hu.ompolytecso.android.dj.DjTrack
import hu.ompolytecso.android.dj.TrackAnalyzer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin

// ---------------------------------------------------------------- eXpert stilus

private object Ex {
    val Bg = Color(0xFF0C1410)
    val Panel = Color(0xFF181C1B)
    val PanelHi = Color(0xFF22272A)
    val Gold = Color(0x99C9A15A)
    val GoldSolid = Color(0xFFC9A15A)
    val Display = Color(0xFF07100C)
    val Green = Color(0xFF6CF08A)
    val Blue = Color(0xFF5AB4FF)
    val Text = Color(0xFFE8EDE6)
    val Muted = Color(0xFF8E9A92)
    val Orange = Color(0xFFE88A3A)
}

private val Mono = FontFamily.Monospace

/** Az eXpert miXer "Normal" bakelit-gyujtemenye (23 lemez). */
val RECORDS = intArrayOf(
    R.drawable.rec_n001_zebra, R.drawable.rec_n002_roma, R.drawable.rec_n003_greenmonster, R.drawable.rec_n004_beatrice,
    R.drawable.rec_n005_japansun, R.drawable.rec_n006_lazio, R.drawable.rec_n007_orange, R.drawable.rec_n009_olaj,
    R.drawable.rec_n010_dott, R.drawable.rec_n011_white, R.drawable.rec_n012_grey, R.drawable.rec_n013_red,
    R.drawable.rec_n014_blood, R.drawable.rec_n015_orange, R.drawable.rec_n016_yellow, R.drawable.rec_n017_pink,
    R.drawable.rec_n018_purple, R.drawable.rec_n019_blue, R.drawable.rec_n020_turkis, R.drawable.rec_n021_green,
    R.drawable.rec_n022_poison, R.drawable.rec_n023_mustar, R.drawable.rec_n024_barun
)
val RECORD_NAMES = listOf(
    "Zebra", "Roma", "Green Monster", "Beatrice", "Japan Sun", "Lazio", "Orange", "Olaj", "Dott", "White", "Grey", "Red",
    "Blood", "Orange 2", "Yellow", "Pink", "Purple", "Blue", "Türkiz", "Green", "Poison", "Mustár", "Barun"
)

/** Bakelit studiofenyek (a PC-s vinyl-lights.js alapjan): fo feny (screen) + finom csik (soft-light). */
private val LIGHTS = listOf(
    Triple("shadow1", "Széles stúdió", R.drawable.light_shadow1_a to R.drawable.light_shadow1_b),
    Triple("shadow2", "Ezüstcsík", R.drawable.light_shadow2_a to R.drawable.light_shadow2_b),
    Triple("shadow4", "Lágy kék", R.drawable.light_shadow4_a to R.drawable.light_shadow4_b),
    Triple("koi", "Keresztfény", R.drawable.light_koi_a to R.drawable.light_koi_b)
)

private fun Modifier.exPanel() = this
    .clip(RoundedCornerShape(12.dp))
    .background(Brush.verticalGradient(listOf(Ex.PanelHi, Ex.Panel)))
    .border(1.dp, Ex.Gold, RoundedCornerShape(12.dp))

/** A PC-s kefelt fem, arany keretes elolap. */
private fun Modifier.pcBox() = this.pcPanel(11.dp)

@Composable
fun MixerScreen(onClose: () -> Unit) {
    var showSettings by remember { mutableStateOf(false) }
    BackHandler { if (showSettings) showSettings = false else onClose() }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val st by Settings.state.collectAsState()
    val keepOn = st.djKeepScreen == 2 || (st.djKeepScreen == 1 && (DjEngine.a.playing || DjEngine.b.playing))
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Ex.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            MixerTopBar(onClose, onSettings = { showSettings = !showSettings })
            Spacer(Modifier.height(6.dp))
            if (showSettings) {
                // A beallitasok 25%-kal kisebb leptekben: ugyanazok a panel-elemek, mint a fooldalon, csak kisebben
                val dens = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(dens.density * 0.75f, dens.fontScale)
                ) {
                    Column(Modifier.fillMaxSize().exPanel().padding(12.dp)) { MixerSettings { showSettings = false } }
                }
            } else if (landscape) {
                // Fekvo: egy kepernyo, tukorszimmetrikus: A | kozep | B
                Row(Modifier.fillMaxSize().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeckBlock(DjEngine.a, Modifier.weight(1f).fillMaxHeight(), compact = true)
                    Column(Modifier.weight(0.9f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CrossfaderPanel()
                        // nyitott pad-ful eseten a lejatszasi lista helyen a pad-panel (A balra, B jobbra)
                        val openPads = listOf(DjEngine.a, DjEngine.b).filter { it.padTab != null }
                        if (openPads.isEmpty()) QueueBlock(Modifier.weight(1f), lazy = true)
                        else Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            // A mindig felul, B alatta
                            for (pd in openPads) CenterPadPanel(pd, Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                    DeckBlock(DjEngine.b, Modifier.weight(1f).fillMaxHeight(), compact = true)
                }
            } else {
                // Allo: a ket lejatszo egymas mellett (faderrel, EQ-val), alattuk soronkent
                // A | B: kijelzo, lejatszas, tempo; teljes soron a crossfader; A | B pad-sor; a sor.
                Column(Modifier.fillMaxSize().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PortraitTopRow()
                    side { m -> Box(m) { DeckDisplay(DjEngine.a, true) } } and { m -> Box(m) { DeckDisplay(DjEngine.b, true) } }
                    side { m -> Box(m) { TransportPanel(DjEngine.a, compact = true) } } and { m -> Box(m) { TransportPanel(DjEngine.b, compact = true) } }
                    side { m -> Box(m) { TempoRow(DjEngine.a, compact = true) } } and { m -> Box(m) { TempoRow(DjEngine.b, compact = true) } }
                    CrossfaderPanel()
                    side { m -> Box(m) { PadBar(DjEngine.a) } } and { m -> Box(m) { PadBar(DjEngine.b) } }
                    QueueBlock(Modifier.weight(1f), lazy = true)
                }
            }
        }
        if (!showSettings) VinylFlights()
    }
}

// ---------------------------------------------------------------- lemez-repulesek (feltetel, lemezelnyelo res)

/** A lemezelnyelo res: slot-in meghajto, mint egy hifi toronyban vagy PC-ben; talca nincs. */
@Composable
private fun VinylSlot() {
    val density = androidx.compose.ui.platform.LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // a res olyan hosszu, mint a lemez atmeroje (ha elfer)
        val disc = hu.ompolytecso.android.dj.VinylAnchors.decks.values.firstOrNull()?.width
        val discDp = disc?.let { with(density) { it.toDp() } } ?: 140.dp
        val w = minOf(maxWidth, discDp + 28.dp)
        val led = hu.ompolytecso.android.dj.VinylAnchors.slotLed
        val glow by androidx.compose.animation.core.animateFloatAsState(if (led) 1f else 0f, tween(if (led) 180 else 600), label = "slotGlow")
        Canvas(
            Modifier.width(w).height(16.dp)
                .onGloballyPositioned {
                    hu.ompolytecso.android.dj.VinylAnchors.slot = it.boundsInRoot()
                    hu.ompolytecso.android.dj.VinylAnchors.slotVertical = false
                }
        ) {
            val W = size.width; val H = size.height
            val r = 4.dp.toPx()
            // elolap: sotet, csiszolt fem, arany szegellyel (mint a pult paneljei)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0xFF3A403D), Color(0xFF1B201E), Color(0xFF111513), Color(0xFF1E2321))),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r)
            )
            // finom vizszintes csiszolas
            var y = 1.5f
            while (y < H) {
                drawLine(Color.White.copy(alpha = 0.025f), Offset(r, y), Offset(W - r, y), 0.6f)
                y += 2.2f
            }
            drawRoundRect(
                Ex.Gold.copy(alpha = 0.55f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
                style = androidx.compose.ui.graphics.drawscope.Stroke(0.8.dp.toPx())
            )
            drawLine(Color.White.copy(alpha = 0.16f), Offset(r, 1.2f), Offset(W - r, 1.2f), 0.8f)
            // a res: kerekitett vegu, mely, fekete szaj
            val sw = W - 34.dp.toPx()
            val sh = 4.2.dp.toPx()
            val sx = (W - sw) / 2 - 4.dp.toPx()
            val sy = (H - sh) / 2
            val cr = androidx.compose.ui.geometry.CornerRadius(sh / 2)
            // felso ajak arnyeka, also ajak csillanasa
            drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(sx - 1f, sy - 1.6f), Size(sw + 2f, sh + 1.6f), cr)
            drawRoundRect(Color(0xFF020303), Offset(sx, sy), Size(sw, sh), cr)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.Black, Color(0xFF0A0D0C), Color(0xFF1A1F1D)), startY = sy, endY = sy + sh),
                Offset(sx, sy), Size(sw, sh), cr
            )
            drawLine(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.32f), Color.Transparent), startX = sx, endX = sx + sw),
                Offset(sx + sh / 2, sy + sh + 1.1f), Offset(sx + sw - sh / 2, sy + sh + 1.1f), 0.9f
            )
            // behuzaskor a res belseje felderul (hidegfeher fenycsik a szajban)
            if (glow > 0f) {
                drawRoundRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color(0xFFBFEFFF).copy(alpha = 0.75f * glow), Color(0xFFBFEFFF).copy(alpha = 0.75f * glow), Color.Transparent),
                        startX = sx, endX = sx + sw
                    ),
                    Offset(sx + 2f, sy + sh * 0.35f), Size(sw - 4f, sh * 0.4f), cr
                )
            }
            // LED a jobb szelen (halo nelkul): all = sotet, behuzas = zold
            val lc = Offset(W - 11.dp.toPx(), H / 2)
            drawCircle(Color.Black.copy(alpha = 0.6f), 2.6.dp.toPx(), lc)
            drawCircle(if (glow > 0.5f) Color(0xFF5CF08A) else Color(0xFF233029), 1.8.dp.toPx(), lc)
            drawCircle(Color.White.copy(alpha = 0.35f), 0.6.dp.toPx(), lc + Offset(-0.6.dp.toPx(), -0.6.dp.toPx()))
        }
    }
}

@Composable
private fun VinylFlights() {
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        for (d in listOf(DjEngine.a, DjEngine.b)) {
            d.depart?.let { f ->
                androidx.compose.runtime.key(f) {
                    if (hu.ompolytecso.android.dj.VinylAnchors.slotVertical) ArmDepartFlight(d, f, origin) else DepartFlight(d, f, origin)
                }
            }
            d.arrive?.let { f -> androidx.compose.runtime.key(f) { ArriveFlight(d, f, origin) } }
        }
    }
}

/** A forgo lemezt a megadott kozeppontban es atmerovel rajzolja (px, a reteg koordinataiban). */
@Composable
private fun FlyingDisc(
    record: Int, cx: Float, cy: Float, size: Float, angle: Float, lift: Float, clipBottom: Float = Float.MAX_VALUE,
    flip: Float = 0f, dim: Float = 0f, alpha: Float = 1f
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val sizeDp = with(density) { size.toDp() }
    Box(Modifier.fillMaxSize().drawWithContent {
        clipRect(0f, -10_000f, this.size.width, clipBottom) { this@drawWithContent.drawContent() }
    }) {
        Image(
            painterResource(RECORDS[record.coerceIn(0, RECORDS.size - 1)]), null,
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset((cx - size / 2).toInt(), (cy - size / 2).toInt()) }
                .size(sizeDp)
                .graphicsLayer {
                    // elere forditas a fuggoleges tengely korul (a sajat forgasat megtartva)
                    rotationY = flip * 87f
                    cameraDistance = 14f * this.density
                    shadowElevation = lift
                    shape = CircleShape
                    clip = false
                    this.alpha = alpha
                }
                .graphicsLayer { rotationZ = angle },
            colorFilter = if (dim > 0f) androidx.compose.ui.graphics.ColorFilter.tint(
                Color.Black.copy(alpha = dim * 0.85f), androidx.compose.ui.graphics.BlendMode.SrcAtop
            ) else null
        )
    }
}

@Composable
private fun DepartFlight(d: Deck, f: hu.ompolytecso.android.dj.VinylDepart, origin: Offset) {
    val slot = remember(f) { hu.ompolytecso.android.dj.VinylAnchors.slot }
    // ha a mixer kozben nem latszott (pl. a beallitasok voltak nyitva), nincs mit visszajatszani
    // (csak egyszer, az indulaskor vizsgalva - kulonben a repules kozepen megszakadna)
    val stale = remember(f) { System.currentTimeMillis() - f.at > 1500 }
    if (slot == null || stale) {
        LaunchedEffect(f) { if (d.depart === f) d.depart = null; DjEngine.releaseHold(d) }
        return
    }
    val size = f.from.width
    val sx = f.from.center.x - origin.x
    val sy = f.from.center.y - origin.y
    val line = slot.center.y - origin.y
    val tx = slot.center.x - origin.x
    val ty = line - size / 2
    val liftA = remember { Animatable(0f) }
    val glide = remember { Animatable(0f) }
    val pull = remember { Animatable(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(f) {
        // 1. felemelkedik a tanyerrol (az arnyeka no, a merete nem)
        liftA.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        // 2. atsiklik a res fole, a szele epp hozzaer
        glide.animateTo(1f, tween(760, easing = androidx.compose.animation.core.CubicBezierEasing(.3f, .05f, .2f, 1f)))
        DjEngine.releaseHold(d)
        // 3. egy pillanatra megall, a res LED-je felvillan
        hu.ompolytecso.android.dj.VinylAnchors.slotLed = true
        kotlinx.coroutines.delay(320)
        // 4. a res behuzza: lassan indul, aztan hatarozottan bemegy
        pull.animateTo(1f, androidx.compose.animation.core.keyframes {
            durationMillis = 760
            0.07f at 260 using LinearEasing
            1f at 760 using FastOutSlowInEasing
        })
        hu.ompolytecso.android.dj.VinylAnchors.slotLed = false
        if (d.depart === f) d.depart = null
    }
    DisposableEffect(f) { onDispose { hu.ompolytecso.android.dj.VinylAnchors.slotLed = false; DjEngine.releaseHold(d) } }
    val g = glide.value
    val cx = sx + (tx - sx) * g
    val cy = sy + (ty - sy) * g + pull.value * (size + 4f)
    val lift = with(density) { (14.dp * liftA.value * (1f - 0.6f * pull.value)).toPx() }
    FlyingDisc(f.record, cx, cy, size, f.angle, lift, clipBottom = if (pull.value > 0f || g >= 1f) line else Float.MAX_VALUE)
}

@Composable
private fun ArriveFlight(d: Deck, f: hu.ompolytecso.android.dj.VinylArrive, origin: Offset) {
    val target = remember(f) { hu.ompolytecso.android.dj.VinylAnchors.decks[d.name] }
    val stale = remember(f) { System.currentTimeMillis() - f.at > 1500 }
    if (target == null || stale) {
        LaunchedEffect(f) { if (d.arrive === f) d.arrive = null }
        return
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val cover = f.from
    val small = minOf(cover.width, cover.height)
    val ox = cover.center.x - origin.x
    val oy = cover.center.y - origin.y
    val rise = cover.height / 2 + small / 2 + with(density) { 2.dp.toPx() }
    val tx = target.center.x - origin.x
    val ty = target.center.y - origin.y
    val out = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    LaunchedEffect(f) {
        // a PC-hez hasonloan: eloszor kicsuszik a tasakbol (a borito mogul), aztan a tanyerra repul
        out.animateTo(1f, tween(620, easing = androidx.compose.animation.core.CubicBezierEasing(.22f, .72f, .24f, 1f)))
        fly.animateTo(1f, tween(820, easing = androidx.compose.animation.core.CubicBezierEasing(.24f, .68f, .2f, 1f)))
        if (d.arrive === f) d.arrive = null
    }
    val p = fly.value
    val sx = ox
    val sy = oy - rise * out.value
    val cx = sx + (tx - sx) * p
    val cy = sy + (ty - sy) * p
    val size = small + (target.width - small) * p
    val lift = with(density) { (10.dp * (1f - p) + 2.dp).toPx() }
    FlyingDisc(f.record, cx, cy, size, d.uiAngle, lift)
    // a tasak (borito) masolata a lemez folott, amig a lemez kibujik; utana elhalvanyul
    val coverAlpha = if (p <= 0f) 1f else (1f - p * 5f).coerceAtLeast(0f)
    if (coverAlpha > 0f) {
        val wDp = with(density) { cover.width.toDp() }
        val hDp = with(density) { cover.height.toDp() }
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset((cover.left - origin.x).toInt(), (cover.top - origin.y).toInt()) }
                .size(wDp, hDp)
                .graphicsLayer { alpha = coverAlpha }
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF2A302E)),
            contentAlignment = Alignment.Center
        ) {
            if (f.cover != null) AsyncImage(f.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text("♫", color = Ex.GoldSolid, fontSize = 14.sp)
        }
    }
}

@Composable
private fun MixerTopBar(onClose: () -> Unit, onSettings: () -> Unit) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val title: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack, tr("Vissza"), tint = Ex.Text,
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onClose).padding(6.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Ex.Orange, fontSize = 13.sp)) { append("e") }
                    withStyle(SpanStyle(color = Ex.GoldSolid, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)) { append("X") }
                    withStyle(SpanStyle(color = Ex.Orange, fontSize = 13.sp)) { append("pert ") }
                    withStyle(SpanStyle(color = Ex.GoldSolid, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)) { append("J") }
                    withStyle(SpanStyle(color = Ex.Orange, fontSize = 13.sp)) { append("am") }
                },
                fontFamily = Inter, fontWeight = FontWeight.SemiBold
            )
        }
    }
    val settings: @Composable () -> Unit = {
        Icon(
            Icons.Filled.Tune, tr("Mixer beállításai"), tint = Ex.GoldSolid,
            modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onSettings).padding(6.dp)
        )
    }
    if (landscape) {
        // Ugyanazok az aranyok, mint a deck | kozep | deck soron: a MASTER pont a crossfader-panel szelessegu
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { title() }
            MasterPanel(Modifier.weight(0.9f))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { settings() }
        }
    } else {
        // allo: a MASTER a fejlecben, a cim es a beallitasok gomb kozott
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            title()
            MasterPanel(Modifier.weight(1f).padding(horizontal = 8.dp))
            settings()
        }
    }
}

/** MASTER a PC szerint: zold panel, felirat, zold->sarga plazma, kek szegmenses %. */
@Composable
private fun MasterPanel(modifier: Modifier) {
    Row(
        modifier.pcPanel(10.dp, green = true).padding(horizontal = 10.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("MASTER", color = Pc.Label, fontSize = 8.sp, fontFamily = PcMono, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        PcSlider(
            value = DjEngine.master, onChange = { DjEngine.master = it; DjEngine.applyGains() },
            look = plasmaLook("master"),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        PcLcd("${(DjEngine.master * 100).toInt()}", unit = "%", ghost = "888")
    }
}

// ---------------------------------------------------------------- deck

/** Egy plazmasav kinezete a beallitasokbol. */
@Composable
private fun plasmaLook(key: String, mainDir: String = "main", altDir: String? = null): PlasmaLook {
    val all by hu.ompolytecso.android.data.PlasmaSettings.state.collectAsState()
    val p = all[key] ?: hu.ompolytecso.android.data.PlasmaSettings.DEFAULTS.getValue(key)
    return remember(p, mainDir, altDir) { plasmaLookOf(p, mainDir, altDir) }
}

/** Ket egyforma szelessegu oszlop egy sorban (allo nezet: A | B). */
private class PairRow(val left: @Composable (Modifier) -> Unit)

private fun side(left: @Composable (Modifier) -> Unit) = PairRow(left)

@Composable
private infix fun PairRow.and(right: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
        left(Modifier.weight(1f))
        right(Modifier.weight(1f))
    }
}

/** Allo nezet felso sora: A lejatszo | fuggoleges lemezelnyelo res | B lejatszo. */
@Composable
private fun PortraitTopRow() {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val slotW = 14.dp
        val gap = 3.dp
        val deckW = (maxWidth - slotW - gap * 2) / 2
        // a lemezjatszo magassaga ugyanugy, mint a PortraitDeckTop-ban (panel-padding 5 dp, fader 30 dp, koz 4 dp)
        val ttH = (deckW - 10.dp - 30.dp - 4.dp) / (852f / 666f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            PortraitDeckTop(DjEngine.a, Modifier.width(deckW))
            Box(Modifier.width(slotW).padding(top = 5.dp).height(ttH)) { VerticalVinylSlot() }
            PortraitDeckTop(DjEngine.b, Modifier.width(deckW))
        }
    }
}

/** Fuggoleges res a pult lapjaba vagva: ide engedi le a robotkar az elere forditott lemezt. */
@Composable
private fun VerticalVinylSlot() {
    val led = hu.ompolytecso.android.dj.VinylAnchors.slotLed
    val glow by androidx.compose.animation.core.animateFloatAsState(if (led) 1f else 0f, tween(if (led) 180 else 600), label = "vslotGlow")
    Canvas(
        Modifier.fillMaxSize().onGloballyPositioned {
            hu.ompolytecso.android.dj.VinylAnchors.slot = it.boundsInRoot()
            hu.ompolytecso.android.dj.VinylAnchors.slotVertical = true
        }
    ) {
        val W = size.width; val H = size.height
        val r = 4.dp.toPx()
        val cr = androidx.compose.ui.geometry.CornerRadius(r)
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF3A403D), Color(0xFF1B201E), Color(0xFF111513), Color(0xFF1E2321))), cornerRadius = cr)
        var x = 1.5f
        while (x < W) { drawLine(Color.White.copy(alpha = 0.025f), Offset(x, r), Offset(x, H - r), 0.6f); x += 2.2f }
        drawRoundRect(Ex.Gold.copy(alpha = 0.55f), cornerRadius = cr, style = androidx.compose.ui.graphics.drawscope.Stroke(0.8.dp.toPx()))
        // a robotkar tarolo nyilasa a res felso vegen (krom perem, mely fekete lyuk)
        val hub = Offset(W / 2, 7.dp.toPx())
        drawCircle(Brush.radialGradient(listOf(Color(0xFFE8ECEA), Color(0xFF6E7572), Color(0xFF2A2F2D)), center = hub - Offset(1f, 1f), radius = 5.4.dp.toPx()), 4.8.dp.toPx(), hub)
        // zart fedel (ket felbol, kozepen vagassal); a kar elott kinyilik
        drawCircle(Brush.radialGradient(listOf(Color(0xFFB9C0BD), Color(0xFF5B6260), Color(0xFF2A2F2D)), center = hub - Offset(0.8f, 0.8f), radius = 3.8.dp.toPx()), 3.5.dp.toPx(), hub)
        drawLine(Color.Black.copy(alpha = 0.7f), hub - Offset(3.3.dp.toPx(), 0f), hub + Offset(3.3.dp.toPx(), 0f), 0.6.dp.toPx())
        // maga a res
        val sw = 4.2.dp.toPx()
        val top = 14.dp.toPx(); val bottom = H - 12.dp.toPx()
        val sx = (W - sw) / 2
        val scr = androidx.compose.ui.geometry.CornerRadius(sw / 2)
        drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(sx - 1.6f, top - 1f), Size(sw + 1.6f, bottom - top + 2f), scr)
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color.Black, Color(0xFF0A0D0C), Color(0xFF1A1F1D)), startX = sx, endX = sx + sw),
            Offset(sx, top), Size(sw, bottom - top), scr
        )
        drawLine(
            Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.3f), Color.White.copy(alpha = 0.3f), Color.Transparent), startY = top, endY = bottom),
            Offset(sx + sw + 1.1f, top + sw / 2), Offset(sx + sw + 1.1f, bottom - sw / 2), 0.9f
        )
        if (glow > 0f) {
            drawRoundRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0xFFBFEFFF).copy(alpha = 0.75f * glow), Color(0xFFBFEFFF).copy(alpha = 0.75f * glow), Color.Transparent),
                    startY = top, endY = bottom
                ),
                Offset(sx + sw * 0.3f, top + 2f), Size(sw * 0.4f, bottom - top - 4f), scr
            )
        }
        // LED a res also vegen (halo nelkul)
        val lc = Offset(W / 2, H - 6.dp.toPx())
        drawCircle(Color.Black.copy(alpha = 0.6f), 2.6.dp.toPx(), lc)
        drawCircle(if (glow > 0.5f) Color(0xFF5CF08A) else Color(0xFF233029), 1.8.dp.toPx(), lc)
        drawCircle(Color.White.copy(alpha = 0.35f), 0.6.dp.toPx(), lc + Offset(-0.6.dp.toPx(), -0.6.dp.toPx()))
    }
}

/**
 * Allo nezet levetele: a res tetejebol kinyulo robotkar megfogja a lemez felso szelet, felemeli,
 * a res fole viszi, elere forditja (vekony fuggoleges vonal), a res pedig beszivja.
 */
@Composable
private fun ArmDepartFlight(d: Deck, f: hu.ompolytecso.android.dj.VinylDepart, origin: Offset) {
    val slot = remember(f) { hu.ompolytecso.android.dj.VinylAnchors.slot }
    val stale = remember(f) { System.currentTimeMillis() - f.at > 1500 }
    if (slot == null || stale) {
        LaunchedEffect(f) { if (d.depart === f) d.depart = null; DjEngine.releaseHold(d) }
        return
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val size = f.from.width
    val R = size / 2
    val sx = f.from.center.x - origin.x
    val sy = f.from.center.y - origin.y
    val tx = slot.center.x - origin.x
    val ty = slot.center.y - origin.y + with(density) { 1.dp.toPx() }
    // a kar talpa a res FELSO vegen, es a lemez ALSO szelet fogja: igy vegig kenyelmes tavolsagbol dolgozik,
    // soha nem csuklik ossze a talpa folott
    val hub = Offset(slot.center.x - origin.x, slot.top - origin.y + with(density) { 7.dp.toPx() })
    val emerge = remember { Animatable(0f) }   // a kar kicsuszik a tarolo nyilasbol
    val foldBack = remember { Animatable(0f) } // elengedes utan visszahajlik
    val reach = remember { Animatable(0f) }    // a kar kinyulik a lemez felso szelehez
    val grip = remember { Animatable(0f) }     // az ujjak zarodnak
    val liftA = remember { Animatable(0f) }
    val carry = remember { Animatable(0f) }
    val flip = remember { Animatable(0f) }
    val sink = remember { Animatable(0f) }
    val retract = remember { Animatable(0f) }
    LaunchedEffect(f) {
        // a res felderul, a behajlitott kar sotetbol kiemelkedik (felulrol nezve: no es vilagosodik)
        hu.ompolytecso.android.dj.VinylAnchors.slotLed = true
        kotlinx.coroutines.delay(170)   // elobb a nyilas fedele nyilik ki
        emerge.animateTo(1f, tween(780, easing = androidx.compose.animation.core.CubicBezierEasing(.35f, .1f, .35f, 1f)))
        hu.ompolytecso.android.dj.VinylAnchors.slotLed = false
        reach.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        grip.animateTo(1f, tween(110))
        liftA.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
        kotlinx.coroutines.coroutineScope {
            launch { carry.animateTo(1f, tween(620, easing = androidx.compose.animation.core.CubicBezierEasing(.3f, .05f, .2f, 1f))) }
            launch { kotlinx.coroutines.delay(260); flip.animateTo(1f, tween(460, easing = FastOutSlowInEasing)) }
        }
        // elere fordult: johet a kovetkezo lemez a sorbol
        DjEngine.releaseHold(d)
        hu.ompolytecso.android.dj.VinylAnchors.slotLed = true
        kotlinx.coroutines.delay(260)
        grip.animateTo(0f, tween(90))
        kotlinx.coroutines.coroutineScope {
            launch { sink.animateTo(1f, androidx.compose.animation.core.keyframes {
                durationMillis = 620
                0.08f at 200 using LinearEasing
                1f at 620 using FastOutSlowInEasing
            }) }
            launch {
                // a kar visszahajlik, majd visszacsuszik a tarolo nyilasba
                kotlinx.coroutines.delay(80)
                foldBack.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
                hu.ompolytecso.android.dj.VinylAnchors.slotLed = true
                retract.animateTo(1f, tween(720, easing = androidx.compose.animation.core.CubicBezierEasing(.4f, 0f, .6f, 1f)))
            }
        }
        hu.ompolytecso.android.dj.VinylAnchors.slotLed = false
        kotlinx.coroutines.delay(220)   // a fedel bezarul
        if (d.depart === f) d.depart = null
    }
    DisposableEffect(f) { onDispose { hu.ompolytecso.android.dj.VinylAnchors.slotLed = false; DjEngine.releaseHold(d) } }
    val c = carry.value
    val cx = sx + (tx - sx) * c
    val cy = sy + (ty - sy) * c
    val s = sink.value
    val lift = with(density) { (14.dp * liftA.value * (1f - s)).toPx() }
    // a robotkar: valall- es konyokizulettel (2 szegmens), krom hengerek arnyekkal
    val gripPt = Offset(cx, cy + R * (1f - 0.16f * s))
    val startPt = Offset(sx, sy + R)
    val outward = if (d.name == 'A') -1f else 1f
    // kinyulas: a kar felig behajlitva emelkedik ki a resbol, onnan nyulik a lemezig;
    // visszahuzaskor elenged, kicsit felemelkedik, es visszasullyed a resbe (nem csuklik ossze)
    val segL = remember(f) { maxOf((startPt - hub).getDistance(), (Offset(tx, ty + R) - hub).getDistance()) * 0.56f }
    // behajlitott helyzet (ebben emelkedik ki a resbol): a fej a res mellett, kicsit lejjebb
    val folded = hub + Offset(outward * 0.3f * segL, 0.55f * segL)
    val armEnd = when {
        reach.value < 1f -> folded + (startPt - folded) * reach.value
        foldBack.value > 0f -> gripPt + (folded - gripPt) * foldBack.value
        else -> gripPt
    }
    // a kar a tarolo nyilasbol kigyozik elo: a feje vezet, a teste kovetkezik ugyanazon az uton
    // (vall -> konyok -> fej); a vegen ugyanigy, fejjel elol csuszik vissza. Nincs halvanyitas, nincs zsugoritas.
    val ext = if (emerge.value < 1f) emerge.value else 1f - retract.value
    // a fogofej a lemez szelen KIVUL ul, a pofak befele (a lemez kozepe fele) nyulnak ra a peremre;
    // a kar a fej hatuljahoz csatlakozik
    val jawDir = Offset(0f, -1f)
    val headBack = with(density) { 6.dp.toPx() }
    val ikEnd = armEnd - jawDir * headBack
    // milyen magasan jar a kar vege (a lemez felemelesevel egyutt) - ebbol az arnyek tavolsaga es a parallaxis
    val height = (if (reach.value < 1f) 0.25f + 0.1f * reach.value else 0.35f + 0.65f * liftA.value) * (1f - s * 0.6f) *
        (if (foldBack.value > 0f) 1f - 0.65f * foldBack.value else 1f)
    val jawOpen = 1f - grip.value
    // a konyok folyamatos marad: mindig a korabbi helyehez kozelebbi megoldast valasztjuk (nincs atbillenes)
    val prevElbow = remember(f) { arrayOf<Offset?>(null) }
    val elbowFull = armElbow(hub, ikEnd, segL, prevElbow[0], outward = outward).also { prevElbow[0] = it }
    val l1 = (elbowFull - hub).getDistance()
    val l2 = (ikEnd - elbowFull).getDistance()
    val visible = ext * (l1 + l2)
    val showArm = visible > 0.5f
    val dir1 = if (l1 > 0.01f) (elbowFull - hub) / l1 else Offset(0f, 1f)
    val dir2 = if (l2 > 0.01f) (ikEnd - elbowFull) / l2 else dir1
    val hasElbow = visible > l1
    val tip = if (hasElbow) elbowFull + dir2 * (visible - l1) else hub + dir1 * visible
    val travel = if (hasElbow) dir2 else dir1
    // a fej elo-csuszaskor a haladas iranyaba nez, a vegere fordul be a lemez fele
    val turn = ((ext - 0.85f) / 0.15f).coerceIn(0f, 1f)
    val headDir = (travel * (1f - turn) + jawDir * turn).let { v -> val l = v.getDistance(); if (l > 0.01f) v / l else jawDir }
    val headPos = tip + headDir * headBack
    val iris = remember { Animatable(0f) }
    LaunchedEffect(f) {
        // a nyilas fedele kinyilik a kar elott, es bezarul, amikor visszaert
        iris.animateTo(1f, tween(160))
        snapshotFlow { retract.value }.first { it >= 1f }
        iris.animateTo(0f, tween(200))
    }
    // 0. reteg: a nyitott nyilas (a res rajzan a zart fedel van)
    Canvas(Modifier.fillMaxSize()) {
        if (iris.value > 0f) {
            drawCircle(Color.Black, 3.6.dp.toPx() * iris.value, hub)
            drawCircle(Color.White.copy(alpha = 0.12f * iris.value), 3.6.dp.toPx() * iris.value, hub,
                style = androidx.compose.ui.graphics.drawscope.Stroke(0.6.dp.toPx()))
        }
    }
    // 1. reteg (a lemez ALATT): a kar arnyeka es az also pofa
    if (showArm) Canvas(Modifier.fillMaxSize()) {
        drawIntoCanvas { cv ->
            val nc = cv.nativeCanvas
            val sh = Offset(2.dp.toPx() + 9.dp.toPx() * height, 3.dp.toPx() + 11.dp.toPx() * height)
            val blur = 1.5.dp.toPx() + 3.dp.toPx() * height
            if (hasElbow) {
                rodShadow(nc, hub + sh * 0.25f, elbowFull + sh * 0.7f, 3.2.dp.toPx(), blur)
                rodShadow(nc, elbowFull + sh * 0.7f, tip + sh, 2.6.dp.toPx(), blur)
            } else rodShadow(nc, hub + sh * 0.25f, tip + sh * 0.7f, 3.2.dp.toPx(), blur)
            // also pofa: a lemez alatt, csak a szelen tul latszik
            jaw(nc, headPos, headDir, 1f, this)
        }
    }
    // a mely res: sullyedeskor a lemez sotetedik es (perspektivaban) kicsit kisebb lesz
    if (s < 1f) {
        FlyingDisc(f.record, cx, cy, size * (1f - 0.16f * s), f.angle, lift, flip = flip.value, dim = s, alpha = 1f - s * s)
        // az elere allitott lemez vastagsaga: vekony fekete el
        if (flip.value > 0.6f) {
            val a = ((flip.value - 0.6f) / 0.4f) * (1f - s)
            Canvas(Modifier.fillMaxSize()) {
                val h = R * (1f - 0.16f * s)
                drawLine(Color(0xFF0B0B0B).copy(alpha = a), Offset(cx, cy - h), Offset(cx, cy + h), 2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.18f * a), Offset(cx - 0.8.dp.toPx(), cy - h * 0.9f), Offset(cx - 0.8.dp.toPx(), cy + h * 0.9f), 0.5.dp.toPx())
            }
        }
    }
    // 2. reteg (a lemez FELETT): hengerek, izuletek, fej, felso pofa
    if (showArm) Canvas(Modifier.fillMaxSize()) {
        drawIntoCanvas { cv ->
            val nc = cv.nativeCanvas
            val k = 1f + 0.1f * height   // a kozelebbi (magasabban jaro) alkar kicsit nagyobbnak latszik
            if (hasElbow) {
                rod(nc, hub, elbowFull, 3.2.dp.toPx())
                sphere(nc, elbowFull, 3.6.dp.toPx(), false)
                rod(nc, elbowFull, tip, 2.6.dp.toPx() * k)
            } else rod(nc, hub, tip, 3.2.dp.toPx())
            // a vall gombje a nyilas peremen
            sphere(nc, hub, 4.2.dp.toPx(), true)
            gripperHead(nc, headPos, headDir, k, this)
            // felso pofa: nyitaskor felemelkedik (parallaxis + arnyek)
            val lift = Offset(-1f, -1.2f) * (jawOpen * 3.dp.toPx())
            jaw(nc, headPos + lift, headDir, k, this, shadowLift = jawOpen)
        }
    }
}

/**
 * Konyok helye ket egyforma szegmensnel. Elso alkalommal a kulso (a deck feleli) oldalra hajlik,
 * utana mindig az elozo helyehez kozelebbi megoldas jon - igy kepkockarol kepkockara nem billen at.
 */
private fun armElbow(s: Offset, t: Offset, l: Float, prev: Offset?, outward: Float): Offset {
    val v = t - s
    val d = v.getDistance().coerceIn(l * 0.2f, l * 1.998f)
    val base = kotlin.math.atan2(v.y, v.x)
    val a = kotlin.math.acos((d / (2 * l)).coerceIn(-1f, 1f))
    val e1 = s + Offset(kotlin.math.cos(base + a), kotlin.math.sin(base + a)) * l
    val e2 = s + Offset(kotlin.math.cos(base - a), kotlin.math.sin(base - a)) * l
    return if (prev != null) {
        if ((e1 - prev).getDistanceSquared() <= (e2 - prev).getDistanceSquared()) e1 else e2
    } else if ((e1.x - s.x) * outward >= (e2.x - s.x) * outward) e1 else e2
}

private fun shadowPaint(blur: Float) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.argb(110, 0, 0, 0)
    if (blur > 0.5f) maskFilter = android.graphics.BlurMaskFilter(blur, android.graphics.BlurMaskFilter.Blur.NORMAL)
}

private fun rodShadow(nc: android.graphics.Canvas, a: Offset, b: Offset, r: Float, blur: Float) {
    val p = shadowPaint(blur).apply { strokeWidth = r * 2; strokeCap = android.graphics.Paint.Cap.ROUND; style = android.graphics.Paint.Style.STROKE }
    nc.drawLine(a.x, a.y, b.x, b.y, p)
}

/** Krom henger felulnezetben: keresztiranyu fem-szinatmenet, csillanassal, lekerekitett vegekkel. */
private fun rod(nc: android.graphics.Canvas, a: Offset, b: Offset, r: Float) {
    val v = b - a
    val len = v.getDistance()
    if (len < 0.5f) return
    nc.save()
    nc.translate(a.x, a.y)
    nc.rotate(Math.toDegrees(kotlin.math.atan2(v.y, v.x).toDouble()).toFloat())
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.LinearGradient(
        0f, -r, 0f, r,
        intArrayOf(0xFF2E3331.toInt(), 0xFF8E9693.toInt(), 0xFFFAFCFB.toInt(), 0xFFC3CAC7.toInt(), 0xFF6B7370.toInt(), 0xFF262A29.toInt()),
        floatArrayOf(0f, 0.18f, 0.32f, 0.5f, 0.78f, 1f), android.graphics.Shader.TileMode.CLAMP
    )
    nc.drawRoundRect(0f, -r, len, r, r, r, p)
    // kontur, hogy elvaljon a hattertol
    val o = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE; strokeWidth = r * 0.12f; color = 0x66000000
    }
    nc.drawRoundRect(0f, -r, len, r, r, r, o)
    nc.restore()
}

/** Gomb-izulet (felulrol): balra-fent csillano fem gomb, a talpazatnal sotet peremmel es csavarokkal. */
private fun sphere(nc: android.graphics.Canvas, c: Offset, r: Float, base: Boolean) {
    val sp = shadowPaint(r * 0.5f)
    nc.drawCircle(c.x + r * 0.25f, c.y + r * 0.35f, r * 1.05f, sp)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.RadialGradient(
        c.x - r * 0.35f, c.y - r * 0.4f, r * 1.5f,
        intArrayOf(0xFFFFFFFF.toInt(), 0xFFC9CFCC.toInt(), 0xFF6C7471.toInt(), 0xFF1E2221.toInt()),
        floatArrayOf(0f, 0.25f, 0.65f, 1f), android.graphics.Shader.TileMode.CLAMP
    )
    nc.drawCircle(c.x, c.y, r, p)
    if (base) {
        val ring = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE; strokeWidth = r * 0.16f; color = 0xAA111413.toInt()
        }
        nc.drawCircle(c.x, c.y, r * 0.62f, ring)
        val bolt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A403E.toInt() }
        for (i in 0 until 4) {
            val an = Math.PI / 4 + i * Math.PI / 2
            nc.drawCircle(c.x + (kotlin.math.cos(an) * r * 0.82f).toFloat(), c.y + (kotlin.math.sin(an) * r * 0.82f).toFloat(), r * 0.09f, bolt)
        }
    }
}

/** A fogofej: kis hasab a kar vegen (a pofak tartoja). */
private fun gripperHead(nc: android.graphics.Canvas, end: Offset, dirV: Offset, k: Float, d: androidx.compose.ui.unit.Density) {
    val len = dirV.getDistance(); if (len < 0.5f) return
    val w = with(d) { 4.4.dp.toPx() } * k
    val l = with(d) { 5.dp.toPx() } * k
    nc.save()
    nc.translate(end.x, end.y)
    nc.rotate(Math.toDegrees(kotlin.math.atan2(dirV.y, dirV.x).toDouble()).toFloat())
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.LinearGradient(0f, -w, 0f, w,
        intArrayOf(0xFF3A403E.toInt(), 0xFFE3E8E6.toInt(), 0xFF9AA19E.toInt(), 0xFF2A2F2D.toInt()),
        floatArrayOf(0f, 0.3f, 0.6f, 1f), android.graphics.Shader.TileMode.CLAMP)
    nc.drawRoundRect(-l, -w, l * 0.15f, w, w * 0.35f, w * 0.35f, p)
    val o = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE; strokeWidth = w * 0.1f; color = 0x77000000
    }
    nc.drawRoundRect(-l, -w, l * 0.15f, w, w * 0.35f, w * 0.35f, o)
    // piros jelzo-csik a fejen
    val red = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC2453A.toInt() }
    nc.drawRect(-l * 0.75f, -w * 0.12f, -l * 0.45f, w * 0.12f, red)
    nc.restore()
}

/** Egy pofa: a fejbol elore nyulo, lapos, gumipapucsos ujj (a lemez szelere csippent). */
private fun jaw(nc: android.graphics.Canvas, end: Offset, dirV: Offset, k: Float, d: androidx.compose.ui.unit.Density, shadowLift: Float = 0f) {
    val len = dirV.getDistance(); if (len < 0.5f) return
    val w = with(d) { 2.6.dp.toPx() } * k
    val l = with(d) { 7.dp.toPx() } * k
    nc.save()
    nc.translate(end.x, end.y)
    nc.rotate(Math.toDegrees(kotlin.math.atan2(dirV.y, dirV.x).toDouble()).toFloat())
    if (shadowLift > 0f) {
        val sp = shadowPaint(with(d) { 1.2.dp.toPx() })
        nc.drawRoundRect(0f + shadowLift * w, -w + shadowLift * w * 1.2f, l + shadowLift * w, w + shadowLift * w * 1.2f, w * 0.6f, w * 0.6f, sp)
    }
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.LinearGradient(0f, -w, 0f, w,
        intArrayOf(0xFF4A504E.toInt(), 0xFFF2F5F4.toInt(), 0xFFAEB5B2.toInt(), 0xFF333836.toInt()),
        floatArrayOf(0f, 0.3f, 0.65f, 1f), android.graphics.Shader.TileMode.CLAMP)
    nc.drawRoundRect(0f, -w, l, w, w * 0.6f, w * 0.6f, p)
    // fekete gumipapucs a hegyen
    val rub = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF151716.toInt() }
    nc.drawRoundRect(l * 0.62f, -w * 0.85f, l, w * 0.85f, w * 0.5f, w * 0.5f, rub)
    nc.restore()
}

/** Allo nezet: lemezjatszo + fader egy sorban (B-nel tukrozve), alatta a HI / MID / LO. */
@Composable
private fun PortraitDeckTop(d: Deck, modifier: Modifier) {
    Column(modifier.exPanel().padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val faderW = 30.dp
            val ttW = maxWidth - faderW - 4.dp
            val h = ttW / (852f / 666f)
            Row(Modifier.fillMaxWidth().height(h), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (d.name == 'A') { Turntable(d); FaderColumn(d, faderW) } else { FaderColumn(d, faderW); Turntable(d) }
            }
        }
        Row(Modifier.fillMaxWidth().height(28.dp).pcBox().padding(horizontal = 2.dp, vertical = 1.dp)) {
            val knobs = listOf<Triple<String, Float, (Float) -> Unit>>(
                Triple("HI", d.eqHigh) { v -> d.eqHigh = v },
                Triple("MID", d.eqMid) { v -> d.eqMid = v },
                Triple("LO", d.eqLow) { v -> d.eqLow = v }
            ).let { if (d.name == 'A') it else it.reversed() }
            for ((l, v, f) in knobs) PcKnobCell(l, v, f, Modifier.weight(1f).fillMaxHeight(), inline = true)
        }
    }
}

@Composable
private fun DeckBlock(d: Deck, modifier: Modifier, compact: Boolean) {
    Column(modifier.exPanel().padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // Lemezjatszo + a belso oldalon a csatorna-fader (tukorszimmetrikus: A-nal jobbra, B-nel balra)
        Row(
            (if (compact) Modifier.weight(1f) else Modifier.height(240.dp)).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            if (d.name == 'A') { Turntable(d); FaderColumn(d); DeckEq(d) } else { DeckEq(d); FaderColumn(d); Turntable(d) }
        }
        DeckDisplay(d, compact)
        TransportPanel(d)
        TempoRow(d)
        // fekvoben a deck csak a fuleket tartja; a pad-panel a kozepso oszlopban nyilik (a lemezjatszo nem zsugorodik)
        PadBar(d, showContent = false)
    }
}

@Composable
private fun FaderColumn(d: Deck, width: androidx.compose.ui.unit.Dp = 34.dp) {
    Column(
        Modifier.fillMaxHeight().width(width).pcBox().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PcSlider(
            value = d.fader, onChange = { d.fader = it; DjEngine.applyGains() },
            look = plasmaLook("vol${d.name}"), vertical = true,
            modifier = Modifier.weight(1f)
        )
    }
}

/** A PC-s transport-sor: ▶ / ■ / ⏏ kerek gombok + pozicio-fader plazmaval (B-nel tukrozve). */
@Composable
private fun TransportPanel(d: Deck, compact: Boolean = false) {
    val bs = if (compact) 25.dp else 30.dp
    var seeking by remember { mutableStateOf<Float?>(null) }
    val dur = d.durationMs.coerceAtLeast(1L).toFloat()
    val has = d.track != null
    val buttons: @Composable () -> Unit = {
        // ▶: indit; lejatszas kozben nyomva tartva visszafele szol (◀)
        PcRoundButton(
            if (d.reverse) PcGlyph.Reverse else PcGlyph.Play,
            if (d.playing && !d.reverse) Pc.LedGreen else Pc.GlyphWhite,
            pressed = d.playing && !d.reverse, enabled = has && !d.braking, size = bs,
            onHold = { down -> if (down) DjEngine.playPress(d) else DjEngine.playRelease(d) }
        ) {}
        // ❚❚ / ■: szol -> fekezett szunet (sarga fekezes kozben); all -> a kar vissza (piros, amig visszaer)
        val square = !d.playing && !d.braking
        val canStopArm = has && !d.playing && !d.braking && d.armOn
        PcRoundButton(
            if (square) PcGlyph.Stop else PcGlyph.Pause,
            when {
                d.braking -> Pc.LedYellow
                d.armReturning -> Pc.LedRed
                d.playing || canStopArm -> Pc.GlyphWhite
                else -> Color(0xFF6B7378)
            },
            enabled = has && (d.playing || canStopArm || d.armReturning || d.braking), size = bs
        ) { DjEngine.pauseStopPress(d) }
        // ⏏: akkor vilagit, amikor a tu mar nincs a lemezen
        val ejectReady = has && !d.armOn && !d.armReturning
        PcRoundButton(PcGlyph.Eject, if (ejectReady) Pc.GlyphWhite else Color(0xFF6B7378), enabled = has && !d.armReturning, size = bs) {
            DjEngine.ejectPress(d)
        }
    }
    val slider: @Composable RowScope.() -> Unit = {
        PcSlider(
            value = seeking ?: (d.positionMs / dur),
            onChange = { seeking = it },
            onFinished = {
                seeking?.let { d.player.seekTo((it * d.durationMs).toLong()) }
                seeking = null
            },
            look = plasmaLook("play${d.name}"),
            marks = d.hotCues.filterNotNull().map { it / dur },
            loop = if (d.loopBeats > 0) (d.loopStart / dur) to (d.loopEnd / dur) else null,
            enabled = has,
            modifier = Modifier.weight(1f)
        )
    }
    Row(
        Modifier.fillMaxWidth().pcBox().padding(horizontal = if (compact) 5.dp else 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 7.dp)
    ) {
        if (d.name == 'A') { buttons(); slider() } else { slider(); buttons() }
    }
}

/** KEY nyomogomb + tempo-fader (8%-os hosszu, 4%-os rovid osztas, rez nulla) + szegmenses %. */
@Composable
private fun TempoRow(d: Deck, compact: Boolean = false) {
    val s by Settings.state.collectAsState()
    val key: @Composable () -> Unit = {
        // decken kent kapcsolhato; zold = a hangmagassag marad, piros = a tempoval egyutt valtozik
        PcPushButton("KEY", d.keylock, Modifier.width(if (compact) 34.dp else 40.dp), compact = compact, offRed = true) {
            d.keylock = !d.keylock; d.lastSpeed = -1f; d.applyParams()
        }
    }
    val lcd: @Composable () -> Unit = {
        PcLcd("%+.1f".format(d.tempo), Modifier.width(if (compact) 36.dp else 40.dp).clickable { d.tempo = 0f }, unit = "%", color = Pc.VfdWhite, fontSize = 7.5.sp)
    }
    Row(
        Modifier.fillMaxWidth().pcBox().padding(horizontal = if (compact) 5.dp else 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
    ) {
        if (d.name == 'A') key() else lcd()
        PcSlider(
            value = d.tempo, onChange = { d.tempo = it },
            range = -s.djPitchRange.toFloat()..s.djPitchRange.toFloat(),
            look = plasmaLook("tempo${d.name}", "positive", "negative"), scale = PcScale.Tempo, centered = true,
            onDoubleTap = { d.tempo = 0f },
            modifier = Modifier.weight(1f)
        )
        if (d.name == 'A') lcd() else key()
    }
}

/** SLICER / JUMP / LOOP / CUE-HOT / FX forrasgombsor, alatta a kivalasztott pad-sor. */
@Composable
private fun PadBar(d: Deck, showContent: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            Modifier.fillMaxWidth().pcBox().padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (t in listOf("SLICER", "JUMP", "LOOP", "CUE-HOT", "FX")) {
                PcPushButton(t, d.padTab == t, Modifier.weight(1f), compact = true, offRed = true) { d.padTab = if (d.padTab == t) null else t }
            }
        }
        if (showContent) PadContent(d)
    }
}

/** A nyitott pad-ful tartalma (allo nezetben a deck alatt, fekvoben a kozepso oszlopban). */
@Composable
private fun PadContent(d: Deck) {
    val tab = d.padTab
    var sliceLen by d::padSliceLen
    var fxLen by d::padFxLen
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        when (tab) {
            "JUMP" -> PadRow(listOf("8 ◀", "4 ◀", "▶ 4", "▶ 8")) { i -> DjEngine.jump(d, listOf(-8, -4, 4, 8)[i]) }
            "LOOP" -> PadRow(listOf("1", "2", "4", "8"), active = listOf(1, 2, 4, 8).indexOf(d.loopBeats)) { i ->
                DjEngine.loop(d, listOf(1, 2, 4, 8)[i])
            }
            "CUE-HOT" -> PadRow(
                (0..3).map { "${it + 1}" }, lit = (0..3).map { d.hotCues[it] != null },
                onLong = { i -> DjEngine.clearHotCue(d, i) }
            ) { i -> DjEngine.hotCue(d, i) }
            "SLICER" -> {
                // 8 szelet nyomva tartva; a szamlalo LED mutatja, hol jar a lejatszas
                val cur = if (d.playing) DjEngine.slicerCurrentSlot(d) else -1
                LengthRow(listOf(1f to "1", 2f to "2", 3f to "3", 4f to "4"), sliceLen) { sliceLen = it }
                HoldGrid((1..8).map { "$it" }, 4, active = { i -> d.slicerSlot == i || (d.slicerSlot < 0 && cur == i) }) { i, down ->
                    if (down) DjEngine.slicerDown(d, i, sliceLen) else DjEngine.slicerUp(d, i)
                }
            }
            "FX" -> {
                LengthRow(listOf(0.25f to "1/4", 0.5f to "1/2", 1f to "1", 2f to "2", 4f to "4"), fxLen) {
                    fxLen = it
                    // a futo effekt azonnal az uj hosszal megy tovabb
                    if (d.fxActive != 0) DjEngine.fxOn(d, d.fxActive, it)
                }
                // DEPTH (PC: CUT FX melyseg)
                Row(Modifier.fillMaxWidth().pcBox().padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("DEPTH", color = Pc.Label, fontSize = 7.sp, fontFamily = PcMono, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    PcSlider(
                        value = d.fxDepth, onChange = { v -> d.fxDepth = v; d.proc.fxDepth = v },
                        look = plasmaLook("tempo${d.name}"), modifier = Modifier.weight(1f).height(22.dp)
                    )
                    Text("${(d.fxDepth * 100).toInt()}%", color = Ex.Text, fontSize = 8.sp, fontFamily = PcMono,
                        modifier = Modifier.width(30.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                val fx = DeckProcessor.FX_LIST
                // koppintasra be / ki (mint a PC-n): masik gombra atvalt, ugyanarra kikapcsol
                HoldGrid(fx.map { it.second }, 4, active = { i -> d.fxActive == fx[i].first }) { i, down ->
                    if (down) DjEngine.fxToggle(d, fx[i].first, fxLen)
                }
            }
        }
    }
}

/** Fekvo nezet: egy deck pad-panelje a kozepso oszlopban (fejlec nelkul; bezaras a deck fulevel). */
@Composable
private fun CenterPadPanel(d: Deck, modifier: Modifier) {
    Column(modifier.pcBox().padding(5.dp).verticalScroll(rememberScrollState())) { PadContent(d) }
}

/** Hossz-valaszto sor (utemben). */
@Composable
private fun LengthRow(options: List<Pair<Float, String>>, value: Float, onSelect: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().pcBox().padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("HOSSZ"), color = Pc.Label, fontSize = 7.sp, fontFamily = PcMono, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        for ((v, l) in options) PcPushButton(l, v == value, Modifier.weight(1f), compact = true) { onSelect(v) }
    }
}

/** Nyomva tartando padok racsban (FX, SLICER). */
@Composable
private fun HoldGrid(labels: List<String>, perRow: Int, active: (Int) -> Boolean, onHold: (Int, Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().pcBox().padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        labels.indices.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (i in row) PcPushButton(labels[i], active(i), Modifier.weight(1f), compact = true, onHold = { down -> onHold(i, down) }) {}
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun PadRow(
    labels: List<String>, active: Int = -1, lit: List<Boolean> = emptyList(),
    onLong: (Int) -> Unit = {}, onTap: (Int) -> Unit
) {
    Row(Modifier.fillMaxWidth().pcBox().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        labels.forEachIndexed { i, l ->
            val on = i == active || lit.getOrElse(i) { false }
            PcPushButton(l, on, Modifier.weight(1f), ledColor = if (lit.isNotEmpty()) Pc.LedYellow else Pc.LedGreen,
                onLong = { onLong(i) }) { onTap(i) }
        }
    }
}

// ---------------------------------------------------------------- kozep: EQ, crossfader

/** A deck sajat EQ-oszlopa a fader mellett: HI / MID / LO egymas alatt, a hely szerint meretezve. */
@Composable
private fun DeckEq(d: Deck) {
    Column(Modifier.fillMaxHeight().width(48.dp).pcBox().padding(vertical = 4.dp)) {
        PcKnobCell("HI", d.eqHigh, { d.eqHigh = it }, Modifier.weight(1f).fillMaxWidth())
        PcKnobCell("MID", d.eqMid, { d.eqMid = it }, Modifier.weight(1f).fillMaxWidth())
        PcKnobCell("LO", d.eqLow, { d.eqLow = it }, Modifier.weight(1f).fillMaxWidth())
    }
}

/** EQ-panel a PC mintajara: HI MID LO | LO MID HI (tukorszimmetrikus). */
@Composable
private fun EqPanel() {
    val a = DjEngine.a; val b = DjEngine.b
    Row(
        Modifier.fillMaxWidth().pcBox().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        PcKnob("HI", a.eqHigh, { a.eqHigh = it })
        PcKnob("MID", a.eqMid, { a.eqMid = it })
        PcKnob("LO", a.eqLow, { a.eqLow = it })
        Box(Modifier.width(1.dp).height(44.dp).background(Color(0xFF4A5054)))
        PcKnob("LO", b.eqLow, { b.eqLow = it })
        PcKnob("MID", b.eqMid, { b.eqMid = it })
        PcKnob("HI", b.eqHigh, { b.eqHigh = it })
    }
}

@Composable
private fun CrossfaderPanel() {
    Row(
        Modifier.fillMaxWidth().pcBox().padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // A / B: kezi atvezetes erre az oldalra (a LED az atvezetes celjat, illetve a szolo oldalt mutatja)
        PcPushButton("A", DjEngine.manualTarget === DjEngine.a || (DjEngine.manualTarget == null && DjEngine.crossfader <= 0.02f && DjEngine.a.playing),
            Modifier.width(30.dp), compact = true, led = false) { DjEngine.manualTransition(DjEngine.a) }
        PcSlider(
            value = DjEngine.crossfader, onChange = { DjEngine.setCrossfaderManual(it) },
            look = plasmaLook("cross", "right", "left"), scale = PcScale.Center, centered = true,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        PcPushButton("B", DjEngine.manualTarget === DjEngine.b || (DjEngine.manualTarget == null && DjEngine.crossfader >= 0.98f && DjEngine.b.playing),
            Modifier.width(30.dp), compact = true, led = false) { DjEngine.manualTransition(DjEngine.b) }
    }
}

/** A lemez sugara az 1419 px szeles alapkepen, mint a PC-n (71,05%): teljesen takarja az aranytanyert. */
private const val RECORD_R = 504f
/** Kar szogei a PC szerint: kulso barazda 12,5°, belso 38,5°. */
private const val ARM_OUTER = 12.5f
private const val ARM_INNER = 38.5f

/** A PC-s V2 lemezjatszo: alap + forgo eXpert-lemez + studiofeny + a kar. */
@Composable
private fun Turntable(d: Deck) {
    val s by Settings.state.collectAsState()
    // a lemez szoge a deckben el, igy a beallitasokbol visszaterve sem ugrik nullara
    var angle by remember { mutableFloatStateOf(d.uiAngle) }
    DisposableEffect(d) { onDispose { d.uiAngle = angle } }
    var handOn by remember { mutableStateOf(false) }
    // a lemez forgasa: lejatszaskor a tempoval; szkreccs utan a lemez valodi (fizikai) sebessegevel;
    // amig a kez rajta van, a kez forgatja (lasd lent)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { t ->
                if (last != 0L && !handOn) {
                    val rate = when {
                        d.player.scratchEngineOn -> d.player.scratchRateNow
                        d.playing -> d.speed * (if (d.backspin) -4f else d.spinFactor)
                        else -> 0f
                    }
                    if (rate != 0f) angle = (angle + (t - last) / 1e9f * 200f * rate + 360f) % 360f
                }
                d.uiAngle = angle
                last = t
            }
        }
    }
    val progress = if (d.durationMs > 0) (d.positionMs.toFloat() / d.durationMs).coerceIn(0f, 1f) else 0f
    // A PC-s V2 kar: a tu a kulso barazdatol a belsoig egyenletesen halad a lejatszassal
    // (50%-nal a kar is a hasznos ut feleben jar). A szogek a lemez itteni meretehez
    // vannak atszamolva, a forgaspont a PC-s 84,2% / 24,5%.
    val target = if (d.track != null && d.armOn && d.durationMs > 0) ARM_OUTER + progress * (ARM_INNER - ARM_OUTER) else 0f
    // a kar ott jelenik meg, ahol a lejatszas szerint allnia kell (nincs ujabb tuletetel-animacio,
    // ha a kepernyo csak ujra felepul, pl. a beallitasokbol visszaterve)
    val armAnim = remember { androidx.compose.animation.core.Animatable(target) }
    LaunchedEffect(target) {
        val diff = target - armAnim.value
        when {
            target == 0f && armAnim.value > 0.5f ->
                armAnim.animateTo(0f, tween(1900, easing = androidx.compose.animation.core.CubicBezierEasing(.38f, .05f, .22f, 1f)))
            diff > 3f -> armAnim.animateTo(target, tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            else -> armAnim.animateTo(target, tween(70, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    val arm = armAnim.value
    val light = LIGHTS.firstOrNull { it.first == s.djLight }
    val lightA = light?.let { androidx.compose.ui.graphics.ImageBitmap.imageResource(it.third.first) }
    val lightB = light?.let { androidx.compose.ui.graphics.ImageBitmap.imageResource(it.third.second) }

    BoxWithConstraints(
        Modifier
            .fillMaxHeight()
            .aspectRatio(852f / 666f, matchHeightConstraintsFirst = true)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, Ex.GoldSolid.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
    ) {
        val boxW = maxWidth
        val boxH = maxHeight
        // enyhe nagyitas: a kep vilagos szele a vagason kivul marad
        // a B lemezjatszo tukrozve (a kar befele, a fader fele); a lemez maga nem tukrozott
        val mirror = d.name == 'B'
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = 1.035f; scaleY = 1.035f }) {
            Image(painterResource(R.drawable.tt_base), null,
                Modifier.fillMaxSize().graphicsLayer { scaleX = if (mirror) -1f else 1f }, contentScale = ContentScale.FillBounds)
            run {
                // a lemez helye (ures tanyernal is), hogy a repulo lemez tudja, hova erkezik / honnan indul
                val w = boxW
                val size = w * (2 * RECORD_R / 1419f)
                val cx = if (mirror) w - w * (574f / 1419f) else w * (574f / 1419f)
                val cy = boxH * (543f / 1109f)
                Box(Modifier.offset(cx - size / 2, cy - size / 2).size(size).onGloballyPositioned {
                    hu.ompolytecso.android.dj.VinylAnchors.decks[d.name] = it.boundsInRoot()
                })
            }
            if (d.track != null && d.arrive == null) {
                val w = boxW
                val size = w * (2 * RECORD_R / 1419f)
                val cx = if (mirror) w - w * (574f / 1419f) else w * (574f / 1419f)
                val cy = boxH * (543f / 1109f)
                Box(
                    Modifier.offset(cx - size / 2, cy - size / 2).size(size)
                        // szkreccs: a barazdas reszen megfogva a lemez a kezet koveti (PC: isGrooveRadius 0,39..0,97)
                        .pointerInput(d) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val r0 = this.size.width / 2f
                                val c = Offset(r0, r0)
                                fun ang(p: Offset) = kotlin.math.atan2(p.y - c.y, p.x - c.x).toDouble()
                                val nr = (down.position - c).getDistance() / r0
                                if (nr < 0.39f || nr > 0.97f) return@awaitEachGesture
                                down.consume()
                                handOn = true
                                d.player.scratchStart()
                                var lastA = ang(down.position)
                                var lastT = down.uptimeMillis
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val a = ang(ch.position)
                                    var da = (a - lastA) % (2 * Math.PI)
                                    if (da > Math.PI) da -= 2 * Math.PI
                                    if (da < -Math.PI) da += 2 * Math.PI
                                    val dt = ((ch.uptimeMillis - lastT).coerceAtLeast(1L)) / 1000.0
                                    angle = ((angle + Math.toDegrees(da).toFloat()) % 360f + 360f) % 360f
                                    // egy fordulat 1,8 mp hanganyag (33 1/3 ford/perc)
                                    d.player.hand(da / (2 * Math.PI) * 1.8, dt)
                                    lastA = a; lastT = ch.uptimeMillis
                                    ch.consume()
                                }
                                handOn = false
                                d.player.scratchEnd()
                            }
                        }
                ) {
                    Image(
                        painterResource(RECORDS[d.record.coerceIn(0, RECORDS.size - 1)]), null,
                        Modifier.fillMaxSize().rotate(angle)
                    )
                    if (lightA != null && lightB != null) {
                        // a feny all, a lemez forog alatta
                        Canvas(Modifier.fillMaxSize()) {
                            val dst = androidx.compose.ui.unit.IntSize(size.toPx().toInt(), size.toPx().toInt())
                            drawImage(lightA, dstSize = dst, blendMode = androidx.compose.ui.graphics.BlendMode.Screen)
                            val inset = (dst.width * 0.015f).toInt()
                            drawImage(
                                lightB, dstOffset = androidx.compose.ui.unit.IntOffset(inset, inset),
                                dstSize = androidx.compose.ui.unit.IntSize(dst.width - 2 * inset, dst.height - 2 * inset),
                                blendMode = androidx.compose.ui.graphics.BlendMode.Softlight
                            )
                        }
                    }
                }
            }
            Box(Modifier.fillMaxSize().graphicsLayer { scaleX = if (mirror) -1f else 1f }) {
                Image(
                    painterResource(R.drawable.tt_arm), null,
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = arm
                            transformOrigin = TransformOrigin(0.842f, 0.245f)
                        },
                    contentScale = ContentScale.FillBounds
                )
            }
        }
        Text(
            d.name.toString(), color = Color.White.copy(alpha = 0.42f), fontWeight = FontWeight.SemiBold, fontSize = 10.sp,
            fontFamily = Inter, modifier = Modifier.align(if (d.name == 'B') Alignment.BottomStart else Alignment.BottomEnd)
                .padding(start = 7.dp, end = 7.dp, bottom = 4.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeckDisplay(d: Deck, compact: Boolean) {
    // A PC-s pontmatrixos kijelzo (drawDeckDisplay): egyetlen pontracs, 2 x 9 pontsor + 1 elvalaszto.
    // Felul a cim (ha nem fer ki: 1,4 mp all, atfut, all, visszafut), alul balra az allapot / BPM |
    // hangnem | Camelot, jobbra az ido. Ures decken nincs ido, az allapotsor kapja a helyet.
    val t = d.track
    val other = if (d.name == 'A') DjEngine.b else DjEngine.a
    val title = if (t == null) tr("Üres deck") else listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" - ")
    val k = d.keyNow
    val ok = other.keyNow
    val harmony = k != null && ok != null && other.track != null && camelotCompatible(k, ok)
    data class Seg(val text: String, val color: Color)
    val status: List<Seg> = when {
        t == null -> listOf(Seg(tr("Tegyél fel egy Bakelitet"), DotDim))
        else -> {
            val bpm = d.bpmNow
            val list = mutableListOf(Seg(if (bpm != null && bpm > 0) "BPM %.1f".format(java.util.Locale.US, bpm) else "BPM —", DotGreen))
            if (k != null) {
                // Telefonon csak a Camelot-kod fer el a BPM es az ido mellett
                list += Seg(DotFont.SEPARATOR, DotOn); list += Seg(TrackAnalyzer.CAMELOT[k], if (harmony) DotYellow else DotBlue)
            }
            list
        }
    }
    val sep = "${DotFont.THIN_SPACE}/${DotFont.THIN_SPACE}"
    val time = if (t != null) "${fmt(d.positionMs)}$sep${fmt(d.durationMs)}" else ""
    // a leghosszabb idoszoveg (a pozicio legfeljebb a hossz): ehhez meretezunk, igy nem ugral
    val timeMax = if (t != null) "${fmt(d.durationMs)}$sep${fmt(d.durationMs)}" else ""

    val titleCols = remember(title) { DotFont.columns(title) }
    val statusCols = remember(status) { status.map { DotFont.columns(it.text) } }
    val timeCols = remember(time) { DotFont.columns(time) }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(0f to Color(0xFF060A0C), 0.55f to Color(0xFF03070A), 1f to Color(0xFF05090B)))
            .border(1.dp, Color(0x1A8CC8DC), RoundedCornerShape(10.dp))
    ) {
        val innerW = maxWidth - 24.dp
        val statusLen = statusCols.sumOf { it.size }
        // A pontosztast az also sor szabja meg: BPM | Camelot es az ido egyszerre kiferjen.
        val need = if (t != null) statusLen + 6 + DotFont.columns(timeMax).size else statusLen
        val pitchDp = (innerW / need.coerceAtLeast(1)).coerceIn(1.0.dp, if (compact) 2.2.dp else 2.6.dp)
        val columns = (innerW / pitchDp).toInt().coerceAtLeast(10)
        val timeStart = if (timeCols.isNotEmpty()) (columns - timeCols.size).coerceAtLeast(0) else columns
        val statusWidth = if (timeCols.isNotEmpty()) (timeStart - 6).coerceAtLeast(0) else columns
        val moving = titleCols.size > columns || statusLen > statusWidth
        var now by remember { mutableLongStateOf(0L) }
        LaunchedEffect(moving) {
            if (!moving) return@LaunchedEffect
            while (true) withFrameMillis { now = it }
        }
        val rows = DotFont.ROWS * 2 + 1
        Canvas(
            Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .width(pitchDp * columns)
                .height(pitchDp * rows)
        ) {
            val pitch = pitchDp.toPx()
            val r = maxOf(0.7f, pitch * 0.38f)
            fun shift(len: Int, avail: Int): Int {
                val over = len - avail
                if (over <= 0) return 0
                val travel = over / 16f * 1000f
                val cycle = travel * 2 + 1400f * 2
                val n = (now % cycle.toLong()).toFloat()
                return when {
                    n < 1400f -> 0
                    n < 1400f + travel -> Math.round(over * (n - 1400f) / travel)
                    n < 2800f + travel -> over
                    else -> Math.round(over * (1 - (n - 2800f - travel) / travel))
                }
            }
            val lit = HashMap<Color, ArrayList<Offset>>()
            fun line(cols: IntArray, row: Int, start: Int, width: Int, sh: Int, colorAt: (Int) -> Color) {
                for (o in 0 until width) {
                    val sc = start + o
                    if (sc < 0 || sc >= columns) continue
                    val src = o + sh
                    if (src < 0 || src >= cols.size) continue
                    val byte = cols[src]
                    if (byte == 0) continue
                    val list = lit.getOrPut(colorAt(src)) { ArrayList() }
                    for (y in 0 until DotFont.ROWS) if ((byte shr y) and 1 == 1)
                        list.add(Offset(sc * pitch + pitch / 2, (row + y) * pitch + pitch / 2))
                }
            }
            // oltott foszforracs
            val off = ArrayList<Offset>(columns * rows)
            for (c in 0 until columns) for (y in 0 until rows) off.add(Offset(c * pitch + pitch / 2, y * pitch + pitch / 2))
            drawPoints(off, androidx.compose.ui.graphics.PointMode.Points, Color(0x1A7EC4DE), strokeWidth = r * 2, cap = StrokeCap.Round)
            // cim
            line(titleCols, 0, 0, columns, shift(titleCols.size, columns)) { if (t == null) DotOn else DotOn }
            // allapotsor szakaszonkent szinezve
            val flat = statusCols.fold(IntArray(0)) { acc, c -> acc + c }
            val bounds = statusCols.runningFold(0) { acc, c -> acc + c.size }
            line(flat, DotFont.ROWS + 1, 0, statusWidth, shift(flat.size, statusWidth)) { src ->
                val i = bounds.indexOfLast { it <= src }.coerceIn(0, status.size - 1)
                status[i].color
            }
            if (timeCols.isNotEmpty()) line(timeCols, DotFont.ROWS + 1, timeStart, timeCols.size, 0) { DotOn }
            for ((color, pts) in lit) {
                drawPoints(pts, androidx.compose.ui.graphics.PointMode.Points, color.copy(alpha = 0.22f), strokeWidth = r * 4.2f, cap = StrokeCap.Round)
                drawPoints(pts, androidx.compose.ui.graphics.PointMode.Points, color.copy(alpha = 0.45f), strokeWidth = r * 2.8f, cap = StrokeCap.Round)
                drawPoints(pts, androidx.compose.ui.graphics.PointMode.Points, color, strokeWidth = r * 2, cap = StrokeCap.Round)
            }
        }
        // fluoreszcens sorcsikozas es felso uvegcsillanas
        Canvas(Modifier.matchParentSize()) {
            val step = 3.dp.toPx()
            var y = 0f
            while (y < size.height) { drawRect(Color.Black.copy(alpha = 0.1f), Offset(0f, y), Size(size.width, 1.dp.toPx())); y += step }
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Transparent), endY = size.height * 0.5f))
        }
    }
}

private val DotOn = Color(0xFFEEF6FF)
private val DotDim = Color(0xFF6F8F9C)
private val DotGreen = Color(0xFF44FF9C)
private val DotBlue = Color(0xFF5FB8FF)
private val DotYellow = Color(0xFFFFE24A)

/** Harmonikus-e a ket hangnem a Camelot-kereken (azonos, ±1 azonos betuvel, vagy parhuzamos). */
private fun camelotCompatible(a: Int, b: Int): Boolean {
    val ca = TrackAnalyzer.CAMELOT[a]; val cb = TrackAnalyzer.CAMELOT[b]
    val na = ca.dropLast(1).toIntOrNull() ?: return false
    val nb = cb.dropLast(1).toIntOrNull() ?: return false
    val la = ca.last(); val lb = cb.last()
    if (na == nb) return true
    val diff = ((na - nb) % 12 + 12) % 12
    return la == lb && (diff == 1 || diff == 11)
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

// ---------------------------------------------------------------- sor

@Composable
private fun QueueBlock(modifier: Modifier, lazy: Boolean) {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri> ->
        uris.forEach { u -> DjEngine.addLocal(u, displayName(ctx, u)) }
    }
    Column(modifier.fillMaxWidth().pcBox().padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("SOR"), color = Pc.Label, fontSize = 9.sp, fontFamily = PcMono, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            PcPushButton(tr("+ TELEFONRÓL"), false, Modifier.width(84.dp), compact = true) { picker.launch("audio/*") }
        }
        if (lazy) {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.weight(1f, fill = true),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) { items(DjEngine.queue.toList(), key = { it.id }) { t -> QueueItem(t) } }
        } else {
            DjEngine.queue.toList().forEach { t -> QueueItem(t) }
        }
        // a panel alja: darabszam, keveres es a sor torlese (feher ikonok)
        // a panel alja: keveres | darabszam + lemezelnyelo res | a sor torlese (feher ikonok)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Shuffle, tr("Keverés"), tint = Color.White, modifier = Modifier.size(28.dp).clip(CircleShape).clickable { DjEngine.shuffle() }.padding(5.dp))
            Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("{0} SZÁM A SORBAN", DjEngine.queue.size), color = Ex.Muted, fontSize = 7.sp, fontFamily = PcMono, letterSpacing = 1.sp)
                if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    Spacer(Modifier.height(3.dp))
                    VinylSlot()
                }
            }
            var askClear by remember { mutableStateOf(false) }
            Icon(Icons.Filled.Delete, tr("Sor törlése"), tint = Color.White, modifier = Modifier.size(28.dp).clip(CircleShape)
                .clickable { if (DjEngine.queue.isNotEmpty()) askClear = true }.padding(5.dp))
            if (askClear) androidx.compose.material3.AlertDialog(
                onDismissRequest = { askClear = false },
                title = { Text(tr("Lejátszási lista törlése"), fontWeight = FontWeight.Bold) },
                text = { Text(tr("Biztosan törlöd a lejátszási listát? ({0} szám)", DjEngine.queue.size)) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { DjEngine.clearQueue(); askClear = false }) {
                        Text(tr("Igen"), color = Color(0xFFFF7A6B), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { askClear = false }) { Text(tr("Mégsem"), color = Ex.Text) }
                },
                containerColor = Color(0xFF1A1E1C), titleContentColor = Ex.Text, textContentColor = Ex.Muted
            )
        }
    }
}

/** Egy szam a sorban, a pult elemeinek mereteben: borito, cim, adatok, A / B / X egy sorban. */
@Composable
private fun QueueItem(t: DjTrack) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF151A18), Color(0xFF0B0F0D))))
            .border(BorderStroke(1.dp, Ex.Gold.copy(alpha = 0.55f)), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp)
                    .onGloballyPositioned { hu.ompolytecso.android.dj.VinylAnchors.covers[t.id] = it.boundsInRoot() }
                    .clip(RoundedCornerShape(5.dp)).background(Color(0xFF2A302E)),
                contentAlignment = Alignment.Center
            ) {
                val th = t.thumbnail
                if (th != null) AsyncImage(th, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Text("♫", color = Ex.GoldSolid, fontSize = 14.sp)
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                // elso sor: a cim a teljes szelessegben
                Text(t.title, color = Ex.Text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // masodik sor: adatok, mellettuk A / B / X
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val a = t.analysis
                    val info = when (t.state) {
                        DjState.PREPARING -> "${t.stage} ${(t.progress * 100).toInt()}%"
                        DjState.ERROR -> tr("Hiba: {0}", t.error)
                        DjState.READY -> if (a != null) "BPM %.1f · %s · %s".format(a.bpm, a.camelot, fmt(a.durationMs)) else tr("Kész")
                    }
                    Text(
                        listOf(t.artist, info).filter { it.isNotBlank() }.joinToString(" · "),
                        color = if (t.state == DjState.ERROR) Color(0xFFFF796F) else Ex.Muted, fontSize = 8.sp,
                        fontFamily = PcMono, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(4.dp))
                    val ready = t.state == DjState.READY
                    PcPushButton("A", false, Modifier.width(26.dp), enabled = ready && !DjEngine.a.playing, compact = true, led = false) {
                        if (ready && !DjEngine.a.playing) DjEngine.loadTo(DjEngine.a, t)
                    }
                    Spacer(Modifier.width(3.dp))
                    PcPushButton("B", false, Modifier.width(26.dp), enabled = ready && !DjEngine.b.playing, compact = true, led = false) {
                        if (ready && !DjEngine.b.playing) DjEngine.loadTo(DjEngine.b, t)
                    }
                    Spacer(Modifier.width(3.dp))
                    PcPushButton("✕", false, Modifier.width(26.dp), compact = true, led = false) { DjEngine.remove(t) }
                }
            }
        }
        if (t.state == DjState.PREPARING) {
            LinearProgressIndicator(
                progress = { t.progress }, color = Ex.Green, trackColor = Color(0xFF2E3432),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(2.dp)
            )
        }
    }
}

private fun displayName(ctx: android.content.Context, uri: Uri): String =
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()?.substringBeforeLast('.') ?: tr("Zene")

// ---------------------------------------------------------------- mixer beallitasok

@Composable
private fun CacheSettings(limitMb: Int) {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var used by remember { mutableLongStateOf(-1L) }
    var stamp by remember { mutableStateOf(0) }
    LaunchedEffect(limitMb, stamp) {
        used = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            hu.ompolytecso.android.dj.DjCache.trim(ctx)
            hu.ompolytecso.android.dj.DjCache.sizeBytes(ctx)
        }
    }
    fun mb(b: Long) = if (b < 0) "…" else "%.0f MB".format(b / 1048576.0)
    Option(
        tr("DJ-gyorsítótár mérete"),
        tr("A „+ DJ” gombbal letöltött hangsávok helye. Ha betelik, a legrégebben használt számok törlődnek; a deckeken és a sorban lévők nem. Most foglalt: {0}", mb(used)),
        listOf(250 to "250 MB", 500 to "500 MB", 1024 to "1 GB", 2048 to "2 GB"), limitMb,
        trailing = {
            Chip(tr("Gyorsítótár ürítése"), false) {
                scope.launch {
                    val freed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { hu.ompolytecso.android.dj.DjCache.clear(ctx) }
                    android.widget.Toast.makeText(ctx, tr("Felszabadult: {0}", mb(freed)), android.widget.Toast.LENGTH_SHORT).show()
                    stamp++
                }
            }
        }
    ) { v -> Settings.update { it.copy(djCacheMb = v) } }
}

@Composable
private fun ColumnScope.MixerSettings(onClose: () -> Unit) {
    val s by Settings.state.collectAsState()
    PanelHeader(tr("Expert Jam – BEÁLLÍTÁSOK"), onClose)
    Spacer(Modifier.height(10.dp))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // ---- Keveres es atvezetes
        Option("Automix", tr("A sorból a számok maguktól követik egymást, átvezetéssel."),
            listOf(true to tr("Be"), false to tr("Ki")), s.djAutomix) { v -> Settings.update { it.copy(djAutomix = v) } }
        Option(tr("A következő szám felrakása"), null,
            listOf(true to tr("Automatikusan"), false to tr("Kézzel")), s.djAutoLoad) { v -> Settings.update { it.copy(djAutoLoad = v) } }
        Option(tr("Átvezetés hossza"), null,
            listOf(5 to tr("5 mp"), 10 to tr("10 mp"), 15 to tr("15 mp"), 20 to tr("20 mp")), s.djTransitionSec) { v -> Settings.update { it.copy(djTransitionSec = v) } }
        Option(tr("Átvezetés után a kimenő lemez"), null,
            listOf(0 to tr("Lekerül"), 1 to tr("Megáll"), 2 to tr("Pöröghet tovább")), s.djAfterTransition) { v -> Settings.update { it.copy(djAfterTransition = v) } }
        Option(tr("Kézi átmenet után a kimenő deck"), tr("A crossfader A / B gombjával indított átvezetés végén."),
            listOf(0 to tr("Lekerül"), 1 to tr("Megáll"), 2 to tr("Pörög")), s.djManualEnd) { v -> Settings.update { it.copy(djManualEnd = v) } }
        // ---- Tempo es hangnem
        Option(tr("BPM-illesztés (BPM gomb)"), tr("Átvezetés előtt a bejövő szám tempója a kimenőhöz igazodik. Ez minden automatikus tempóállítás főkapcsolója."),
            listOf(true to tr("Be"), false to tr("Ki")), s.djBpmSync) { v -> Settings.update { it.copy(djBpmSync = v) } }
        Option(tr("Tempótartomány (pitch)"), null,
            listOf(6 to "±6%", 8 to "±8%", 10 to "±10%", 16 to "±16%"), s.djPitchRange) { v -> Settings.update { it.copy(djPitchRange = v) } }
        Option(tr("BPM-igazítás után a tempó"), tr("Az átvezetés után a szám fokozatosan visszakúszik a saját tempójára."),
            listOf(0 to tr("Marad"), 2 to tr("2 ütem"), 4 to tr("4 ütem"), 8 to tr("8 ütem"), 16 to tr("16 ütem")), s.djTempoReturnBeats) { v -> Settings.update { it.copy(djTempoReturnBeats = v) } }
        Option(tr("Keylock (KEY gomb)"), tr("Tempóváltásnál a hangmagasság nem változik."),
            listOf(true to tr("Be"), false to tr("Ki")), s.djKeylock) { v -> Settings.update { it.copy(djKeylock = v) } }
        Option("KEY SYNC", tr("A bejövő szám hangnemét legfeljebb ±2 félhanggal a kimenőhöz illeszti (Camelot szerint)."),
            listOf(true to tr("Be"), false to tr("Ki")), s.djKeySync) { v -> Settings.update { it.copy(djKeySync = v) } }
        // ---- Hang
        Option(tr("Auto Gain (hangerő-kiegyenlítés)"), tr("Minden szám ugyanolyan hangosan szól. A PC-s alapérték -9 LUFS."),
            listOf(0 to tr("Ki"), -14 to "-14 LUFS", -11 to "-11 LUFS", -9 to "-9 LUFS"), s.djAutoGain) { v -> Settings.update { it.copy(djAutoGain = v) } }
        // ---- Lemezjatszo
        Option(tr("Szkreccs karakter"), tr("Feszes: nehéz tányér, azonnal megáll és pontosan áll vissza. Ringó: szíjhajtás, lágy felfutás, hosszú kifutás. Fürge: könnyű tányér, szinte azonnali reakció."),
            listOf("feszes" to tr("Feszes"), "ringo" to tr("Ringó"), "furge" to tr("Fürge")), s.djScratchMode) { v -> Settings.update { it.copy(djScratchMode = v) } }
        VinylPicker(s.djVinyl) { v -> Settings.update { it.copy(djVinyl = v) } }
        Option(tr("Bakelit stúdiófény"), tr("Álló fény a forgó lemezen, a PC-s eXpert miXer fényei."),
            LIGHTS.map { it.first to tr(it.second) }, s.djLight) { v -> Settings.update { it.copy(djLight = v) } }
        // ---- Megjelenes
        PlasmaSettingsSection()
        // ---- Rendszer
        Option(tr("Expert Jam képernyő ébren tartása"), tr("A zene lezárt képernyővel is szól; ez csak azt dönti el, hogy a mixer látható maradjon-e."),
            listOf(1 to tr("Lejátszás közben"), 2 to tr("Mindig"), 0 to tr("Soha")), s.djKeepScreen) { v -> Settings.update { it.copy(djKeepScreen = v) } }
        CacheSettings(s.djCacheMb)
        Spacer(Modifier.height(8.dp))
    }
}

@Suppress("unused") private val unusedPi = PI


/** Bakelit-valaszto: veletlen, vagy egy adott lemez (lapozhato elonezettel). */
@Composable
private fun VinylPicker(value: Int, onChange: (Int) -> Unit) {
    var idx by remember { mutableStateOf(if (value >= 0) value else 0) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC112419))
            .border(1.dp, OmpolyColors.Line, RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(tr("Bakelit (Normal gyűjtemény)"), color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Chip(tr("Véletlen"), value < 0) { onChange(-1) }
            Chip(tr("Kiválasztott"), value >= 0) { onChange(idx) }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PillButton("‹") { idx = (idx - 1 + RECORDS.size) % RECORDS.size; if (value >= 0) onChange(idx) }
            Spacer(Modifier.width(10.dp))
            Image(painterResource(RECORDS[idx]), null, Modifier.size(120.dp))
            Spacer(Modifier.width(10.dp))
            PillButton("›") { idx = (idx + 1) % RECORDS.size; if (value >= 0) onChange(idx) }
        }
        Text("${tr(RECORD_NAMES[idx])} · ${idx + 1} / ${RECORDS.size}", color = OmpolyColors.Muted, fontSize = 11.sp)
    }
}

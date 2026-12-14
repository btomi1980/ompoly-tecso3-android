package hu.ompolytecso.android.ui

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

/** A PC-s keretes "doboz" (sotet, vekony arany szegely), pl. MASTER, lejatszas, EQ. */
private fun Modifier.pcBox() = this
    .clip(RoundedCornerShape(10.dp))
    .background(Brush.verticalGradient(listOf(Color(0xFF151A18), Color(0xFF0B0F0D))))
    .border(1.dp, Ex.Gold, RoundedCornerShape(10.dp))

@Composable
fun MixerScreen(onClose: () -> Unit) {
    var showSettings by remember { mutableStateOf(false) }
    BackHandler { if (showSettings) showSettings = false else onClose() }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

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
                Column(Modifier.fillMaxSize().exPanel().padding(12.dp)) { MixerSettings { showSettings = false } }
            } else if (landscape) {
                // Fekvo: egy kepernyo, tukorszimmetrikus: A | kozep | B
                Row(Modifier.fillMaxSize().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeckBlock(DjEngine.a, Modifier.weight(1f).fillMaxHeight(), compact = true)
                    Column(Modifier.weight(0.9f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        EqPanel()
                        CrossfaderPanel()
                        QueueBlock(Modifier.weight(1f), lazy = true)
                    }
                    DeckBlock(DjEngine.b, Modifier.weight(1f).fillMaxHeight(), compact = true)
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeckBlock(DjEngine.a, Modifier.fillMaxWidth(), compact = false)
                    EqPanel()
                    CrossfaderPanel()
                    DeckBlock(DjEngine.b, Modifier.fillMaxWidth(), compact = false)
                    QueueBlock(Modifier, lazy = false)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun MixerTopBar(onClose: () -> Unit, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack, "Vissza", tint = Ex.Text,
            modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onClose).padding(6.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Ex.Orange, fontSize = 13.sp)) { append("e") }
                withStyle(SpanStyle(color = Ex.GoldSolid, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)) { append("X") }
                withStyle(SpanStyle(color = Ex.Orange, fontSize = 13.sp)) { append("pert mi") }
                withStyle(SpanStyle(color = Ex.GoldSolid, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)) { append("X") }
                withStyle(SpanStyle(color = Ex.Orange, fontSize = 13.sp)) { append("er") }
            },
            fontFamily = Inter, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.weight(1f))
        // MASTER, a PC-s doboz mintajara: felirat, zold plazma-csuszka, kek LCD-szazalek
        Row(
            Modifier.pcBox().padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MASTER", color = Ex.GoldSolid.copy(alpha = 0.85f), fontSize = 8.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
            PlasmaSlider(
                value = DjEngine.master, onChange = { DjEngine.master = it; DjEngine.applyGains() },
                color = Ex.Green, modifier = Modifier.width(120.dp).padding(horizontal = 6.dp)
            )
            Lcd("${(DjEngine.master * 100).toInt()}%", Modifier.width(40.dp))
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Filled.Tune, "Mixer beállításai", tint = Ex.GoldSolid,
            modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onSettings).padding(6.dp)
        )
    }
}

/** Kek, LCD-szeru ertekkijelzo (MASTER %, tempo %). */
@Composable
private fun Lcd(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(20.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF050A0E))
            .border(1.dp, Color(0xFF1E2A33), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(text, color = Ex.Blue, fontFamily = Mono, fontSize = 10.sp, maxLines = 1, softWrap = false)
    }
}

// ---------------------------------------------------------------- plazma-csuszka

/**
 * A PC-s plazma-csuszka: sullyesztett sav osztasokkal, a kitoltes izzo, enyhen hullamzo
 * plazmavonal, a sapka fem, arany kozepcsikkal. Opcionalisan hot cue-jelek es hurok-sav.
 */
@Composable
private fun PlasmaSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    color: Color = Ex.Green,
    centered: Boolean = false,
    marks: List<Float> = emptyList(),
    loop: Pair<Float, Float>? = null,
    enabled: Boolean = true,
    onFinished: () -> Unit = {}
) {
    val cur by androidx.compose.runtime.rememberUpdatedState(value)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    val finished by androidx.compose.runtime.rememberUpdatedState(onFinished)
    val en by androidx.compose.runtime.rememberUpdatedState(enabled)
    val phase by androidx.compose.animation.core.rememberInfiniteTransition(label = "plasma").animateFloat(
        0f, (2 * PI).toFloat(),
        androidx.compose.animation.core.infiniteRepeatable(tween(1400, easing = androidx.compose.animation.core.LinearEasing)),
        label = "plasmaPhase"
    )
    fun toValue(x: Float, w: Float) = range.start + (x / w).coerceIn(0f, 1f) * (range.endInclusive - range.start)
    Canvas(
        modifier
            .height(24.dp)
            .pointerInput(range) {
                detectTapGestures(onTap = { o -> if (en) { change(toValue(o.x, size.width.toFloat())); finished() } })
            }
            .pointerInput(range) {
                detectHorizontalDragGestures(
                    onDragEnd = { if (en) finished() },
                    onHorizontalDrag = { ch, _ -> if (en) change(toValue(ch.position.x, size.width.toFloat())) }
                )
            }
    ) {
        val w = size.width
        val y = size.height / 2
        val tw = 10.dp.toPx()
        if (w < tw * 2) return@Canvas
        // sullyesztett sav
        val tr = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
        drawRoundRect(Color(0xFF05080A), Offset(0f, y - 3.dp.toPx()), androidx.compose.ui.geometry.Size(w, 6.dp.toPx()), tr)
        drawRoundRect(Color(0xFF263030), Offset(0f, y - 3.dp.toPx()), androidx.compose.ui.geometry.Size(w, 6.dp.toPx()), tr,
            style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
        // osztasok
        for (i in 1..9) {
            val x = w * i / 10f
            drawLine(Color(0xFF3A4442), Offset(x, y + 5.dp.toPx()), Offset(x, y + 8.dp.toPx()), 1f)
        }
        if (centered) drawLine(Color(0xFF8A938F), Offset(w / 2, y - 8.dp.toPx()), Offset(w / 2, y + 8.dp.toPx()), 1.2f)
        // hurok-sav
        loop?.let { (a, b) ->
            drawRect(Ex.Green.copy(alpha = 0.22f), Offset(w * a, y - 5.dp.toPx()), androidx.compose.ui.geometry.Size(w * (b - a), 10.dp.toPx()))
        }
        val frac = ((cur - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
        val x = (w * frac).coerceIn(tw / 2, w - tw / 2)
        // plazma (izzo, hullamzo vonal a kitoltott reszen)
        val from = if (centered) w / 2 else 0f
        val x0 = minOf(from, x); val x1 = maxOf(from, x)
        if (enabled && x1 - x0 > 2f) {
            val path = androidx.compose.ui.graphics.Path()
            var px = x0
            path.moveTo(px, y)
            while (px < x1) {
                px = minOf(px + 3f, x1)
                val amp = 1.4f * density
                val dy = (sin(px * 0.11f + phase) * 0.6f + sin(px * 0.037f - phase * 1.7f) * 0.4f) * amp
                path.lineTo(px, y + dy)
            }
            for ((wd, al) in listOf(7.dp.toPx() to 0.10f, 4.dp.toPx() to 0.22f, 2.dp.toPx() to 0.55f)) {
                drawPath(path, color.copy(alpha = al), style = androidx.compose.ui.graphics.drawscope.Stroke(wd, cap = StrokeCap.Round))
            }
            drawPath(path, androidx.compose.ui.graphics.lerp(color, Color.White, 0.55f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx(), cap = StrokeCap.Round))
        }
        // hot cue-jelek
        for (m in marks) {
            val mx = w * m.coerceIn(0f, 1f)
            drawLine(Ex.Orange, Offset(mx, y - 9.dp.toPx()), Offset(mx, y + 3.dp.toPx()), 2.dp.toPx())
            drawCircle(Ex.Orange, 2.5.dp.toPx(), Offset(mx, y - 9.dp.toPx()))
        }
        // fem sapka arany kozepcsikkal
        val th = 20.dp.toPx()
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFFE9ECEA), Color(0xFF8E9692), Color(0xFFCDD2CF)), startY = y - th / 2, endY = y + th / 2),
            Offset(x - tw / 2, y - th / 2), androidx.compose.ui.geometry.Size(tw, th), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
        )
        drawRect(Color(0xFFE6C76A), Offset(x - 1.dp.toPx(), y - th / 2 + 3.dp.toPx()), androidx.compose.ui.geometry.Size(2.dp.toPx(), th - 6.dp.toPx()))
    }
}

/** Fuggoleges csatorna-fader ugyanabban a plazma-stilusban (fent = hangos). */
@Composable
private fun VFader(value: Float, onChange: (Float) -> Unit, modifier: Modifier) {
    val cur by androidx.compose.runtime.rememberUpdatedState(value)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    val phase by androidx.compose.animation.core.rememberInfiniteTransition(label = "vplasma").animateFloat(
        0f, (2 * PI).toFloat(),
        androidx.compose.animation.core.infiniteRepeatable(tween(1400, easing = androidx.compose.animation.core.LinearEasing)),
        label = "vphase"
    )
    Canvas(
        modifier
            .pointerInput(Unit) { detectTapGestures { o -> change(1f - (o.y / size.height).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectVerticalDragGestures { ch, _ -> change(1f - (ch.position.y / size.height).coerceIn(0f, 1f)) } }
    ) {
        val h = size.height
        val cx = size.width / 2
        val th = 10.dp.toPx()
        if (h < th * 2) return@Canvas
        val tr = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
        drawRoundRect(Color(0xFF05080A), Offset(cx - 3.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(6.dp.toPx(), h), tr)
        drawRoundRect(Color(0xFF263030), Offset(cx - 3.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(6.dp.toPx(), h), tr,
            style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
        for (i in 1..9) {
            val yy = h * i / 10f
            drawLine(Color(0xFF3A4442), Offset(cx + 5.dp.toPx(), yy), Offset(cx + 8.dp.toPx(), yy), 1f)
        }
        val y = (h * (1f - cur.coerceIn(0f, 1f))).coerceIn(th / 2, h - th / 2)
        if (h - y > 2f) {
            val path = androidx.compose.ui.graphics.Path()
            var py = h
            path.moveTo(cx, py)
            while (py > y) {
                py = maxOf(py - 3f, y)
                path.lineTo(cx + (sin(py * 0.11f + phase) * 0.6f + sin(py * 0.037f - phase * 1.7f) * 0.4f) * 1.4f * density, py)
            }
            for ((wd, al) in listOf(7.dp.toPx() to 0.10f, 4.dp.toPx() to 0.22f, 2.dp.toPx() to 0.55f)) {
                drawPath(path, Ex.Green.copy(alpha = al), style = androidx.compose.ui.graphics.drawscope.Stroke(wd, cap = StrokeCap.Round))
            }
            drawPath(path, androidx.compose.ui.graphics.lerp(Ex.Green, Color.White, 0.55f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx(), cap = StrokeCap.Round))
        }
        val tw = size.width.coerceAtMost(26.dp.toPx())
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(0xFFE9ECEA), Color(0xFF8E9692), Color(0xFFCDD2CF)), startX = cx - tw / 2, endX = cx + tw / 2),
            Offset(cx - tw / 2, y - th / 2), androidx.compose.ui.geometry.Size(tw, th), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
        )
        drawRect(Color(0xFFE6C76A), Offset(cx - tw / 2 + 3.dp.toPx(), y - 1.dp.toPx()), androidx.compose.ui.geometry.Size(tw - 6.dp.toPx(), 2.dp.toPx()))
    }
}

// ---------------------------------------------------------------- deck

@Composable
private fun DeckBlock(d: Deck, modifier: Modifier, compact: Boolean) {
    Column(modifier.exPanel().padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Lemezjatszo + a belso oldalon a csatorna-fader (tukorszimmetrikus: A-nal jobbra, B-nel balra)
        Row(
            (if (compact) Modifier.weight(1f) else Modifier.height(240.dp)).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            if (d.name == 'A') { Turntable(d); FaderColumn(d) } else { FaderColumn(d); Turntable(d) }
        }
        DeckDisplay(d, compact)
        TransportPanel(d)
        TempoRow(d)
        PadBar(d, compact)
    }
}

@Composable
private fun FaderColumn(d: Deck) {
    Column(
        Modifier.fillMaxHeight().width(30.dp).pcBox().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VFader(d.fader, { d.fader = it; DjEngine.applyGains() }, Modifier.weight(1f).width(26.dp))
        Spacer(Modifier.height(3.dp))
        Text("VOL", color = Ex.GoldSolid.copy(alpha = 0.8f), fontSize = 7.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
    }
}

/** PC-s kerek gomb (sotet, vilagos ikonnal). */
@Composable
private fun PcButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, tint: Color = Color(0xFFCFD5D2), onClick: () -> Unit) {
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF3A403E), Color(0xFF15191A))))
            .border(1.dp, Color(0xFF454D4A), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(15.dp)) }
}

/** Lejatszas / stop / kiadas + beletekeres (cian plazma, hot cue-jelek, hurok-sav). */
@Composable
private fun TransportPanel(d: Deck) {
    var seeking by remember { mutableStateOf<Float?>(null) }
    val dur = d.durationMs.coerceAtLeast(1L).toFloat()
    Row(
        Modifier.fillMaxWidth().pcBox().padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        PcButton(if (d.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Lejátszás / szünet",
            if (d.playing) Ex.Green else Color(0xFFCFD5D2)) { if (d.playing) DjEngine.pause(d) else DjEngine.play(d) }
        PcButton(Icons.Filled.Stop, "Stop") { DjEngine.stop(d) }
        PcButton(Icons.Filled.Eject, "Lemez levétele") { DjEngine.eject(d) }
        PlasmaSlider(
            value = seeking ?: (d.positionMs / dur),
            onChange = { seeking = it },
            onFinished = {
                seeking?.let { d.player.seekTo((it * d.durationMs).toLong()) }
                seeking = null
            },
            color = Color(0xFF4FE3F0),
            marks = d.hotCues.filterNotNull().map { it / dur },
            loop = if (d.loopBeats > 0) (d.loopStart / dur) to (d.loopEnd / dur) else null,
            enabled = d.track != null,
            modifier = Modifier.weight(1f)
        )
    }
}

/** KEY (keylock) + tempo plazma-csuszka + LCD %, a fulsor gombjainak magassagaban. */
@Composable
private fun TempoRow(d: Deck) {
    val s by Settings.state.collectAsState()
    Row(
        Modifier.fillMaxWidth().pcBox().padding(horizontal = 6.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        SmallToggle("KEY", s.djKeylock) { v -> Settings.update { it.copy(djKeylock = v) } }
        PlasmaSlider(
            value = d.tempo, onChange = { d.tempo = it },
            range = -s.djPitchRange.toFloat()..s.djPitchRange.toFloat(),
            color = Ex.Blue, centered = true, modifier = Modifier.weight(1f)
        )
        Lcd("%+.1f%%".format(d.tempo), Modifier.width(46.dp).clickable { d.tempo = 0f })
    }
}

/** Kis, fulsor-meretu kapcsolo LED-del. */
@Composable
private fun SmallToggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .height(20.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2C3230), Color(0xFF181C1B))))
            .border(1.dp, if (on) Ex.Green.copy(alpha = 0.5f) else Color(0xFF353B39), RoundedCornerShape(5.dp))
            .clickable { onChange(!on) }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(4.dp).clip(CircleShape).background(if (on) Ex.Green else Color(0xFF3A403E)))
        Spacer(Modifier.width(3.dp))
        Text(label, color = Ex.Text, fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Inter, maxLines = 1, softWrap = false)
    }
}

/** SLICER / JUMP / LOOP / CUE-HOT / FX fulsor, alatta a kivalasztott pad-sor. */
@Composable
private fun PadBar(d: Deck, compact: Boolean) {
    var tab by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().pcBox().padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (t in listOf("SLICER", "JUMP", "LOOP", "CUE-HOT", "FX")) {
                val enabled = t == "JUMP" || t == "LOOP" || t == "CUE-HOT"
                val on = tab == t
                Row(
                    Modifier
                        .weight(1f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF2C3230), Color(0xFF181C1B))))
                        .border(1.dp, if (on) Ex.Green.copy(alpha = 0.5f) else Color(0xFF353B39), RoundedCornerShape(5.dp))
                        .clickable {
                            if (enabled) tab = if (on) null else t
                            else android.widget.Toast.makeText(ctx, "$t: hamarosan", android.widget.Toast.LENGTH_SHORT).show()
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(Modifier.size(4.dp).clip(CircleShape).background(if (on) Ex.Green else Color(0xFF3A403E)))
                    Spacer(Modifier.width(2.dp))
                    Text(t, color = if (enabled) Ex.Text else Ex.Muted, fontSize = 7.sp, fontFamily = Inter,
                        fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                }
            }
        }
        when (tab) {
            "JUMP" -> PadRow(listOf("−8", "−4", "+4", "+8")) { i -> DjEngine.jump(d, listOf(-8, -4, 4, 8)[i]) }
            "LOOP" -> PadRow(listOf("1", "2", "4", "8"), active = listOf(1, 2, 4, 8).indexOf(d.loopBeats)) { i ->
                DjEngine.loop(d, listOf(1, 2, 4, 8)[i])
            }
            "CUE-HOT" -> PadRow(
                (0..3).map { "${it + 1}" }, lit = (0..3).map { d.hotCues[it] != null },
                onLong = { i -> DjEngine.clearHotCue(d, i) }
            ) { i -> DjEngine.hotCue(d, i) }
        }
    }
}

@Composable
private fun PadRow(
    labels: List<String>, active: Int = -1, lit: List<Boolean> = emptyList(),
    onLong: (Int) -> Unit = {}, onTap: (Int) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i, l ->
            val on = i == active || lit.getOrElse(i) { false }
            Box(
                Modifier
                    .weight(1f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (on) Ex.Green.copy(alpha = 0.22f) else Color(0xFF15191A))
                    .border(1.dp, if (on) Ex.Green else Color(0xFF353B39), RoundedCornerShape(5.dp))
                    .pointerInput(i) { detectTapGestures(onTap = { onTap(i) }, onLongPress = { onLong(i) }) },
                contentAlignment = Alignment.Center
            ) { Text(l, color = Ex.Text, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Mono) }
        }
    }
}

// ---------------------------------------------------------------- kozep: EQ, crossfader

/** EQ-panel a PC mintajara: HI MID LO | LO MID HI (tukorszimmetrikus). */
@Composable
private fun EqPanel() {
    val a = DjEngine.a; val b = DjEngine.b
    Row(
        Modifier.fillMaxWidth().pcBox().padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        PcKnob("HI", a.eqHigh) { a.eqHigh = it }
        PcKnob("MID", a.eqMid) { a.eqMid = it }
        PcKnob("LO", a.eqLow) { a.eqLow = it }
        Box(Modifier.width(1.dp).height(40.dp).background(Color(0xFF3A403E)))
        PcKnob("LO", b.eqLow) { b.eqLow = it }
        PcKnob("MID", b.eqMid) { b.eqMid = it }
        PcKnob("HI", b.eqHigh) { b.eqHigh = it }
    }
}

/**
 * Forgatogomb a PC-s EQ-gombok mintajara: sotet, recezett fem, feher mutato, alul "−" es "+".
 * Fel-le huzassal allithato (-24..+6 dB), dupla koppintasra kozepre all.
 */
@Composable
private fun PcKnob(label: String, value: Float, onChange: (Float) -> Unit) {
    val cur by androidx.compose.runtime.rememberUpdatedState(value)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(34.dp)
                .pointerInput(Unit) { detectVerticalDragGestures { _, dy -> change((cur - dy / 6f).coerceIn(-24f, 6f)) } }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { change(0f) }) }
        ) {
            val r = size.minDimension / 2 * 0.78f
            val c = Offset(size.width / 2, size.height / 2 - 2.dp.toPx())
            // arnyek es recezes
            drawCircle(Color(0x66000000), r * 1.08f, c + Offset(0f, 1.5.dp.toPx()))
            for (i in 0 until 24) {
                val a = 2 * PI * i / 24
                drawLine(Color(0xFF0B0D0C), c + Offset((r * cos(a)).toFloat(), (r * sin(a)).toFloat()),
                    c + Offset((r * 0.9f * cos(a)).toFloat(), (r * 0.9f * sin(a)).toFloat()), 1.2f)
            }
            drawCircle(Brush.radialGradient(listOf(Color(0xFF4A504E), Color(0xFF1A1E1D), Color(0xFF0E1110)), c, r), r * 0.9f, c)
            drawCircle(Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color.Transparent), startY = c.y - r, endY = c.y), r * 0.86f, c)
            // mutato: -24..+6 dB -> -135..+135 fok (0 dB fent kozepen ~ +45 fok jobbra... a skala aranyosan)
            val frac = (cur + 24f) / 30f
            val ang = Math.toRadians((-225 + 270 * frac).toDouble())
            drawLine(Color.White, c + Offset((r * 0.25f * cos(ang)).toFloat(), (r * 0.25f * sin(ang)).toFloat()),
                c + Offset((r * 0.82f * cos(ang)).toFloat(), (r * 0.82f * sin(ang)).toFloat()), 2.dp.toPx(), cap = StrokeCap.Round)
            // − es + jelek alul
            val yy = c.y + r + 3.dp.toPx()
            drawLine(Ex.Muted, Offset(c.x - r - 2.dp.toPx(), yy), Offset(c.x - r + 2.dp.toPx(), yy), 1.2f)
            drawLine(Ex.Muted, Offset(c.x + r - 2.dp.toPx(), yy), Offset(c.x + r + 2.dp.toPx(), yy), 1.2f)
            drawLine(Ex.Muted, Offset(c.x + r, yy - 2.dp.toPx()), Offset(c.x + r, yy + 2.dp.toPx()), 1.2f)
        }
        Text(label, color = Ex.Text.copy(alpha = 0.8f), fontSize = 8.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CrossfaderPanel() {
    Row(
        Modifier.fillMaxWidth().pcBox().padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("A", color = Ex.GoldSolid, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, fontFamily = Mono)
        PlasmaSlider(
            value = DjEngine.crossfader, onChange = { DjEngine.setCrossfaderManual(it) },
            color = Color(0xFFE6C76A), centered = true,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        Text("B", color = Ex.GoldSolid, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, fontFamily = Mono)
    }
}

/** A PC-s V2 lemezjatszo: alap + forgo eXpert-lemez + studiofeny + a kar. */
@Composable
private fun Turntable(d: Deck) {
    val s by Settings.state.collectAsState()
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(d.playing) {
        var last = 0L
        while (d.playing) {
            withFrameNanos { t ->
                if (last != 0L) angle = (angle + (t - last) / 1e9f * 200f * d.speed) % 360f
                last = t
            }
        }
    }
    val progress = if (d.durationMs > 0) (d.positionMs.toFloat() / d.durationMs).coerceIn(0f, 1f) else 0f
    // A kar gyorsan raereszkedik (a zene a leereszkedes utan indul), utana a lejatszassal halad
    val armBase by animateFloatAsState(if (d.armOn) 20f else 0f, tween(340), label = "arm")
    val arm = armBase + (if (d.armOn) 12f * progress else 0f)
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
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = 1.035f; scaleY = 1.035f }) {
            Image(painterResource(R.drawable.tt_base), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            if (d.track != null) {
                val w = boxW
                val size = w * (2 * 440f / 1419f)
                val cx = w * (574f / 1419f)
                val cy = boxH * (543f / 1109f)
                Box(Modifier.offset(cx - size / 2, cy - size / 2).size(size)) {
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
            Image(
                painterResource(R.drawable.tt_arm), null,
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = arm
                        transformOrigin = TransformOrigin(1135f / 1419f, 284f / 1109f)
                    },
                contentScale = ContentScale.FillBounds
            )
        }
        Text(
            d.name.toString(), color = Color.White.copy(alpha = 0.42f), fontWeight = FontWeight.SemiBold, fontSize = 10.sp,
            fontFamily = Inter, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 7.dp, bottom = 4.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeckDisplay(d: Deck, compact: Boolean) {
    val big = if (compact) 13.sp else 15.sp
    val small = if (compact) 11.sp else 13.sp
    val t = d.track
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Ex.Display)
            .border(1.dp, Color(0xFF1E2B24), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (t == null) {
            Text("Üres deck", color = Ex.Muted, fontFamily = Mono, fontSize = big, maxLines = 1)
            Text("Tegyél fel egy lemezt a sorból", color = Ex.Muted, fontFamily = Mono, fontSize = 10.sp, maxLines = 1)
            return
        }
        Text(
            listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" – "),
            color = Ex.Text, fontFamily = Mono, fontSize = big, maxLines = 1,
            modifier = Modifier.basicMarquee()
        )
        val bpm = d.bpmNow?.let { "%.1f".format(it) } ?: "–"
        val k = d.keyNow
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Ex.Green)) { append("BPM $bpm") }
                withStyle(SpanStyle(color = Ex.Text)) { append(" | ") }
                withStyle(SpanStyle(color = Ex.Blue)) { append(if (k != null) TrackAnalyzer.KEY_NAMES[k] else "–") }
                withStyle(SpanStyle(color = Ex.Text)) { append(" | ") }
                withStyle(SpanStyle(color = Ex.Blue)) { append(if (k != null) TrackAnalyzer.CAMELOT[k] else "–") }
                withStyle(SpanStyle(color = Ex.Text)) { append("  ${fmt(d.positionMs)} / ${fmt(d.durationMs)}") }
            },
            fontFamily = Mono, fontSize = small, maxLines = 1, modifier = Modifier.basicMarquee()
        )
    }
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
    Column(modifier.fillMaxWidth().exPanel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SOR", color = Ex.GoldSolid, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            PillButton("+ Zene a telefonról", Ex.Green) { picker.launch("audio/*") }
        }
        if (DjEngine.queue.isEmpty()) {
            Text(
                "A sor üres. Tegyél bele számot a keresési találatok „+ DJ” gombjával, a Letöltések / Zene fülről, vagy a telefonról.",
                color = Ex.Muted, fontSize = 12.sp, lineHeight = 17.sp
            )
        }
        if (lazy) {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.weight(1f, fill = true),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) { items(DjEngine.queue.toList(), key = { it.id }) { t -> QueueItem(t) } }
        } else {
            DjEngine.queue.toList().forEach { t -> QueueItem(t) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${DjEngine.queue.size} SZÁM A SORBAN", color = Ex.Muted, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Filled.Shuffle, "Keverés", tint = Ex.Text, modifier = Modifier.size(32.dp).clip(CircleShape).clickable { DjEngine.shuffle() }.padding(6.dp))
            Icon(Icons.Filled.Delete, "Sor törlése", tint = Ex.Text, modifier = Modifier.size(32.dp).clip(CircleShape).clickable { DjEngine.clearQueue() }.padding(6.dp))
        }
    }
}

@Composable
private fun QueueItem(t: DjTrack) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF111614))
            .border(BorderStroke(1.dp, Ex.Gold), RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF2A302E)), contentAlignment = Alignment.Center) {
                if (t.thumbnail != null) AsyncImage(t.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Text("♫", color = Ex.GoldSolid, fontSize = 18.sp)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, color = Ex.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val a = t.analysis
                val info = when (t.state) {
                    DjState.PREPARING -> "${t.stage} ${(t.progress * 100).toInt()}%"
                    DjState.ERROR -> "Hiba: ${t.error}"
                    DjState.READY -> if (a != null) "BPM %.1f · %s · %s · %s".format(a.bpm, a.keyName, a.camelot, fmt(a.durationMs)) else "Kész"
                }
                Text(
                    listOf(t.artist, info).filter { it.isNotBlank() }.joinToString(" · "),
                    color = if (t.state == DjState.ERROR) Color(0xFFFF796F) else Ex.Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (t.state == DjState.PREPARING) {
            LinearProgressIndicator(
                progress = { t.progress }, color = Ex.Green, trackColor = Color(0xFF2E3432),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val ready = t.state == DjState.READY
            QBtn("A", ready && !DjEngine.a.playing, Modifier.weight(1f)) { DjEngine.loadTo(DjEngine.a, t) }
            QBtn("B", ready && !DjEngine.b.playing, Modifier.weight(1f)) { DjEngine.loadTo(DjEngine.b, t) }
            QBtn("✕", true, Modifier.weight(1f)) { DjEngine.remove(t) }
        }
    }
}

@Composable
private fun QBtn(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, if (enabled) Ex.Gold else Color(0xFF2E3432), RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) Ex.Text else Ex.Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

private fun displayName(ctx: android.content.Context, uri: Uri): String =
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()?.substringBeforeLast('.') ?: "Zene"

// ---------------------------------------------------------------- mixer beallitasok

@Composable
private fun ColumnScope.MixerSettings(onClose: () -> Unit) {
    val s by Settings.state.collectAsState()
    PanelHeader("eXpert miXer – BEÁLLÍTÁSOK", onClose)
    Spacer(Modifier.height(10.dp))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VinylPicker(s.djVinyl) { v -> Settings.update { it.copy(djVinyl = v) } }
        Option("Bakelit stúdiófény", "Álló fény a forgó lemezen, a PC-s eXpert miXer fényei.",
            listOf("" to "Nincs") + LIGHTS.map { it.first to it.second }, s.djLight) { v -> Settings.update { it.copy(djLight = v) } }
        Option("Automix", "A sorból a számok maguktól követik egymást, átvezetéssel.",
            listOf(true to "Be", false to "Ki"), s.djAutomix) { v -> Settings.update { it.copy(djAutomix = v) } }
        Option("Átvezetés hossza", null,
            listOf(5 to "5 mp", 10 to "10 mp", 15 to "15 mp", 20 to "20 mp"), s.djTransitionSec) { v -> Settings.update { it.copy(djTransitionSec = v) } }
        Option("BPM-illesztés (BPM gomb)", "Átvezetés előtt a bejövő szám tempója a kimenőhöz igazodik. Ez minden automatikus tempóállítás főkapcsolója.",
            listOf(true to "Be", false to "Ki"), s.djBpmSync) { v -> Settings.update { it.copy(djBpmSync = v) } }
        Option("Tempótartomány (pitch)", null,
            listOf(6 to "±6%", 8 to "±8%", 10 to "±10%", 16 to "±16%"), s.djPitchRange) { v -> Settings.update { it.copy(djPitchRange = v) } }
        Option("BPM-igazítás után a tempó", "Az átvezetés után a szám fokozatosan visszakúszik a saját tempójára.",
            listOf(0 to "Marad", 8 to "8 ütem", 16 to "16 ütem", 32 to "32 ütem"), s.djTempoReturnBeats) { v -> Settings.update { it.copy(djTempoReturnBeats = v) } }
        Option("KEY SYNC", "A bejövő szám hangnemét legfeljebb ±2 félhanggal a kimenőhöz illeszti (Camelot szerint).",
            listOf(true to "Be", false to "Ki"), s.djKeySync) { v -> Settings.update { it.copy(djKeySync = v) } }
        Option("Keylock (KEY gomb)", "Tempóváltásnál a hangmagasság nem változik.",
            listOf(true to "Be", false to "Ki"), s.djKeylock) { v -> Settings.update { it.copy(djKeylock = v) } }
        Option("Auto Gain (hangerő-kiegyenlítés)", "Minden szám ugyanolyan hangosan szól. A PC-s alapérték -9 LUFS.",
            listOf(0 to "Ki", -14 to "-14 LUFS", -11 to "-11 LUFS", -9 to "-9 LUFS"), s.djAutoGain) { v -> Settings.update { it.copy(djAutoGain = v) } }
        Option("Átvezetés után a kimenő lemez", null,
            listOf(true to "Lekerül", false to "Megáll"), s.djAfterTransitionEject) { v -> Settings.update { it.copy(djAfterTransitionEject = v) } }
        Option("A következő szám felrakása", null,
            listOf(true to "Automatikusan", false to "Kézzel"), s.djAutoLoad) { v -> Settings.update { it.copy(djAutoLoad = v) } }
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
        Text("Bakelit (Normal gyűjtemény)", color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Chip("Véletlen", value < 0) { onChange(-1) }
            Chip("Kiválasztott", value >= 0) { onChange(idx) }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PillButton("‹") { idx = (idx - 1 + RECORDS.size) % RECORDS.size; if (value >= 0) onChange(idx) }
            Spacer(Modifier.width(10.dp))
            Image(painterResource(RECORDS[idx]), null, Modifier.size(120.dp))
            Spacer(Modifier.width(10.dp))
            PillButton("›") { idx = (idx + 1) % RECORDS.size; if (value >= 0) onChange(idx) }
        }
        Text("${RECORD_NAMES[idx]} · ${idx + 1} / ${RECORDS.size}", color = OmpolyColors.Muted, fontSize = 11.sp)
    }
}

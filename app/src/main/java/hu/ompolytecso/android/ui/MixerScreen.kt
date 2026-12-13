package hu.ompolytecso.android.ui

import android.content.res.Configuration
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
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
    .clip(RoundedCornerShape(14.dp))
    .background(Brush.verticalGradient(listOf(Ex.PanelHi, Ex.Panel)))
    .border(1.dp, Ex.Gold, RoundedCornerShape(14.dp))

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
                // Fekvo: minden egy kepernyon; a lemezjatszo a magassaghoz igazodik, csak a sor gorget
                Row(Modifier.fillMaxSize().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeckBlock(DjEngine.a, Modifier.weight(1f).fillMaxHeight(), compact = true)
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        CenterBlock()
                        Spacer(Modifier.height(6.dp))
                        QueueBlock(Modifier.weight(1f), lazy = true)
                    }
                    DeckBlock(DjEngine.b, Modifier.weight(1f).fillMaxHeight(), compact = true)
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    DeckBlock(DjEngine.a, Modifier.fillMaxWidth(), compact = false)
                    Spacer(Modifier.height(8.dp))
                    CenterBlock()
                    Spacer(Modifier.height(8.dp))
                    DeckBlock(DjEngine.b, Modifier.fillMaxWidth(), compact = false)
                    Spacer(Modifier.height(8.dp))
                    QueueBlock(Modifier, lazy = false)
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun MixerTopBar(onClose: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack, "Vissza", tint = Ex.Text,
            modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onClose).padding(6.dp)
        )
        Spacer(Modifier.width(6.dp))
        // "eXpert miXer" logo, a PC-s fejlec mintajara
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
        Text("MASTER", color = Ex.Muted, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        ExSlider(
            value = DjEngine.master, onChange = { DjEngine.master = it },
            accent = Ex.Green, modifier = Modifier.width(110.dp).padding(horizontal = 6.dp)
        )
        Text("${(DjEngine.master * 100).toInt()}%", color = Ex.Blue, fontSize = 11.sp, fontFamily = Mono, modifier = Modifier.width(36.dp))
        Icon(
            Icons.Filled.Tune, "Mixer beállításai", tint = Ex.GoldSolid,
            modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onSettings).padding(6.dp)
        )
    }
}

@Composable
private fun sliderColors(c: Color) = SliderDefaults.colors(
    thumbColor = Color(0xFFDADFDC), activeTrackColor = c, inactiveTrackColor = Color(0xFF2E3432)
)

/**
 * Karcsu csuszka a PC-s pult stilusaban: 4 dp-es sav, fem fader-sapka.
 * Koppintasra is ugrik; centered = kozeprol (0) induló kitoltes (tempo).
 */
@Composable
private fun ExSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    accent: Color = Ex.Green,
    centered: Boolean = false,
    wideThumb: Boolean = false,
    onFinished: () -> Unit = {}
) {
    val cur by androidx.compose.runtime.rememberUpdatedState(value)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    val finished by androidx.compose.runtime.rememberUpdatedState(onFinished)
    fun toValue(x: Float, w: Float) = range.start + (x / w).coerceIn(0f, 1f) * (range.endInclusive - range.start)
    Canvas(
        modifier
            .height(28.dp)
            .pointerInput(range) {
                detectTapGestures(onTap = { o -> change(toValue(o.x, size.width.toFloat())); finished() })
            }
            .pointerInput(range) {
                detectHorizontalDragGestures(
                    onDragEnd = { finished() },
                    onHorizontalDrag = { ch, _ -> change(toValue(ch.position.x, size.width.toFloat())) }
                )
            }
    ) {
        val frac = ((cur - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
        val y = size.height / 2
        val tw = if (wideThumb) 26.dp.toPx() else 12.dp.toPx()
        val usable = size.width
        if (usable < tw + 2f) return@Canvas   // meg nincs vegleges merete
        val x = (usable * frac).coerceIn(tw / 2, usable - tw / 2)
        // sav
        drawRoundRect(Color(0xFF2E3432), Offset(0f, y - 2.dp.toPx()), androidx.compose.ui.geometry.Size(usable, 4.dp.toPx()),
            androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
        if (accent != Color.Transparent) {
            val from = if (centered) usable / 2 else 0f
            drawRect(accent, Offset(minOf(from, x), y - 2.dp.toPx()), androidx.compose.ui.geometry.Size(kotlin.math.abs(x - from), 4.dp.toPx()))
        }
        if (centered) drawLine(Color(0xFF6A716D), Offset(usable / 2, y - 7.dp.toPx()), Offset(usable / 2, y + 7.dp.toPx()), 1.5f)
        // fem fader-sapka
        val th = 22.dp.toPx()
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFFF2F4F3), Color(0xFF9EA6A2), Color(0xFFDCE0DE)), startY = y - th / 2, endY = y + th / 2),
            Offset(x - tw / 2, y - th / 2), androidx.compose.ui.geometry.Size(tw, th),
            androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
        )
        drawLine(Color(0xFF2A2F2D), Offset(x, y - th / 2 + 3.dp.toPx()), Offset(x, y + th / 2 - 3.dp.toPx()), 2f)
    }
}

// ---------------------------------------------------------------- deck

@Composable
private fun DeckBlock(d: Deck, modifier: Modifier, compact: Boolean) {
    Column(modifier.exPanel().padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Fo elem: a lemezjatszo; kozvetlenul mellette (a kulso oldalon) HI/MID/LO es a FADER
        Row(
            (if (compact) Modifier.weight(1f) else Modifier.height(250.dp)).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, if (d.name == 'A') Alignment.End else Alignment.Start)
        ) {
            if (d.name == 'A') {
                ChannelColumn(d)
                Turntable(d)
            } else {
                Turntable(d)
                ChannelColumn(d)
            }
        }
        DeckDisplay(d, compact)
        Transport(d, compact)
        TempoRow(d, compact)
        PadBar(d, compact)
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
            d.name.toString(), color = Color(0xFF1B1408), fontWeight = FontWeight.ExtraBold, fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .clip(RoundedCornerShape(bottomEnd = 6.dp))
                .background(Ex.GoldSolid)
                .padding(horizontal = 6.dp, vertical = 1.dp)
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

@Composable
private fun RoundBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, tint: Color, size: androidx.compose.ui.unit.Dp = 38.dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF3A403E), Color(0xFF1C201F))))
            .border(1.dp, Color(0xFF4A524F), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun Transport(d: Deck, compact: Boolean) {
    var seeking by remember { mutableStateOf<Float?>(null) }
    val bs = if (compact) 30.dp else 38.dp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RoundBtn(Icons.Filled.PlayArrow, "Lejátszás", Ex.Green, bs) { DjEngine.play(d) }
        RoundBtn(Icons.Filled.Pause, "Szünet", Ex.Text, bs) { DjEngine.pause(d) }
        RoundBtn(Icons.Filled.Eject, "Lemez levétele", Ex.Text, bs) { DjEngine.eject(d) }
        val prog = if (d.durationMs > 0) d.positionMs.toFloat() / d.durationMs else 0f
        ExSlider(
            value = seeking ?: prog,
            onChange = { if (d.track != null) seeking = it },
            onFinished = {
                seeking?.let { d.player.seekTo((it * d.durationMs).toLong()) }
                seeking = null
            },
            accent = Color(0xFFE6D26A),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TempoRow(d: Deck, compact: Boolean) {
    val s by Settings.state.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ToggleChip("KEY", s.djKeylock) { v -> Settings.update { it.copy(djKeylock = v) } }
        ExSlider(
            value = d.tempo,
            onChange = { d.tempo = it },
            range = -s.djPitchRange.toFloat()..s.djPitchRange.toFloat(),
            accent = Ex.Blue,
            centered = true,
            modifier = Modifier.weight(1f)
        )
        Text(
            "%+.1f%%".format(d.tempo), color = Ex.Text, fontFamily = Mono, fontSize = 12.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Ex.Display)
                .clickable { d.tempo = 0f }
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ToggleChip(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF353B39), Color(0xFF1C201F))))
            .border(1.dp, if (on) Ex.Green.copy(alpha = 0.6f) else Color(0xFF4A524F), RoundedCornerShape(8.dp))
            .clickable { onChange(!on) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(if (on) Ex.Green else Color(0xFF3A403E)))
        Spacer(Modifier.width(5.dp))
        Text(label, color = Ex.Text, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
    }
}

@Composable
private fun ChannelColumn(d: Deck) {
    // A rendelkezesre allo magassaghoz igazodik: a gombok merete a hely harmadaból jon
    BoxWithConstraints(Modifier.fillMaxHeight().width(70.dp)) {
        val ks = ((maxHeight - 30.dp) / 3 - 12.dp).coerceIn(22.dp, 34.dp)
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Knob("HI", d.eqHigh, ks) { d.eqHigh = it }
                Knob("MID", d.eqMid, ks) { d.eqMid = it }
                Knob("LO", d.eqLow, ks) { d.eqLow = it }
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                ExVSlider(d.fader, { d.fader = it }, Modifier.weight(1f).width(26.dp))
                Text("FADER", color = Ex.Muted, fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Fuggoleges fader a PC-s pult stilusaban (fent = hangos). */
@Composable
private fun ExVSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier) {
    val cur by androidx.compose.runtime.rememberUpdatedState(value)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    Canvas(
        modifier
            .pointerInput(Unit) { detectTapGestures { o -> change(1f - (o.y / size.height).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectVerticalDragGestures { ch, _ -> change(1f - (ch.position.y / size.height).coerceIn(0f, 1f)) } }
    ) {
        val th = 12.dp.toPx()
        val tw = size.width
        if (size.height < th + 2f) return@Canvas
        val x = size.width / 2
        drawRoundRect(Color(0xFF2E3432), Offset(x - 2.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height),
            androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
        val y = (size.height * (1f - cur.coerceIn(0f, 1f))).coerceIn(th / 2, size.height - th / 2)
        drawRect(Ex.Green, Offset(x - 2.dp.toPx(), y), androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height - y))
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(0xFFF2F4F3), Color(0xFF9EA6A2), Color(0xFFDCE0DE))),
            Offset(0f, y - th / 2), androidx.compose.ui.geometry.Size(tw, th),
            androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
        )
        drawLine(Color(0xFF2A2F2D), Offset(3.dp.toPx(), y), Offset(tw - 3.dp.toPx(), y), 2f)
    }
}

/** SLICER / JUMP / LOOP / CUE-HOT / FX fulsor, alatta a kivalasztott pad-sor. */
@Composable
private fun PadBar(d: Deck, compact: Boolean) {
    var tab by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101413))
                .border(1.dp, Ex.Gold, RoundedCornerShape(10.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (t in listOf("SLICER", "JUMP", "LOOP", "CUE-HOT", "FX")) {
                val enabled = t == "JUMP" || t == "LOOP" || t == "CUE-HOT"
                // SLICER es FX: kesobbi kor; addig koppintasra jelzi, hogy keszul
                val ctx = LocalContext.current
                val on = tab == t
                Row(
                    Modifier
                        .weight(1f)
                        .height(if (compact) 24.dp else 28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF2C3230), Color(0xFF181C1B))))
                        .border(1.dp, if (on) Ex.Green.copy(alpha = 0.5f) else Color(0xFF353B39), RoundedCornerShape(6.dp))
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
                        fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, letterSpacing = 0.sp)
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
                    .height(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (on) Ex.Green.copy(alpha = 0.25f) else Color(0xFF1C201F))
                    .border(1.dp, if (on) Ex.Green else Color(0xFF3A403E), RoundedCornerShape(6.dp))
                    .pointerInput(i) { detectTapGestures(onTap = { onTap(i) }, onLongPress = { onLong(i) }) },
                contentAlignment = Alignment.Center
            ) { Text(l, color = Ex.Text, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Mono) }
        }
    }
}

/** Forgatogomb: fel-le huzassal allithato (-24..+6 dB), dupla koppintasra kozepre all. */
@Composable
private fun Knob(label: String, value: Float, knobSize: androidx.compose.ui.unit.Dp, onChange: (Float) -> Unit) {
    val cur by androidx.compose.runtime.rememberUpdatedState(value)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(knobSize)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dy -> change((cur - dy / 6f).coerceIn(-24f, 6f)) }
                }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { change(0f) }) }
        ) {
            val r = size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(Color(0xFF4A504D), Color(0xFF15191A))), r)
            drawCircle(Color(0xFF6A716D), r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
            // -24..+6 dB -> -135..+135 fok
            val frac = (value + 24f) / 30f
            val a = Math.toRadians((-225 + 270 * frac).toDouble())
            drawLine(
                if (value == 0f) Color.White else Ex.Orange,
                center, Offset(center.x + (r * 0.8f * cos(a)).toFloat(), center.y + (r * 0.8f * sin(a)).toFloat()),
                strokeWidth = 3f, cap = StrokeCap.Round
            )
        }
        Text(label, color = Ex.Muted, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
    }
}


// ---------------------------------------------------------------- kozep: crossfader, automatikak

@Composable
private fun CenterBlock() {
    val s by Settings.state.collectAsState()
    Column(Modifier.fillMaxWidth().exPanel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToggleChip("AUTOMIX", s.djAutomix) { v -> Settings.update { it.copy(djAutomix = v) } }
            ToggleChip("BPM", s.djBpmSync) { v -> Settings.update { it.copy(djBpmSync = v) } }
            ToggleChip("KEY SYNC", s.djKeySync) { v -> Settings.update { it.copy(djKeySync = v) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A", color = Ex.GoldSolid, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            ExSlider(
                value = DjEngine.crossfader, onChange = { DjEngine.setCrossfaderManual(it) },
                accent = Color.Transparent, wideThumb = true,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            Text("B", color = Ex.GoldSolid, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
    }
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

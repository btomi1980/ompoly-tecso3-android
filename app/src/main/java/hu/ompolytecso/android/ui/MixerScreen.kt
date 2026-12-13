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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { DeckBlock(DjEngine.a) }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        CenterBlock(); Spacer(Modifier.height(8.dp)); QueueBlock()
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { DeckBlock(DjEngine.b) }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    DeckBlock(DjEngine.a)
                    Spacer(Modifier.height(8.dp))
                    CenterBlock()
                    Spacer(Modifier.height(8.dp))
                    DeckBlock(DjEngine.b)
                    Spacer(Modifier.height(8.dp))
                    QueueBlock()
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
        Slider(
            value = DjEngine.master, onValueChange = { DjEngine.master = it },
            modifier = Modifier.width(110.dp).height(28.dp), colors = sliderColors(Ex.Green)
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

// ---------------------------------------------------------------- deck

@Composable
private fun DeckBlock(d: Deck) {
    Column(Modifier.fillMaxWidth().exPanel().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Turntable(d)
        DeckDisplay(d)
        Transport(d)
        TempoRow(d)
        ChannelStrip(d)
    }
}

/** A PC-s V2 lemezjatszo: alap + forgo lemez + a lejatszas allasa szerint fordulo kar. */
@Composable
private fun Turntable(d: Deck) {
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
    val armTarget = if (d.track != null && (d.playing || d.positionMs > (d.track?.analysis?.startMs ?: 0) + 500)) 20f + 12f * progress else 0f
    val arm by animateFloatAsState(armTarget, tween(900), label = "arm")

    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(852f / 666f).clip(RoundedCornerShape(8.dp))) {
        Image(painterResource(R.drawable.tt_base), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        if (d.track != null) {
            val w = maxWidth
            val size = w * (2 * 440f / 1419f)
            val cx = w * (574f / 1419f)
            val cy = maxHeight * (543f / 1109f)
            Image(
                painterResource(R.drawable.tt_record), null,
                Modifier
                    .offset(cx - size / 2, cy - size / 2)
                    .size(size)
                    .rotate(angle)
            )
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
        Text(
            d.name.toString(), color = Ex.GoldSolid, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeckDisplay(d: Deck) {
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
            Text("Üres deck", color = Ex.Muted, fontFamily = Mono, fontSize = 15.sp)
            Text("Tegyél fel egy lemezt a sorból", color = Ex.Muted, fontFamily = Mono, fontSize = 11.sp)
            return
        }
        Text(
            listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" – "),
            color = Ex.Text, fontFamily = Mono, fontSize = 15.sp, maxLines = 1,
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
            fontFamily = Mono, fontSize = 13.sp, maxLines = 1
        )
    }
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun RoundBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF3A403E), Color(0xFF1C201F))))
            .border(1.dp, Color(0xFF4A524F), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun Transport(d: Deck) {
    var seeking by remember { mutableStateOf<Float?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RoundBtn(Icons.Filled.PlayArrow, "Lejátszás", Ex.Green) { DjEngine.play(d) }
        RoundBtn(Icons.Filled.Pause, "Szünet", Ex.Text) { DjEngine.pause(d) }
        RoundBtn(Icons.Filled.Eject, "Lemez levétele", Ex.Text) { DjEngine.eject(d) }
        val prog = if (d.durationMs > 0) d.positionMs.toFloat() / d.durationMs else 0f
        Slider(
            value = seeking ?: prog,
            onValueChange = { seeking = it },
            onValueChangeFinished = {
                seeking?.let { d.player.seekTo((it * d.durationMs).toLong()) }
                seeking = null
            },
            enabled = d.track != null,
            modifier = Modifier.weight(1f),
            colors = sliderColors(Color(0xFFE6D26A))
        )
    }
}

@Composable
private fun TempoRow(d: Deck) {
    val s by Settings.state.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ToggleChip("KEY", s.djKeylock) { v -> Settings.update { it.copy(djKeylock = v) } }
        Slider(
            value = d.tempo,
            onValueChange = { d.tempo = it },
            valueRange = -s.djPitchRange.toFloat()..s.djPitchRange.toFloat(),
            modifier = Modifier.weight(1f),
            colors = sliderColors(Ex.Blue)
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
private fun ChannelStrip(d: Deck) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Knob("HI", d.eqHigh) { d.eqHigh = it }
        Knob("MID", d.eqMid) { d.eqMid = it }
        Knob("LO", d.eqLow) { d.eqLow = it }
        Column(Modifier.weight(1f)) {
            Text("FADER", color = Ex.Muted, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
            Slider(value = d.fader, onValueChange = { d.fader = it }, colors = sliderColors(Ex.Green), modifier = Modifier.height(30.dp))
        }
        VuPair(d)
    }
}

/** Forgatogomb: fel-le huzassal allithato (-24..+6 dB), dupla koppintasra kozepre all. */
@Composable
private fun Knob(label: String, value: Float, onChange: (Float) -> Unit) {
    val cur by androidx.compose.runtime.rememberUpdatedState(value)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(34.dp)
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

/** Analog L/R VU-mero a fader UTANI jelbol (-20..+3 VU). */
@Composable
private fun VuPair(d: Deck) {
    var l by remember { mutableFloatStateOf(-20f) }
    var r by remember { mutableFloatStateOf(-20f) }
    LaunchedEffect(d) {
        while (true) {
            withFrameNanos { }
            fun vu(x: Float) = (20 * log10(max(x, 1e-5f)) + 18f).coerceIn(-20f, 3f)
            l += (vu(d.proc.levelL) - l) * 0.18f
            r += (vu(d.proc.levelR) - r) * 0.18f
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { VuMeter(l, "L"); VuMeter(r, "R") }
}

@Composable
private fun VuMeter(vu: Float, label: String) {
    Canvas(
        Modifier
            .size(52.dp, 38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFEBDDB8), Color(0xFFD6C499))))
            .border(1.dp, Color(0xFF3A3326), RoundedCornerShape(6.dp))
    ) {
        val pivot = Offset(size.width / 2, size.height * 1.05f)
        val len = size.height * 0.9f
        // skala: -20..0 fekete, 0..+3 piros
        for (v in listOf(-20, -10, -7, -5, -3, -1, 0, 1, 2, 3)) {
            val a = Math.toRadians((-90 + vuToDeg(v.toFloat())).toDouble())
            val c = if (v >= 0) Color(0xFFC43B2B) else Color(0xFF2A2620)
            drawLine(
                c,
                Offset(pivot.x + (len * 0.82f * cos(a)).toFloat(), pivot.y + (len * 0.82f * sin(a)).toFloat()),
                Offset(pivot.x + (len * 0.95f * cos(a)).toFloat(), pivot.y + (len * 0.95f * sin(a)).toFloat()),
                strokeWidth = 2f
            )
        }
        val a = Math.toRadians((-90 + vuToDeg(vu)).toDouble())
        drawLine(
            Color(0xFF1A1A1A), pivot,
            Offset(pivot.x + (len * cos(a)).toFloat(), pivot.y + (len * sin(a)).toFloat()),
            strokeWidth = 2.2f, cap = StrokeCap.Round
        )
        if (vu >= 0f) drawCircle(Color(0xFFE0402E), 3.5f, Offset(size.width - 6f, 6f))
    }
}

/** -20 VU -> -48 fok, +3 VU -> +48 fok (a 0 a skala 3/4-enel). */
private fun vuToDeg(v: Float): Float = if (v < 0) -48f + (v + 20f) / 20f * 72f else 24f + v / 3f * 24f

// ---------------------------------------------------------------- kozep: crossfader, automatikak

@Composable
private fun CenterBlock() {
    val s by Settings.state.collectAsState()
    Column(Modifier.fillMaxWidth().exPanel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            ToggleChip("AUTOMIX", s.djAutomix) { v -> Settings.update { it.copy(djAutomix = v) } }
            ToggleChip("BPM", s.djBpmSync) { v -> Settings.update { it.copy(djBpmSync = v) } }
            ToggleChip("KEY SYNC", s.djKeySync) { v -> Settings.update { it.copy(djKeySync = v) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A", color = Ex.GoldSolid, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            Slider(
                value = DjEngine.crossfader, onValueChange = { DjEngine.setCrossfaderManual(it) },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFFDADFDC), activeTrackColor = Color(0xFF2E3432), inactiveTrackColor = Color(0xFF2E3432)
                )
            )
            Text("B", color = Ex.GoldSolid, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
    }
}

// ---------------------------------------------------------------- sor

@Composable
private fun QueueBlock() {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri> ->
        uris.forEach { u -> DjEngine.addLocal(u, displayName(ctx, u)) }
    }
    Column(Modifier.fillMaxWidth().exPanel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        DjEngine.queue.toList().forEach { t -> QueueItem(t) }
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

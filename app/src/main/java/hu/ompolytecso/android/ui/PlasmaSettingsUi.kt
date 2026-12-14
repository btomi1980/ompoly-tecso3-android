package hu.ompolytecso.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.ColorUtils
import hu.ompolytecso.android.data.PlasmaProfile
import hu.ompolytecso.android.data.PlasmaScheme
import hu.ompolytecso.android.data.PlasmaSettings
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * Az Expert Jam beallitasainak "Plazma csuszkafeny" resze a PC-s panel mintajara:
 * sav-valaszto, irany (tempo: − / +, crossfader: bal / jobb), hullam, sebesseg, feny,
 * szinintenzitas, vastagsag, egy- / ket- / haromszinu paletta, elo elonezet, es a
 * szinek a PC-s "blossom" viragszirom-valasztoval (pipetta nelkul).
 */

private fun hexToColor(h: String) = runCatching { Color(android.graphics.Color.parseColor(h)) }.getOrDefault(Color.White)
private fun colorToHex(c: Color) = String.format("#%06x", c.toArgb() and 0xFFFFFF)

@Composable
fun PlasmaSettingsSection() {
    val all by PlasmaSettings.state.collectAsState()
    var target by remember { mutableStateOf("playA") }
    val def = PlasmaSettings.TARGETS.first { it.first == target }
    var dirIdx by remember(target) { mutableIntStateOf(0) }
    val dir = def.third[dirIdx.coerceIn(0, def.third.lastIndex)].first
    val prof = all[target] ?: PlasmaSettings.DEFAULTS.getValue(target)
    val scheme = prof.schemes[dir] ?: prof.schemes.values.first()
    var editColor by remember { mutableStateOf<Int?>(null) }

    fun save(p: PlasmaProfile) = PlasmaSettings.update(target, p)
    fun saveScheme(sc: PlasmaScheme) = save(prof.copy(schemes = prof.schemes + (dir to sc)))

    Column(
        Modifier.fillMaxWidth().pcPanel(12.dp).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("PLAZMA CSÚSZKAFÉNY", color = Pc.Label, fontFamily = PcMono, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 2.sp)
        Text("Válaszd ki a sávot, majd állítsd be a mozgását, vastagságát és legfeljebb háromszínű plazmáját. A Master mindig zöld – sárga – piros.",
            color = Color(0xFF9FB39A), fontSize = 11.sp)
        // sav
        FlowChips(PlasmaSettings.TARGETS.map { it.second }, PlasmaSettings.TARGETS.indexOfFirst { it.first == target }) {
            target = PlasmaSettings.TARGETS[it].first
        }
        // irany
        if (def.third.size > 1) FlowChips(def.third.map { it.second }, dirIdx) { dirIdx = it }

        // elonezet: ugyanaz a csuszka, mint a pulton
        val centered = target.startsWith("tempo") || target == "cross"
        val previewValue = when {
            !centered -> 0.82f
            dir == "negative" || dir == "left" -> 0.15f
            else -> 0.85f
        }
        val look = plasmaLookOf(prof, if (centered) (if (target == "cross") "right" else "positive") else "main",
            if (centered) (if (target == "cross") "left" else "negative") else null)
        Box(Modifier.fillMaxWidth().pcPanel(10.dp).padding(horizontal = 10.dp, vertical = 4.dp)) {
            PcSlider(previewValue, {}, Modifier.fillMaxWidth(), look = look, centered = centered,
                scale = if (centered) PcScale.Center else PcScale.Quarters)
        }

        FxSlider("Hullám", prof.wave, 1, 10) { save(prof.copy(wave = it)) }
        FxSlider("Sebesség", prof.speed, 0, 40) { save(prof.copy(speed = it)) }
        FxSlider("Fény", prof.glow, 0, 64) { save(prof.copy(glow = it)) }
        FxSlider("Színintenzitás", prof.intensity, 0, 100, "%") { save(prof.copy(intensity = it)) }
        FxSlider("Vastagság", prof.thickness, 1, 8) { save(prof.copy(thickness = it)) }

        FlowChips(listOf("Egyszínű", "Kétszínű", "Háromszínű"), scheme.mode - 1) { saveScheme(scheme.copy(mode = it + 1)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until scheme.mode) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape)
                        .background(hexToColor(scheme.colors[i]))
                        .border(2.dp, Color(0xFFE8C98A), CircleShape)
                        .clickable { editColor = i }
                )
            }
            Spacer(Modifier.weight(1f))
            PcPushButton("ALAPÉRTÉK", false, Modifier.width(78.dp)) { PlasmaSettings.reset(target) }
        }
    }

    editColor?.let { i ->
        BlossomDialog(scheme.colors[i], onDismiss = { editColor = null }) { hex ->
            saveScheme(scheme.copy(colors = scheme.colors.toMutableList().also { it[i] = hex }))
            editColor = null
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        labels.forEachIndexed { i, l -> PcPushButton(l, i == selected, Modifier.width(96.dp)) { onSelect(i) } }
    }
}

@Composable
private fun FxSlider(label: String, value: Int, min: Int, max: Int, unit: String = "", onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color(0xFFE6ECEE), fontSize = 11.sp, modifier = Modifier.width(96.dp))
        PcSlider(
            value.toFloat(), { onChange(Math.round(it)) }, Modifier.weight(1f),
            range = min.toFloat()..max.toFloat(), look = PlasmaLook(listOf(Pc.PlasmaCyan))
        )
        Text("$value$unit", color = Pc.VfdWhite, fontFamily = PcMono, fontSize = 11.sp,
            modifier = Modifier.width(40.dp).padding(start = 6.dp))
    }
}

// ------------------------------------------------------------------ viragszirom-szinvalaszto

/** A PC-s Blossom (dayflow) szinei: belso 6 pasztell, kulso 12 telt + feher es fekete. */
private val INNER = listOf(floatArrayOf(50f, .95f, .85f), floatArrayOf(26f, .89f, .89f), floatArrayOf(345f, .77f, .88f),
    floatArrayOf(283f, .47f, .84f), floatArrayOf(209f, .70f, .87f), floatArrayOf(116f, .42f, .87f))
private val OUTER = listOf(floatArrayOf(47f, .97f, .65f), floatArrayOf(37f, .98f, .65f), floatArrayOf(27f, .95f, .64f),
    floatArrayOf(14f, .90f, .64f), floatArrayOf(0f, .85f, .64f), floatArrayOf(327f, .75f, .62f), floatArrayOf(285f, .51f, .59f),
    floatArrayOf(257f, .65f, .64f), floatArrayOf(225f, .71f, .65f), floatArrayOf(202f, .68f, .65f), floatArrayOf(151f, .43f, .63f),
    floatArrayOf(96f, .49f, .67f), floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 0f, 0f))

/** "lotus" szirom (100 x 100, a csucsa felul). */
private val LOTUS = PathParser().parsePathString("M50 0C58 14 96 34 96 62C96 86 76 100 50 100C24 100 4 86 4 62C4 34 42 14 50 0Z").toPath()
private val VEINS = PathParser().parsePathString("M50 96Q50 50 50 8M50 66Q38 50 27 36M50 66Q62 50 73 36M50 82Q40 72 30 64M50 82Q60 72 70 64").toPath()

private fun hsl(h: FloatArray) = Color(ColorUtils.HSLToColor(h))

@Composable
private fun BlossomDialog(initial: String, onDismiss: () -> Unit, onAccept: (String) -> Unit) {
    val start = remember { FloatArray(3).also { ColorUtils.colorToHSL(hexToColor(initial).toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var light by remember { mutableFloatStateOf(start[2]) }
    val current = hsl(floatArrayOf(hue, sat, light))

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.pcPanel(14.dp).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("PLAZMASZÍN", color = Pc.Label, fontFamily = PcMono, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(Color(0xFF1A1E1C))
                        .border(1.dp, Color(0x73F0C27A), CircleShape).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) { Text("×", color = Color(0xFFE8C98A), fontSize = 16.sp) }
            }
            val petals = remember {
                OUTER.mapIndexed { i, c -> Triple(c, 1, i * 360f / OUTER.size) } +
                    INNER.mapIndexed { i, c -> Triple(c, 0, i * 360f / INNER.size + 30f) }
            }
            Canvas(
                Modifier.size(260.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { o -> pick(o, size.width.toFloat(), size.height.toFloat(), petals)?.let { hue = it[0]; sat = it[1]; light = it[2] } }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { ch, _ ->
                            val w = size.width.toFloat(); val h = size.height.toFloat()
                            val c = Offset(w * 0.44f, h / 2)
                            val d = ch.position - c
                            val ang = Math.toDegrees(atan2(d.y.toDouble(), d.x.toDouble())).toFloat()
                            if (d.x > 0 && ang in -70f..70f && hypot(d.x, d.y) > w * 0.36f) {
                                light = (1f - (ang + 60f) / 120f).coerceIn(0.05f, 0.95f)
                            }
                        }
                    }
            ) {
                val w = size.width
                val c = Offset(w * 0.44f, size.height / 2)
                val pet = w * 0.15f
                // arnyalat-iv (vilagossag)
                val rArc = w * 0.42f
                val steps = 24
                for (k in 0 until steps) {
                    val a0 = -60f + 120f * k / steps
                    val l = 1f - (a0 + 60f + 60f / steps) / 120f
                    drawArc(hsl(floatArrayOf(hue, sat, l.coerceIn(0.05f, 0.95f))), a0, 120f / steps + 0.6f, false,
                        c - Offset(rArc, rArc), Size(rArc * 2, rArc * 2), style = Stroke(10.dp.toPx(), cap = StrokeCap.Butt))
                }
                val ta = Math.toRadians((-60f + (1f - light) * 120f).toDouble())
                val tp = c + Offset((rArc * cos(ta)).toFloat(), (rArc * sin(ta)).toFloat())
                drawCircle(Color.White, 8.dp.toPx(), tp)
                drawCircle(current, 6.dp.toPx(), tp)
                // szirmok: kulso gyuru, aztan belso
                for ((col, layer, ang) in petals.sortedByDescending { it.second }) {
                    val rr = if (layer == 1) w * 0.24f else w * 0.13f
                    val ps = if (layer == 1) pet else pet * 0.85f
                    val a = Math.toRadians(ang.toDouble() - 90)
                    val pc = c + Offset((rr * cos(a)).toFloat(), (rr * sin(a)).toFloat())
                    rotate(ang, pc) {
                        translate(pc.x - ps / 2, pc.y - ps / 2) {
                            scale(ps / 100f, ps / 100f, Offset.Zero) {
                                drawPath(LOTUS, hsl(col))
                                drawPath(LOTUS, Color.Black.copy(alpha = 0.35f), style = Stroke(2f))
                                drawPath(VEINS, Color.Black.copy(alpha = 0.12f), style = Stroke(2f))
                            }
                        }
                    }
                }
                // mag: a valasztott szin
                drawCircle(Color(0xFF0E1110), w * 0.085f, c)
                drawCircle(current, w * 0.075f, c)
                drawCircle(Color.White.copy(alpha = 0.6f), w * 0.075f, c, style = Stroke(1.5f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(current).border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(6.dp)))
                Text(colorToHex(current).uppercase(), color = Pc.VfdWhite, fontFamily = PcMono, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                PcPushButton("SZÍN ELFOGADÁSA", false, Modifier.width(130.dp)) { onAccept(colorToHex(current)) }
            }
        }
    }
}

/** Melyik sziromra koppintott (a belso gyuru elonyben). */
private fun pick(o: Offset, w: Float, h: Float, petals: List<Triple<FloatArray, Int, Float>>): FloatArray? {
    val c = Offset(w * 0.44f, h / 2)
    var best: FloatArray? = null
    var bestD = Float.MAX_VALUE
    for ((col, layer, ang) in petals) {
        val rr = if (layer == 1) w * 0.24f else w * 0.13f
        val a = Math.toRadians(ang.toDouble() - 90)
        val pc = c + Offset((rr * cos(a)).toFloat(), (rr * sin(a)).toFloat())
        val d = hypot(o.x - pc.x, o.y - pc.y)
        val lim = w * 0.08f
        if (d < lim && d < bestD) { bestD = d; best = col }
    }
    return best?.copyOf()
}

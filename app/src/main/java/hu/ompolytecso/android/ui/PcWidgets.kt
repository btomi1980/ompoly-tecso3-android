package hu.ompolytecso.android.ui

import android.graphics.BlurMaskFilter
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import hu.ompolytecso.android.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * A PC-s eXpert miXer (dj-stems-v2.css) elolapjanak elemei Compose-ban:
 * kefelt fem panel rez/arany kerettel, gepesitett kerek nyomogombok fenylo jellel,
 * Prime-sapkas csuszkak osztassal es a WebGL-plazma AGSL-atirata.
 */

val Dseg7 = FontFamily(Font(R.font.dseg7_bold, FontWeight.Bold))
val PcMono = FontFamily.Monospace

object Pc {
    val LedGreen = Color(0xFF2BFF88)
    val LedYellow = Color(0xFFFFCF3A)
    val LedRed = Color(0xFFFF4A37)
    val LedBlue = Color(0xFF6EC1FF)
    val Copper = Color(0xFFF0C08A)
    val VfdWhite = Color(0xFFEEF6FF)
    val GlyphWhite = Color(0xFFE8EEF2)
    val GlyphOff = Color(0xFF4E5458)
    val PlasmaCyan = Color(0xFF4FE3FF)
    val PlasmaBlue = Color(0xFF42D5F2)
    val Label = Color(0xFFC9A46A)

    // conic-gradient(from 4deg, #8b681b, #fff1a9 8%, #b58a2b 18%, #f5dda0 31%, ...)
    val GoldStops = arrayOf(
        0f to Color(0xFF8B681B), .08f to Color(0xFFFFF1A9), .18f to Color(0xFFB58A2B), .31f to Color(0xFFF5DDA0),
        .44f to Color(0xFF8D681E), .58f to Color(0xFFF7E7A8), .72f to Color(0xFFA67B21), .84f to Color(0xFFFFF0A7),
        1f to Color(0xFF88631B)
    )
}

/** Kefelt fem elolap hajszalvekony arany kerettel (PC: .v2-transport-panel, .v2-tempo-row, .v2-page-tabs). */
fun Modifier.pcPanel(radius: Dp = 12.dp, green: Boolean = false): Modifier = this.drawBehind {
    val r = radius.toPx()
    val cr = CornerRadius(r)
    // arany keret (sweep = CSS conic)
    drawRoundRect(Brush.sweepGradient(*Pc.GoldStops, center = center), cornerRadius = cr)
    val b = 1.dp.toPx()
    val inner = Size(size.width - 2 * b, size.height - 2 * b)
    val icr = CornerRadius((r - b).coerceAtLeast(0f))
    translate(b, b) {
        val base = if (green) listOf(Color(0xFF14261D), Color(0xFF0E1C15), Color(0xFF09140F))
        else listOf(Color(0xFF34383C), Color(0xFF26292C), Color(0xFF1A1C1F))
        drawRoundRect(Brush.verticalGradient(base, endY = inner.height), size = inner, cornerRadius = icr)
        // finom fuggoleges kefeles (1px vilagos / 2px sotet, 3px-es ismetles)
        val path = Path().apply { addRoundRect(RoundRect(0f, 0f, inner.width, inner.height, icr)) }
        clipPath(path) {
            val step = 3.dp.toPx()
            var x = 0f
            while (x < inner.width) {
                drawLine(Color.White.copy(alpha = 0.022f), Offset(x, 0f), Offset(x, inner.height), 1f)
                drawLine(Color.Black.copy(alpha = 0.05f), Offset(x + step / 2, 0f), Offset(x + step / 2, inner.height), 1f)
                x += step
            }
            // felso fenyes, also sotet atmenet
            drawRect(Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.07f), 0.14f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.28f)
            ), size = inner)
            drawLine(Color.White.copy(alpha = 0.085f), Offset(r, 0.5f), Offset(inner.width - r, 0.5f), 1f)
        }
    }
}

// ------------------------------------------------------------------ fenylo rajzolas

private fun DrawScope.nativePath(path: android.graphics.Path, color: Color, blur: Float) {
    drawIntoCanvas { c ->
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.color = color.toArgb()
        p.style = android.graphics.Paint.Style.FILL
        if (blur > 0f) p.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        c.nativeCanvas.drawPath(path, p)
    }
}

enum class PcGlyph { Play, Reverse, Pause, Stop, Eject }

/**
 * Gepesitett kerek nyomogomb (PC: .v2-transport-panel > button): sotet fem kupola,
 * a jel maga vilagit a --v2-glow szinevel. A bekapcsolt (reteszelt) gomb benyomva ul.
 */
@Composable
fun PcRoundButton(
    glyph: PcGlyph,
    glowColor: Color,
    pressed: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 30.dp,
    /** Lenyomas / elengedes jelzese (pl. a ▶ nyomva tartasa a visszajatszashoz). */
    onHold: ((Boolean) -> Unit)? = null,
    onClick: () -> Unit
) {
    val hold by rememberUpdatedState(onHold)
    var down by remember { androidx.compose.runtime.mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    val en by rememberUpdatedState(enabled)
    Canvas(
        Modifier
            .size(size)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        if (en) { down = true; hold?.invoke(true); tryAwaitRelease(); down = false; hold?.invoke(false) }
                    },
                    onTap = { if (en) click() }
                )
            }
    ) {
        val sink = if (pressed || down) 1.5.dp.toPx() else 0f
        val r = this.size.minDimension / 2 - 2.dp.toPx()
        val c = Offset(center.x, center.y - 1.dp.toPx() + sink)
        // vetett arnyek + also perem (0 2px 0 #0c0d0e, 0 5px 10px -3px)
        if (sink == 0f) {
            drawCircle(Color.Black.copy(alpha = 0.55f), r * 1.02f, c + Offset(0f, 3.dp.toPx()))
            drawCircle(Color(0xFF0C0D0E), r, c + Offset(0f, 2.dp.toPx()))
        } else drawCircle(Color(0xFF0C0D0E), r, c + Offset(0f, 1.dp.toPx()))
        // kupola
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF3A3E42), Color(0xFF1A1C1E)), startY = c.y - r, endY = c.y + r), r, c)
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFF45494D), 0.55f to Color(0xFF2C2F33), 1f to Color(0xFF1D2023),
                center = Offset(c.x - r * 0.24f, c.y - r * 0.4f), radius = r * 1.25f
            ), r, c
        )
        if (pressed || down) {
            // benyomva: belso arnyek
            drawCircle(Brush.radialGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f), center = c, radius = r), r, c)
        } else {
            // felso csillanas, also belso arnyek
            drawArc(Color.White.copy(alpha = 0.22f), 200f, 140f, false, c - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(1f))
            drawArc(Color.Black.copy(alpha = 0.6f), 20f, 140f, false, c - Offset(r - 1, r - 1), Size(2 * r - 2, 2 * r - 2), style = Stroke(2.dp.toPx()))
        }
        // a jel
        val g = r * 0.42f
        val path = android.graphics.Path()
        when (glyph) {
            PcGlyph.Play -> {
                path.moveTo(c.x - g * 0.55f, c.y - g * 0.75f); path.lineTo(c.x + g * 0.8f, c.y); path.lineTo(c.x - g * 0.55f, c.y + g * 0.75f); path.close()
            }
            PcGlyph.Reverse -> {
                path.moveTo(c.x + g * 0.55f, c.y - g * 0.75f); path.lineTo(c.x - g * 0.8f, c.y); path.lineTo(c.x + g * 0.55f, c.y + g * 0.75f); path.close()
            }
            PcGlyph.Pause -> {
                path.addRect(c.x - g * 0.6f, c.y - g * 0.65f, c.x - g * 0.15f, c.y + g * 0.65f, android.graphics.Path.Direction.CW)
                path.addRect(c.x + g * 0.15f, c.y - g * 0.65f, c.x + g * 0.6f, c.y + g * 0.65f, android.graphics.Path.Direction.CW)
            }
            PcGlyph.Stop -> path.addRoundRect(
                c.x - g * 0.55f, c.y - g * 0.55f, c.x + g * 0.55f, c.y + g * 0.55f, 1.5f, 1.5f, android.graphics.Path.Direction.CW
            )
            PcGlyph.Eject -> {
                path.moveTo(c.x, c.y - g * 0.7f); path.lineTo(c.x + g * 0.65f, c.y + g * 0.05f); path.lineTo(c.x - g * 0.65f, c.y + g * 0.05f); path.close()
                path.addRect(c.x - g * 0.65f, c.y + g * 0.3f, c.x + g * 0.65f, c.y + g * 0.55f, android.graphics.Path.Direction.CW)
            }
        }
        val col = if (enabled) glowColor else Pc.GlyphOff
        if (enabled) {
            nativePath(path, col.copy(alpha = 0.55f), 6.dp.toPx())
            nativePath(path, col.copy(alpha = 0.8f), 2.5.dp.toPx())
        }
        nativePath(path, col, 0f)
    }
}

/** Fem nyomogomb zold LED-del (PC: .v2-keylock, .v2-page-tabs button). */
@Composable
fun PcPushButton(
    label: String,
    on: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    ledColor: Color = Pc.LedGreen,
    compact: Boolean = false,
    led: Boolean = true,
    /** Kikapcsolt allapotban piros LED (KEY, ful-sor), kulonben sotet. */
    offRed: Boolean = false,
    onLong: (() -> Unit)? = null,
    /** Nyomva tartas jelzese (true = lenyomva, false = elengedve); FX es SLICER padokhoz. */
    onHold: ((Boolean) -> Unit)? = null,
    onClick: () -> Unit
) {
    var down by remember { androidx.compose.runtime.mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLong)
    val hold by rememberUpdatedState(onHold)
    Box(
        modifier
            .height(22.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { down = true; hold?.invoke(true); tryAwaitRelease(); down = false; hold?.invoke(false) },
                    onLongPress = { long?.invoke() },
                    onTap = { click() }
                )
            }
            .drawBehind {
                val sunk = on || down
                val dy = if (sunk) 1.5.dp.toPx() else 0f
                val cr = CornerRadius(4.dp.toPx())
                val h = size.height - 2.dp.toPx()
                if (!sunk) {
                    drawRoundRect(Color.Black.copy(alpha = 0.5f), Offset(0f, 3.dp.toPx()), Size(size.width, h), cr)
                    drawRoundRect(Color(0xFF0C0D0E), Offset(0f, 2.dp.toPx()), Size(size.width, h), cr)
                } else drawRoundRect(Color(0xFF0C0D0E), Offset(0f, 1.dp.toPx() + dy - 1.dp.toPx()), Size(size.width, h + 1.dp.toPx()), cr)
                val top = dy
                drawRoundRect(
                    Brush.verticalGradient(
                        if (sunk) listOf(Color(0xFF33373B), Color(0xFF1F2224), Color(0xFF17191B))
                        else listOf(Color(0xFF3D4145), Color(0xFF24272A), Color(0xFF1B1E20)),
                        startY = top, endY = top + h
                    ), Offset(0f, top), Size(size.width, h), cr
                )
                if (sunk) {
                    drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent), startY = top, endY = top + h * 0.45f),
                        Offset(0f, top), Size(size.width, h), cr)
                } else {
                    drawLine(Color.White.copy(alpha = 0.2f), Offset(3.dp.toPx(), top + 0.5f), Offset(size.width - 3.dp.toPx(), top + 0.5f), 1f)
                }
            }
            .padding(bottom = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        // kompakt gombon a LED a felirat folott, kozepen ul: nem er a betukhoz, es a felirat a teljes szelesseget kapja
        if (led && compact) Canvas(
            Modifier.align(Alignment.TopCenter).padding(top = if (on || down) 3.5.dp else 2.dp).size(3.5.dp)
        ) { drawLed(on, offRed, ledColor) }
        androidx.compose.foundation.layout.Row(
            Modifier.padding(top = (if (on || down) 1.5.dp else 0.dp) + (if (led && compact) 4.dp else 0.dp), start = if (compact) 1.dp else 3.dp, end = if (compact) 1.dp else 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (led && !compact) Canvas(Modifier.size(5.dp)) { drawLed(on, offRed, ledColor) }
            if (led && !compact) androidx.compose.foundation.layout.Spacer(Modifier.width(if (compact) 2.dp else 3.dp))
            Text(
                label,
                color = when { !enabled -> Color(0xFF5D666B); on -> Color(0xFFEAF2F6); else -> Color(0xFF98A2A8) },
                fontFamily = PcMono, fontSize = if (compact) 6.sp else 7.sp, fontWeight = FontWeight.Medium,
                letterSpacing = if (compact) 0.1.sp else 0.8.sp,
                maxLines = 1, softWrap = false,
                // betu-alatti/folotti hely nelkul, hogy a LED-del egy vonalban, a gomb kozepen uljon
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                    lineHeight = 7.sp,
                    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                        androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
                    )
                )
            )
        }
    }
}

/** Fluoreszcens ertekablak, halvany "8"-as szegmens-hatterrel (PC: MASTER 42%, tempo %). */
@Composable
fun PcLcd(text: String, modifier: Modifier = Modifier, unit: String = "", color: Color = Color(0xFF6CC7FF), ghost: String = "", fontSize: androidx.compose.ui.unit.TextUnit = 10.sp) {
    Box(
        modifier
            .height(20.dp)
            .drawBehind {
                val cr = CornerRadius(4.dp.toPx())
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF05080A), Color(0xFF030608))), cornerRadius = cr)
                drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent), endY = size.height * 0.4f), cornerRadius = cr)
                drawRoundRect(Color(0x10A0D0E0), cornerRadius = cr, style = Stroke(1f))
            }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.CenterEnd) {
                if (ghost.isNotEmpty()) Text(ghost, color = color.copy(alpha = 0.09f), fontFamily = Dseg7, fontSize = fontSize, maxLines = 1, softWrap = false)
                Text(
                    text, color = color, fontFamily = Dseg7, fontSize = fontSize, maxLines = 1, softWrap = false,
                    style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(color.copy(alpha = 0.6f), blurRadius = 8f))
                )
            }
            if (unit.isNotEmpty()) Text(unit, color = color.copy(alpha = 0.85f), fontFamily = PcMono, fontSize = 7.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp))
        }
    }
}

// ------------------------------------------------------------------ plazma

private const val PLASMA_AGSL = """
uniform float uStart; uniform float uEnd; uniform float uFullEnd; uniform float uY; uniform float uTime;
uniform float uWave; uniform float uSpeed; uniform float uGlow; uniform float uIntensity; uniform float uThickness;
uniform float uColorCount; uniform float uScale;
uniform float3 uColor; uniform float3 uColor2; uniform float3 uColor3;
float hash(float n){ return fract(sin(n) * 43758.5453123); }
float noise(float x){ float i=floor(x); float f=fract(x); f=f*f*(3.0-2.0*f); return mix(hash(i),hash(i+1.0),f); }
float fbm(float x){ return noise(x)*0.55 + noise(x*2.07+7.3)*0.28 + noise(x*4.13+19.1)*0.17; }
half4 main(float2 fc){
  float2 p = fc * uScale;
  float lo=min(uStart,uEnd); float hi=max(uStart,uEnd);
  float span=max(hi-lo,1.0);
  float direction=step(uStart,uEnd)*2.0-1.0;
  float rawAlong=(p.x-uStart)*direction/span;
  float along=clamp(rawAlong,0.0,1.0);
  float nearest=clamp(p.x,lo,hi);
  float outside=abs(p.x-nearest);
  float t=uTime*(uSpeed/20.0);
  float flow=fbm(along*(5.0+uWave)-t*3.2);
  float ripple=sin(along*(20.0+uWave*4.0)-t*8.0+flow*5.0)*0.34;
  float yOffset=(flow-0.5)*1.15+ripple;
  float dy=abs(p.y-uY-yOffset)/max(0.25,uThickness/4.0);
  float d2=dy*dy+outside*outside;
  float core=exp(-d2/0.34);
  float inner=exp(-d2/3.8);
  float gs=max(0.04,uGlow/32.0);
  float halo=exp(-d2/(24.0*gs));
  float mist=exp(-d2/(68.0*gs))*flow*flow;
  float energy=0.66+0.46*flow+0.12*sin(along*24.0-t*6.0);
  float2 ed=p-float2(uEnd,uY);
  float impact=exp(-dot(ed,ed)/18.0)*(0.72+0.28*flow);
  float startFade=smoothstep(0.0,min(5.0,span*0.35),abs(p.x-uStart));
  float body=(inner*0.55+halo*0.26+mist*0.13)*energy;
  body*=mix(0.52,1.0,startFade);
  float fd=step(uStart,uFullEnd)*2.0-1.0;
  float g=clamp((p.x-uStart)*fd/max(abs(uFullEnd-uStart),1.0),0.0,1.0);
  float3 bc=uColor;
  if(uColorCount>2.5) bc = g<0.5 ? mix(uColor,uColor2,g*2.0) : mix(uColor2,uColor3,(g-0.5)*2.0);
  else if(uColorCount>1.5) bc=mix(uColor,uColor2,g);
  float3 light=bc*(body+impact*0.72)+mix(bc,float3(1.0),0.94)*core*(1.7+0.3*flow);
  light*=uIntensity/100.0;
  light=float3(1.0)-exp(-light*1.38);
  float a=max(max(light.r,light.g),light.b);
  return half4(half3(light), half(a));
}
"""

@RequiresApi(33)
private class PlasmaShader {
    val shader = RuntimeShader(PLASMA_AGSL)
    val brush = ShaderBrush(shader)
}

/** A PC-s plazmasugar egy vizszintes savon, start..end kozott (px, a vaszon koordinataiban). */
private fun DrawScope.plasmaBeam(
    holder: Any?, start: Float, end: Float, fullEnd: Float, y: Float, bandH: Float, time: Float,
    colors: List<Color>, glow: Float = 32f, thickness: Float = 4f, wave: Float = 4f, speed: Float = 20f, intensity: Float = 100f
) {
    if (kotlin.math.abs(end - start) < 1f) return
    // A PC CSS-pixelben szamolt (1..2-es DPR mellett): itt is abba a leptekbe valtunk.
    val scale = 1.6f / density
    if (Build.VERSION.SDK_INT >= 33 && holder is PlasmaShader) {
        val s = holder.shader
        s.setFloatUniform("uStart", start * scale)
        s.setFloatUniform("uEnd", end * scale)
        s.setFloatUniform("uFullEnd", fullEnd * scale)
        s.setFloatUniform("uY", y * scale)
        s.setFloatUniform("uTime", time)
        s.setFloatUniform("uWave", wave)
        s.setFloatUniform("uSpeed", speed)
        s.setFloatUniform("uGlow", glow)
        s.setFloatUniform("uIntensity", intensity)
        s.setFloatUniform("uThickness", thickness)
        s.setFloatUniform("uColorCount", colors.size.coerceAtMost(3).toFloat())
        s.setFloatUniform("uScale", scale)
        val c1 = colors[0]; val c2 = colors.getOrElse(1) { c1 }; val c3 = colors.getOrElse(2) { c2 }
        s.setFloatUniform("uColor", c1.red, c1.green, c1.blue)
        s.setFloatUniform("uColor2", c2.red, c2.green, c2.blue)
        s.setFloatUniform("uColor3", c3.red, c3.green, c3.blue)
        val pad = 12.dp.toPx()
        drawRect(holder.brush, Offset(minOf(start, end) - pad, 0f), Size(kotlin.math.abs(end - start) + 2 * pad, bandH),
            blendMode = androidx.compose.ui.graphics.BlendMode.Screen)
    } else {
        // Regebbi Android: 2D fenycsik a PC-s tartalek-ag szerint
        val path = Path()
        val steps = (kotlin.math.abs(end - start) / 4f).toInt().coerceAtLeast(1)
        val freq = 20f + wave * 4f
        for (i in 0..steps) {
            val a = i / steps.toFloat()
            val x = start + (end - start) * a
            val yy = y + sin(a * freq - time * speed * 0.4f) * 0.7f * density
            if (i == 0) path.moveTo(x, yy) else path.lineTo(x, yy)
        }
        val c = colors.last()
        drawPath(path, c.copy(alpha = 0.25f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, Brush.horizontalGradient(colors.map { it.copy(alpha = 0.9f) } + Color.White, startX = start, endX = end),
            style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun rememberPlasma(): Any? = remember { if (Build.VERSION.SDK_INT >= 33) runCatching { PlasmaShader() }.getOrNull() else null }

@Composable
private fun plasmaTime(active: Boolean): androidx.compose.runtime.State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var last = 0L
        while (true) withFrameNanos { n -> if (last != 0L) t.floatValue += (n - last) / 1e9f; last = n }
    }
    return t
}

enum class PcThumb { Ring, Solid }

/** A plazma mozgasa (PC: hullam, sebesseg, feny, szinintenzitas, vastagsag). */
data class PlasmaFx(val wave: Float = 4f, val speed: Float = 20f, val glow: Float = 32f, val intensity: Float = 100f, val thickness: Float = 4f)

/** Egy sav teljes kinezete a beallitasokbol: fo szinek, a kozep alatti (− / bal) szinek, mozgas. */
data class PlasmaLook(val colors: List<Color>, val alt: List<Color>? = null, val fx: PlasmaFx = PlasmaFx())

fun plasmaLookOf(p: hu.ompolytecso.android.data.PlasmaProfile, mainDir: String = "main", altDir: String? = null): PlasmaLook {
    fun cols(dir: String) = (p.schemes[dir] ?: p.schemes.values.first()).active().map {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrDefault(Pc.PlasmaCyan)
    }
    return PlasmaLook(cols(mainDir), altDir?.let { cols(it) },
        PlasmaFx(p.wave.toFloat(), p.speed.toFloat(), p.glow.toFloat(), p.intensity.toFloat(), p.thickness.toFloat()))
}

enum class PcScale { Quarters, Tempo, Center }

/**
 * Prime-sapkas csuszka a PC szerint: sullyesztett 8px-es sin, osztas (hosszu negyedeknel,
 * rovid nyolcadoknal / tempon 8%-onkent es 4%-onkent, rezszinu nullaval), benne a plazma,
 * hot cue-jelek, hurok-sav es a sapka szines plazmamaggal.
 */
@Composable
fun PcSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    colors: List<Color> = listOf(Pc.PlasmaCyan),
    look: PlasmaLook? = null,
    scale: PcScale = PcScale.Quarters,
    centered: Boolean = false,
    marks: List<Float> = emptyList(),
    mainCue: Float? = null,
    loop: Pair<Float, Float>? = null,
    enabled: Boolean = true,
    vertical: Boolean = false,
    thumb: PcThumb = PcThumb.Ring,
    onDoubleTap: (() -> Unit)? = null,
    onFinished: () -> Unit = {}
) {
    val cur by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val finished by rememberUpdatedState(onFinished)
    val en by rememberUpdatedState(enabled)
    val rng by rememberUpdatedState(range)
    val dbl by rememberUpdatedState(onDoubleTap)
    val plasma = rememberPlasma()
    val time = plasmaTime(enabled)
    fun toValue(pos: Float, len: Float, thumb: Float): Float {
        val f = ((pos - thumb / 2) / (len - thumb)).coerceIn(0f, 1f)
        val v = if (vertical) 1f - f else f
        return rng.start + v * (rng.endInclusive - rng.start)
    }
    Canvas(
        modifier
            .then(if (vertical) Modifier.width(26.dp) else Modifier.height(26.dp))
            .pointerInput(vertical, thumb) {
                val th = (if (thumb == PcThumb.Ring) 22.dp else 20.dp).toPx()
                detectTapGestures(onDoubleTap = if (dbl == null) null else { _ -> if (en) { dbl?.invoke(); finished() } }, onTap = { o ->
                    if (en) { change(toValue(if (vertical) o.y else o.x, (if (vertical) size.height else size.width).toFloat(), th)); finished() }
                })
            }
            .pointerInput(vertical, thumb) {
                val th = (if (thumb == PcThumb.Ring) 22.dp else 20.dp).toPx()
                detectDragGestures(
                    onDragEnd = { if (en) finished() },
                    onDragCancel = { if (en) finished() }
                ) { ch, _ ->
                    if (en) change(toValue(if (vertical) ch.position.y else ch.position.x, (if (vertical) size.height else size.width).toFloat(), th))
                }
            }
    ) {
        // A fuggoleges valtozatot elforgatott vizszintesrol rajzoljuk
        val w = if (vertical) size.height else size.width
        val h = if (vertical) size.width else size.height
        val draw: DrawScope.() -> Unit = {
            val thumbW = (if (thumb == PcThumb.Ring) 22.dp else 20.dp).toPx()
            val thumbH = 22.dp.toPx()
            val y = h / 2
            val trackH = 8.dp.toPx()
            val x0 = thumbW / 2
            val len = (w - thumbW).coerceAtLeast(1f)
            val span = rng.endInclusive - rng.start
            fun xOf(v: Float) = x0 + ((v - rng.start) / span).coerceIn(0f, 1f) * len
            fun xFrac(f: Float) = x0 + f.coerceIn(0f, 1f) * len
            // sin
            val cr = CornerRadius(trackH / 2)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF0B0D0E), Color(0xFF161A1C)), startY = y - trackH / 2, endY = y + trackH / 2),
                Offset(x0 - 3.dp.toPx(), y - trackH / 2), Size(len + 6.dp.toPx(), trackH), cr)
            drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.9f), Color.Transparent), startY = y - trackH / 2, endY = y),
                Offset(x0 - 3.dp.toPx(), y - trackH / 2), Size(len + 6.dp.toPx(), trackH), cr)
            drawLine(Color.White.copy(alpha = 0.05f), Offset(x0, y + trackH / 2 - 0.5f), Offset(x0 + len, y + trackH / 2 - 0.5f), 1f)
            // osztas
            val tick = Color(0xFFE2ECF1)
            when (scale) {
                PcScale.Quarters, PcScale.Center -> for (i in 0..8) {
                    val x = xFrac(i / 8f)
                    if (i % 2 == 0) drawLine(tick.copy(alpha = 0.5f), Offset(x, y - trackH / 2), Offset(x, y + trackH / 2), 1f)
                    else drawLine(tick.copy(alpha = 0.28f), Offset(x, y - 2.dp.toPx()), Offset(x, y + 2.dp.toPx()), 1f)
                }
                PcScale.Tempo -> {
                    val r = rng.endInclusive
                    var p = -r
                    var k = 0
                    val stepP = 4f
                    p = -(kotlin.math.floor(r / stepP) * stepP)
                    while (p <= r + 0.001f) {
                        val x = xOf(p)
                        k = kotlin.math.round(p / stepP).toInt()
                        if (k % 2 == 0) drawLine(tick.copy(alpha = 0.5f), Offset(x, y - trackH / 2), Offset(x, y + trackH / 2), 1f)
                        else drawLine(tick.copy(alpha = 0.28f), Offset(x, y - 2.dp.toPx()), Offset(x, y + 2.dp.toPx()), 1f)
                        p += stepP
                    }
                }
            }
            if (scale == PcScale.Tempo || scale == PcScale.Center) {
                drawLine(Pc.Copper, Offset(xFrac(0.5f), y - trackH / 2), Offset(xFrac(0.5f), y + trackH / 2), 2.dp.toPx())
            }
            // hurok-sav
            loop?.let { (a, b) ->
                drawRect(Pc.LedGreen.copy(alpha = 0.18f), Offset(xFrac(a), y - trackH / 2), Size(xFrac(b) - xFrac(a), trackH))
                drawLine(Pc.LedGreen, Offset(xFrac(a), y - trackH / 2 - 2.dp.toPx()), Offset(xFrac(a), y + trackH / 2 + 2.dp.toPx()), 1.5f)
                drawLine(Pc.LedGreen, Offset(xFrac(b), y - trackH / 2 - 2.dp.toPx()), Offset(xFrac(b), y + trackH / 2 + 2.dp.toPx()), 1.5f)
            }
            val tx = xOf(cur)
            // plazma
            if (en) {
                val from = if (centered) xFrac(0.5f) else x0
                val full = if (centered) (if (tx >= from) x0 + len else x0) else x0 + len
                clipRect(0f, 0f, w, h) {
                    val below = centered && tx < from
                    val cs = look?.let { if (below) (it.alt ?: it.colors) else it.colors } ?: colors
                    val fx = look?.fx ?: PlasmaFx()
                    plasmaBeam(plasma, from, tx, full, y, h, time.value, cs, fx.glow, fx.thickness, fx.wave, fx.speed, fx.intensity)
                }
            }
            // hot cue-jelek
            for (m in marks) {
                val x = xFrac(m)
                drawRect(Color(0xFFF0C85A).copy(alpha = 0.35f), Offset(x - 2.dp.toPx(), y - 5.dp.toPx()), Size(4.dp.toPx(), 10.dp.toPx()))
                drawRoundRect(Color(0xFFF0C85A), Offset(x - 1.dp.toPx(), y - 4.dp.toPx()), Size(2.dp.toPx(), 8.dp.toPx()), CornerRadius(2.dp.toPx()))
            }
            mainCue?.let {
                val x = xFrac(it)
                drawRoundRect(Color(0xFFFFE7A0), Offset(x - 1.dp.toPx(), y - 6.dp.toPx()), Size(2.dp.toPx(), 12.dp.toPx()), CornerRadius(2.dp.toPx()))
            }
            // sapka a PC szerint
            val l = tx - thumbW / 2
            val t = y - thumbH / 2
            val ccr = CornerRadius(3.dp.toPx())
            drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(l, t + 3.dp.toPx()), Size(thumbW, thumbH), ccr)
            if (thumb == PcThumb.Ring) {
                // Ureges negyzetgyuru: 5px-es fem perem, a 12px-es nyilason at latszik a plazma vege.
                val rim = 5.dp.toPx()
                val ring = Path().apply {
                    fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                    addRoundRect(RoundRect(l, t, l + thumbW, t + thumbH, ccr))
                    addRect(androidx.compose.ui.geometry.Rect(l + rim, t + rim, l + thumbW - rim, t + thumbH - rim))
                }
                clipPath(ring) {
                    // felso / also perem: fuggoleges atmenet, bal / jobb: vizszintes
                    drawRect(Brush.verticalGradient(0f to Color(0xFF50565B), .25f to Color(0xFF34393D), .68f to Color(0xFF202427), 1f to Color(0xFF111416),
                        startY = t, endY = t + rim), Offset(l, t), Size(thumbW, rim))
                    drawRect(Brush.verticalGradient(0f to Color(0xFF34393D), .48f to Color(0xFF202427), 1f to Color(0xFF101315),
                        startY = t + thumbH - rim, endY = t + thumbH), Offset(l, t + thumbH - rim), Size(thumbW, rim))
                    drawRect(Brush.horizontalGradient(0f to Color(0xFF454B50), .55f to Color(0xFF292E32), 1f to Color(0xFF171A1D),
                        startX = l, endX = l + rim), Offset(l, t + rim), Size(rim, thumbH - 2 * rim))
                    drawRect(Brush.horizontalGradient(0f to Color(0xFF171A1D), .45f to Color(0xFF292E32), 1f to Color(0xFF454B50),
                        startX = l + thumbW - rim, endX = l + thumbW), Offset(l + thumbW - rim, t + rim), Size(rim, thumbH - 2 * rim))
                    // mely nyilas: sotet belso el
                    val k = Color.Black.copy(alpha = 0.72f)
                    drawRect(k, Offset(l + rim, t + rim - 1.dp.toPx()), Size(thumbW - 2 * rim, 1.dp.toPx()))
                    drawRect(k, Offset(l + rim, t + thumbH - rim), Size(thumbW - 2 * rim, 1.dp.toPx()))
                    drawRect(k, Offset(l + rim - 1.dp.toPx(), t + rim), Size(1.dp.toPx(), thumbH - 2 * rim))
                    drawRect(k, Offset(l + thumbW - rim, t + rim), Size(1.dp.toPx(), thumbH - 2 * rim))
                    drawLine(Color.White.copy(alpha = 0.2f), Offset(l + 2f, t + 0.5f), Offset(l + thumbW - 2f, t + 0.5f), 1f)
                }
                drawRoundRect(Color(0xFF0B0E10), Offset(l, t), Size(thumbW, thumbH), ccr, style = Stroke(1f))
                // feher mutato csak a felso es also szaron
                val pw = 2.dp.toPx()
                drawRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFCFD6DA)), startY = t, endY = t + rim),
                    Offset(tx - pw / 2, t), Size(pw, rim))
                drawRect(Brush.verticalGradient(listOf(Color(0xFFCFD6DA), Color.White), startY = t + thumbH - rim, endY = t + thumbH),
                    Offset(tx - pw / 2, t + thumbH - rim), Size(pw, rim))
            } else {
                // Tomor sapka (tempo, crossfader): femes atmenet, finom bordazat, feher kozepvonal a kozepso 70%-ban
                drawRoundRect(Brush.verticalGradient(0f to Color(0xFF444D53), .44f to Color(0xFF2A3135), .56f to Color(0xFF171C1F), 1f to Color(0xFF333A3F),
                    startY = t, endY = t + thumbH), Offset(l, t), Size(thumbW, thumbH), ccr)
                var sx = l
                while (sx < l + thumbW) {
                    drawLine(Color.White.copy(alpha = 0.07f), Offset(sx + 0.5f, t + 1f), Offset(sx + 0.5f, t + thumbH - 1f), 1f)
                    sx += 3.dp.toPx()
                }
                drawLine(Color.White.copy(alpha = 0.28f), Offset(l + 2f, t + 0.5f), Offset(l + thumbW - 2f, t + 0.5f), 1f)
                drawRoundRect(Color.Black.copy(alpha = 0.75f), Offset(l, t), Size(thumbW, thumbH), ccr, style = Stroke(1f))
                drawLine(Color.White.copy(alpha = 0.9f), Offset(tx, t + thumbH * 0.15f), Offset(tx, t + thumbH * 0.85f), 2.dp.toPx())
            }
        }
        if (vertical) {
            // 90 fokkal elforgatva: a vizszintes x tengely lefele mutat, a "fent = 1" miatt tukrozve
            withTransformRotate(this, w, h, draw)
        } else draw()
    }
}

/** Fuggoleges rajz: a vizszintes rajzot -90 fokkal elforgatjuk (bal = lent). */
private fun withTransformRotate(scope: DrawScope, w: Float, h: Float, draw: DrawScope.() -> Unit) {
    with(scope) {
        withTransform({
            translate(0f, w)
            rotate(-90f, Offset.Zero)
        }) { draw() }
    }
}

/**
 * EQ-gomb a PC szerint: sotet, fenyes kupola feher mutatoval, felette pottyel a nulla,
 * alul balra "−", jobbra "+". -24..+6 dB, a 0 dB felfele all. Dupla koppintas: 0 dB.
 */
@Composable
fun PcKnob(label: String, value: Float, onChange: (Float) -> Unit, knob: Dp = 30.dp) {
    val cur by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(knob + 12.dp, knob + 8.dp)
                .pointerInput(Unit) { detectDragGestures { _, d -> change((cur + (d.x - d.y) / 6f).coerceIn(-24f, 6f)) } }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { change(0f) }) }
        ) {
            val r = knob.toPx() / 2
            val c = Offset(size.width / 2, 4.dp.toPx() + r)
            // nulla-potty
            drawCircle(Color(0xFFDDE3E6), 1.3.dp.toPx(), Offset(c.x, c.y - r - 3.dp.toPx()))
            // arnyek
            drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent), center = c + Offset(1.dp.toPx(), 3.dp.toPx()), radius = r * 1.25f),
                r * 1.25f, c + Offset(1.dp.toPx(), 3.dp.toPx()))
            // kupola
            drawCircle(Color(0xFF0A0B0C), r, c)
            drawCircle(Brush.radialGradient(
                0f to Color(0xFF7A8084), 0.35f to Color(0xFF3B4044), 0.75f to Color(0xFF1C1F22), 1f to Color(0xFF111315),
                center = Offset(c.x - r * 0.3f, c.y - r * 0.4f), radius = r * 1.3f
            ), r * 0.94f, c)
            drawArc(Color.White.copy(alpha = 0.25f), 200f, 120f, false, c - Offset(r * 0.9f, r * 0.9f), Size(r * 1.8f, r * 1.8f), style = Stroke(1f))
            // mutato: -24..+6 dB -> 0 dB felfele (-90 fok), a skala ket vege -225 / +45 fok
            val a = if (cur <= 0f) -90f - (cur / -24f) * 135f else -90f + (cur / 6f) * 135f
            val rad = Math.toRadians(a.toDouble())
            drawLine(Color.White, c + Offset((r * 0.2f * cos(rad)).toFloat(), (r * 0.2f * sin(rad)).toFloat()),
                c + Offset((r * 0.72f * cos(rad)).toFloat(), (r * 0.72f * sin(rad)).toFloat()), 2.dp.toPx(), cap = StrokeCap.Round)
            // − es +
            val yy = c.y + r * 0.9f
            val m = Color(0xFFB9C2C6)
            drawLine(m, Offset(c.x - r - 4.dp.toPx(), yy), Offset(c.x - r - 1.dp.toPx(), yy), 1.2f)
            drawLine(m, Offset(c.x + r + 1.dp.toPx(), yy), Offset(c.x + r + 5.dp.toPx(), yy), 1.2f)
            drawLine(m, Offset(c.x + r + 3.dp.toPx(), yy - 2.dp.toPx()), Offset(c.x + r + 3.dp.toPx(), yy + 2.dp.toPx()), 1.2f)
        }
        Text(label, color = Color(0xFFE6ECEE), fontSize = 8.sp, fontFamily = PcMono, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
    }
}

val Dseg14 = FontFamily(Font(R.font.dseg14_bold, FontWeight.Bold))

/**
 * EQ-gomb egyetlen rajzfeluleten, a kapott helyet kitoltve: felul a nulla-potty, kozepen a
 * gomb, mellette alul "−" / "+", legalul a felirat. Igy keskeny, alacsony oszlopban sem csuszik szet.
 */
@Composable
fun PcKnobCell(label: String, value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, inline: Boolean = false) {
    val cur by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val tm = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(
        modifier
            .pointerInput(Unit) { detectDragGestures { _, d -> change((cur + (d.x - d.y) / 6f).coerceIn(-24f, 6f)) } }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { change(0f) }) }
    ) {
        val lbl = tm.measure(label, androidx.compose.ui.text.TextStyle(
            color = Color(0xFFE6ECEE), fontSize = if (inline) 6.5.sp else 8.sp, fontFamily = PcMono, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp))
        val labelH = lbl.size.height.toFloat()
        val dotGap = 4.dp.toPx()
        val r: Float
        val c: Offset
        if (inline) {
            // alacsony sav: felirat balra, gomb mellette (a nulla-potty fole fer)
            val avail = size.height - dotGap - 1.dp.toPx()
            r = minOf(avail / 2, (size.width - lbl.size.width - 14.dp.toPx()) / 2, 10.dp.toPx()).coerceAtLeast(4.dp.toPx())
            val total = lbl.size.width + 4.dp.toPx() + 2 * r + 6.dp.toPx()
            val x0 = (size.width - total) / 2
            c = Offset(x0 + lbl.size.width + 4.dp.toPx() + 6.dp.toPx() / 2 + r, dotGap + (avail - 2 * r) / 2 + r)
        } else {
            val avail = size.height - labelH - dotGap - 2.dp.toPx()
            r = minOf(avail / 2, size.width / 2 - 7.dp.toPx(), 15.dp.toPx()).coerceAtLeast(4.dp.toPx())
            c = Offset(size.width / 2, dotGap + (avail - 2 * r) / 2 + r)
        }
        drawCircle(Color(0xFFDDE3E6), 1.2.dp.toPx(), Offset(c.x, c.y - r - 2.5.dp.toPx()))
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent),
            center = c + Offset(0f, 2.dp.toPx()), radius = r * 1.25f), r * 1.25f, c + Offset(0f, 2.dp.toPx()))
        drawCircle(Color(0xFF0A0B0C), r, c)
        drawCircle(Brush.radialGradient(
            0f to Color(0xFF7A8084), 0.35f to Color(0xFF3B4044), 0.75f to Color(0xFF1C1F22), 1f to Color(0xFF111315),
            center = Offset(c.x - r * 0.3f, c.y - r * 0.4f), radius = r * 1.3f
        ), r * 0.94f, c)
        drawArc(Color.White.copy(alpha = 0.25f), 200f, 120f, false, c - Offset(r * 0.9f, r * 0.9f), Size(r * 1.8f, r * 1.8f), style = Stroke(1f))
        val v = cur
        val a = if (v <= 0f) -90f - (v / -24f) * 135f else -90f + (v / 6f) * 135f
        val rad = Math.toRadians(a.toDouble())
        drawLine(Color.White, c + Offset((r * 0.2f * cos(rad)).toFloat(), (r * 0.2f * sin(rad)).toFloat()),
            c + Offset((r * 0.72f * cos(rad)).toFloat(), (r * 0.72f * sin(rad)).toFloat()), 2.dp.toPx(), cap = StrokeCap.Round)
        val yy = c.y + r * 0.85f
        val m = Color(0xFFB9C2C6)
        drawLine(m, Offset(c.x - r - 5.dp.toPx(), yy), Offset(c.x - r - 2.dp.toPx(), yy), 1.2f)
        drawLine(m, Offset(c.x + r + 2.dp.toPx(), yy), Offset(c.x + r + 5.dp.toPx(), yy), 1.2f)
        drawLine(m, Offset(c.x + r + 3.5.dp.toPx(), yy - 1.5.dp.toPx()), Offset(c.x + r + 3.5.dp.toPx(), yy + 1.5.dp.toPx()), 1.2f)
        if (inline) drawText(lbl, topLeft = Offset(c.x - r - 7.dp.toPx() - lbl.size.width, c.y - labelH / 2))
        else drawText(lbl, topLeft = Offset((size.width - lbl.size.width) / 2, size.height - labelH))
    }
}


/** LED-potty fenyudvar nelkul: bekapcsolva a sajat szinevel, kikapcsolva piros vagy sotet. */
private fun DrawScope.drawLed(on: Boolean, offRed: Boolean, ledColor: Color) {
    // egyszeru LED-potty, fenyudvar nelkul (nem maszik ra a betukre)
    val r = size.minDimension / 2.4f
    when {
        on -> { drawCircle(ledColor, r); drawCircle(Color.White.copy(alpha = 0.45f), r * 0.4f, center.copy(x = center.x - r * 0.3f, y = center.y - r * 0.3f)) }
        offRed -> drawCircle(Pc.LedRed.copy(alpha = 0.85f), r)
        else -> { drawCircle(Color(0xFF1D2426), r); drawCircle(Color.White.copy(alpha = 0.07f), r, style = Stroke(1f)) }
    }
}

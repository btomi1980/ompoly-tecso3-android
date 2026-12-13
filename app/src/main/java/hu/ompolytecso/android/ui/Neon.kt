package hu.ompolytecso.android.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.ompolytecso.android.R

private val RingNeon = Color(0xFF69FF45)   // .brand-mark --neon
private val TitleNeon = Color(0xFF39FF14)  // .neon-flicker --nf-color

/**
 * A PC-s kameleon-jel: a neon kor 1,5 mp alatt "kirajzolodik" (neon-ring-draw),
 * utana 3,6 mp-es ciklusban idonkent megvibral (neon-flicker: 16%, 18%, 49% -> 0.4).
 */
@Composable
fun NeonBrandMark(size: Dp = 50.dp) {
    val draw = remember { Animatable(0f) }
    LaunchedEffect(Unit) { draw.animateTo(1f, tween(1500, easing = LinearOutSlowInEasing)) }

    val flicker by rememberInfiniteTransition(label = "ring").animateFloat(
        initialValue = 1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 3600
                1f at 0; 1f at 540; 0.4f at 576; 1f at 612; 0.4f at 648; 1f at 684
                1f at 1728; 0.4f at 1764; 1f at 1800; 1f at 3600
            },
            RepeatMode.Restart
        ),
        label = "ringFlicker"
    )
    val alpha = if (draw.value < 1f) 1f else flicker

    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(OmpolyColors.BrandBg),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.brand_chameleon),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().padding(2.dp).clip(CircleShape)
        )
        Canvas(Modifier.fillMaxSize()) {
            val unit = this.size.minDimension / 44f          // SVG viewBox 44, r = 19
            val r = 19f * unit
            val tl = Offset(center.x - r, center.y - r)
            val arc = Size(r * 2, r * 2)
            val sweep = 360f * draw.value
            drawIntoCanvas { canvas ->
                // ring-glow: elmosott neon hal, harom retegben (3, 8, 15 px drop-shadow)
                for ((blur, a) in listOf(15f to 0.55f, 8f to 0.8f, 3f to 0.95f)) {
                    val p = Paint().apply {
                        style = PaintingStyle.Stroke
                        strokeWidth = 3.4f * unit
                        strokeCap = StrokeCap.Round
                        color = RingNeon.copy(alpha = a * alpha)
                    }
                    p.asFrameworkPaint().maskFilter = BlurMaskFilter(blur * unit / 2f + 1f, BlurMaskFilter.Blur.NORMAL)
                    canvas.drawArc(tl.x, tl.y, tl.x + arc.width, tl.y + arc.height, 0f, sweep, false, p)
                }
            }
            // ring-core: vekony, feher fele kevert mag
            drawArc(
                color = lerp(RingNeon, Color.White, 0.6f).copy(alpha = alpha),
                startAngle = 0f, sweepAngle = sweep, useCenter = false,
                topLeft = tl, size = arc,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.3f * unit, cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * "Ompoly-Tecso(TM) 3." neon felirat: 4 egymasra tett zold fenyudvar (4, 11, 22, 44 px),
 * 4,2 mp-es ciklusban hibas csokent kihuny (20–22%, 24–25%, 55–57%).
 */
@Composable
fun NeonTitle(text: String, fontSize: Int = 16) {
    val phase by rememberInfiniteTransition(label = "title").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "titlePhase"
    )
    val off = phase in 0.20f..0.22f || phase in 0.24f..0.25f || phase in 0.55f..0.57f
    val density = LocalDensity.current
    val base = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.ExtraBold, fontSize = fontSize.sp,
        letterSpacing = (-0.3).sp
    )
    Box {
        if (off) {
            Text(text, style = base.copy(color = Color(0xFF8A8893)), maxLines = 1, softWrap = false)
        } else {
            for (blurDp in listOf(44f, 22f, 11f, 4f)) {
                val px = with(density) { blurDp.dp.toPx() }
                Text(
                    text,
                    style = base.copy(color = Color.White, shadow = Shadow(TitleNeon, blurRadius = px)),
                    maxLines = 1, softWrap = false
                )
            }
        }
    }
}

@Suppress("unused")
private fun Color.argb() = toArgb()

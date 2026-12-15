package hu.ompolytecso.android.ui

import hu.ompolytecso.android.i18n.tr

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import hu.ompolytecso.android.BuildConfig
import hu.ompolytecso.android.R
import kotlin.random.Random

/*
 * Credits a PC-s ablak mintajara (src/renderer/credits): regi jatekok vegefelirata,
 * alulrol felfele halado szoveg, a vegen elolrol; csillagmezo, elhalvanyulo szelek,
 * DOTT-betus, korvonalas cimek szereplonkent mas szinnel, es a Monkey Island zeneje.
 * Az Androidon: ujjal huzhato, koppintasra megall / indul, linkre koppintva megnyilik.
 */

private val Dott = FontFamily(Font(R.font.dott))
private val CBg = Color(0xFF06100C)
private val CText = Color(0xFFF3F7E9)
private val CMuted = Color(0xFF9FB39A)
private val CAccent = Color(0xFFB8ED55)
private val SectionColors = listOf(
    Color(0xFFFF8AD8), Color(0xFF7FE36B), Color(0xFFC792FF), Color(0xFFFFE14D), Color(0xFF6CC8FF), Color(0xFFFF9B5C)
)

private data class CreditItem(
    val name: String, val url: String? = null, val by: String? = null,
    val license: String? = null, val note: String? = null
)
private data class CreditSection(val title: String, val items: List<CreditItem>)

private val SECTIONS = listOf(
    CreditSection("Az androidos változat", listOf(
        CreditItem("Ompoly-Tecső 3 Android", by = "Boros Tamás ötlete, terve és ellenőrzése alapján",
            note = "A PC-s program főoldala és az eXpert miXer bakelit-része, telefonra átültetve")
    )),
    CreditSection("Főoldal – Lombkorona", listOf(
        CreditItem("YouTube-kereső és stream", note = "Videó és hang együtt, darabolt letöltéssel, hogy ne akadjon"),
        CreditItem("MP3 és MP4 letöltés", note = "MP3 128–320 kbps, borítóval és címkékkel · MP4 akár 4K-ig"),
        CreditItem("Csendes mód és frissítések", note = "Lejátszás alatt nem pittyegnek más alkalmazások · új változat az alkalmazásból")
    )),
    CreditSection("Expert Jam", listOf(
        CreditItem("Két bakelit-deck automixszel", note = "BPM- és hangnem-illesztés, hangerő-kiegyenlítés, átvezetés"),
        CreditItem("Bakelitek, lemezjátszó, stúdiófények", by = "Ompoly-Tecső 3 (PC) · eXpert miXer"),
        CreditItem("Plazmafény és pontmátrix-kijelző", by = "Ompoly-Tecső 3 (PC) · eXpert miXer",
            note = "A PC-s fényeffekt és betűkészlet androidra átírva"),
        CreditItem("Szkreccs: Feszes · Ringó · Fürge", by = "Ompoly-Tecső 3 (PC) · eXpert miXer",
            note = "A PC-s tányér- és slipmat-modell androidra átírva"),
        CreditItem("Ütemkeresés és ütemrács", by = "Ompoly-Tecső 3 (PC) · eXpert miXer",
            note = "Tempó és az első ütés helye – ehhez igazodik a loop, a slicer, az FX és az átvezetés"),
        CreditItem("SLICER · LOOP · JUMP · CUE-HOT · FX", by = "Ompoly-Tecső 3 (PC) · eXpert miXer",
            note = "12 effekt a PC-s görbék szerint, DEPTH-szel"),
        CreditItem("Lemezfeltétel, lemezelnyelő rés, robotkar", by = "Ompoly-Tecső 3 Android",
            note = "Az androidos változat saját animációi"),
        CreditItem("Freeverb", by = "Jezar (Dreampoint)", license = "közkincs",
            note = "A REVERB effekt alapja, egyszerűsítve")
    )),
    CreditSection("A Credits zenéje", listOf(
        CreditItem("The Secret of Monkey Island – The Carnival", by = "Michael Z. Land · © 1990 LucasArts",
            note = "General MIDI átirat: Quest Studios")
    )),
    CreditSection("Hangtár és kikeverés", listOf(
        CreditItem("GeneralUser GS", "https://github.com/mrbumpy409/GeneralUser-GS", "S. Christian Collins", "GeneralUser GS License v2.0"),
        CreditItem("spessasynth_core", "https://github.com/spessasus/spessasynth_core", "spessasus", "Apache-2.0",
            note = "A Credits zenéjének kikeveréséhez")
    )),
    CreditSection("YouTube és letöltés", listOf(
        CreditItem("NewPipe Extractor", "https://github.com/TeamNewPipe/NewPipeExtractor", "Team NewPipe", "GPLv3"),
        CreditItem("OkHttp", "https://square.github.io/okhttp/", "Square, Inc.", "Apache-2.0"),
        CreditItem("LAME 3.100", "https://lame.sourceforge.io", "The LAME Project", "LGPL-2.0+",
            note = "MP3-kódolás · a LAME forrása a huzongyao/AndroidLameEncoder csomagolásából, saját JNI-réteggel")
    )),
    CreditSection("Lejátszás és átalakítás", listOf(
        CreditItem("AndroidX Media3 · ExoPlayer", "https://developer.android.com/media/media3", "Google", "Apache-2.0"),
        CreditItem("Media3 Session · Transformer · Muxer", "https://developer.android.com/media/media3", "Google", "Apache-2.0"),
        CreditItem("WorkManager", "https://developer.android.com/topic/libraries/architecture/workmanager", "Google", "Apache-2.0")
    )),
    CreditSection("Felület", listOf(
        CreditItem("Jetpack Compose · AndroidX", "https://developer.android.com/jetpack/compose", "Google", "Apache-2.0"),
        CreditItem("Kotlin · kotlinx.coroutines", "https://kotlinlang.org", "JetBrains", "Apache-2.0"),
        CreditItem("Coil", "https://coil-kt.github.io/coil/", "Coil Contributors", "Apache-2.0"),
        CreditItem("Material Icons", "https://fonts.google.com/icons", "Google", "Apache-2.0"),
        CreditItem("Inter", "https://rsms.me/inter/", "Rasmus Andersson", "SIL Open Font License 1.1"),
        CreditItem("DSEG", "https://www.keshikan.net/fonts-e.html", "keshikan", "SIL Open Font License 1.1"),
        CreditItem("Day Of The Tentacle betűtípus", by = "Jenny Barck (1997)", license = "Freeware, nem kereskedelmi",
            note = "A Credits címsorainak betűje")
    )),
    CreditSection("Fordítás és kiadás", listOf(
        CreditItem("GitHub Actions", "https://github.com/features/actions", "GitHub", note = "A változatok fordítása"),
        CreditItem("Gradle · Android NDK · CMake", "https://developer.android.com/ndk", "Gradle Inc. · Google · Kitware", "Apache-2.0 · BSD"),
        CreditItem("Kiadás és frissítések", "https://ompolytecso.hu", "ompolytecso.hu", note = "A kiadott változat innen töltődik le és frissül")
    )),
    CreditSection("Támogatás", listOf(
        CreditItem("Stripe", "https://stripe.com", "Stripe, Inc.",
            note = "A támogatás fizetése a Stripe rendszerén át · a Stripe név és logó a Stripe, Inc. védjegye")
    ))
)

@Composable
fun CreditsScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current

    // Zene: vegtelenitve, 2,5 mp-es felusztatassal
    DisposableEffect(Unit) {
        val p = ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri("android.resource://${ctx.packageName}/${R.raw.credits_music}"))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            prepare()
            play()
        }
        val fade = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2500
            addUpdateListener { p.volume = it.animatedValue as Float }
            start()
        }
        onDispose { fade.cancel(); p.release() }
    }

    var viewH by remember { mutableIntStateOf(0) }
    var trackH by remember { mutableIntStateOf(0) }
    var offset by remember { mutableFloatStateOf(Float.NaN) }
    var paused by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val speed = 42f * ctx.resources.displayMetrics.density   // a PC 42 px/mp-e

    LaunchedEffect(viewH) {
        if (viewH == 0) return@LaunchedEffect
        if (offset.isNaN()) offset = viewH * 0.82f
        var last = 0L
        while (true) withFrameNanos { n ->
            val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(0.1f)
            last = n
            if (!paused && !dragging) offset -= speed * dt
            if (trackH > 0 && offset < -trackH) offset = viewH.toFloat()
            if (offset > viewH) offset = viewH.toFloat()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(CBg)
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(Color(0x38438E4E), Color.Transparent),
                    center = Offset(size.width / 2, size.height * 1.2f), radius = maxOf(size.width, size.height) * 0.75f))
                drawRect(Brush.radialGradient(listOf(Color(0x14B8ED55), Color.Transparent),
                    center = Offset(size.width / 2, -size.height * 0.2f), radius = maxOf(size.width, size.height) * 0.6f))
            }
            .pointerInput(Unit) { detectTapGestures { } } // a mogotte levo feluletet ne erje el az erintes
    ) {
        Stars()
        // gorgo felirat, felul es alul elhalvanyulo szellel
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { viewH = it.height }
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val fade = 120.dp.toPx() / size.height
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent, fade to Color.Black, 1f - fade to Color.Black, 1f to Color.Transparent
                        ), blendMode = BlendMode.DstIn
                    )
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false }
                    ) { _, dy -> offset += dy }
                }
                .pointerInput(Unit) { detectTapGestures { paused = !paused } }
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    // a felirat sokkal hosszabb a kepernyonel: ne vagja le a doboz magassaga
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .graphicsLayer { translationY = if (offset.isNaN()) 10000f else offset }
                    .onSizeChanged { trackH = it.height }
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CreditsBody { url -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
            }
        }
        // bezaras
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(12.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF2A2F2B), Color(0xFF121614))))
                .border(1.dp, Color(0x73F0C27A), CircleShape)
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Close, tr("Bezárás"), tint = Color(0xFFE8C98A), modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun Stars() {
    val stars = remember { List(70) { Triple(Random.nextFloat(), Random.nextFloat(), 3f + Random.nextFloat() * 5f) to Random.nextFloat() * 6f } }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = 0L
        while (true) withFrameNanos { n -> if (start == 0L) start = n; t = (n - start) / 1e9f }
    }
    Canvas(Modifier.fillMaxSize()) {
        for ((p, delay) in stars) {
            val (x, y, period) = p
            val ph = (((t + delay) % period) / period)
            val a = 0.25f + 0.6f * (if (ph < 0.5f) ph * 2 else (1 - ph) * 2)
            drawCircle(Color(0xFFDFF7C0).copy(alpha = a), 1.dp.toPx(), Offset(x * size.width, y * size.height))
        }
    }
}

/** A DOTT-stilus: vastag fekete korvonal, alatta 2px-es arnyek, folotte a szines betu. */
@Composable
private fun DottText(text: String, size: TextUnit, color: Color, letterSpacing: TextUnit = 0.5.sp) {
    val base = TextStyle(fontFamily = Dott, fontSize = size, letterSpacing = letterSpacing, textAlign = TextAlign.Center)
    Box(contentAlignment = Alignment.Center) {
        Text(text, style = base.copy(color = Color.Black,
            drawStyle = Stroke(width = 5f), shadow = Shadow(Color.Black, Offset(4f, 4f), 0f)))
        Text(text, style = base.copy(color = color))
    }
}

@Composable
private fun CreditsBody(open: (String) -> Unit) {
    Image(
        painterResource(R.drawable.credits_logo), null,
        Modifier.size(132.dp).graphicsLayer { shadowElevation = 0f }
    )
    Spacer(Modifier.height(18.dp))
    Box(contentAlignment = Alignment.Center) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.Bottom) {
            DottText("Ompoly Tecső ", 40.sp, Color(0xFFFFE14D))
            Text("3.", color = CAccent, fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 36.sp)
        }
    }
    Text("Android · v${BuildConfig.VERSION_NAME}", color = CMuted, fontSize = 12.sp, letterSpacing = 1.5.sp,
        modifier = Modifier.padding(top = 8.dp))

    Spacer(Modifier.height(90.dp))
    Text(tr("ÖTLET · TERVEZÉS · FEJLESZTÉS"), color = CMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.5.sp)
    Spacer(Modifier.height(8.dp))
    DottText("Boros Tamás", 30.sp, Color(0xFFFF8AD8))

    SECTIONS.forEachIndexed { i, sec ->
        Spacer(Modifier.height(90.dp))
        DottText(tr(sec.title), 22.sp, SectionColors[(i + 1) % SectionColors.size])
        Spacer(Modifier.height(26.dp))
        for (it in sec.items) {
            Column(Modifier.widthIn(max = 520.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    tr(it.name), color = CText, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
                    textAlign = TextAlign.Center,
                    modifier = if (it.url != null) Modifier.clickable { open(it.url) } else Modifier
                )
                it.by?.let { b -> Text(tr(b), color = Color(0xFFD5DFCF), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp)) }
                it.license?.let { l -> Text(tr(l), color = CMuted, fontSize = 11.sp, letterSpacing = 0.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp)) }
                it.note?.let { n -> Text(tr(n), color = CMuted, fontSize = 11.sp, fontStyle = FontStyle.Italic, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp)) }
            }
        }
    }

    Spacer(Modifier.height(110.dp))
    Box(contentAlignment = Alignment.Center) {
        val base = TextStyle(fontFamily = Dott, fontSize = 26.sp, textAlign = TextAlign.Center, lineHeight = 36.sp)
        val txt = buildAnnotatedString {
            append(tr("Köszönet minden alkotónak, aki a munkáját "))
            withStyle(SpanStyle(color = CAccent)) { append(tr("szabadon")) }
            append(tr(" megosztotta"))
        }
        Text(txt, style = base.copy(color = Color.Black, drawStyle = Stroke(5f), shadow = Shadow(Color.Black, Offset(4f, 4f), 0f)))
        Text(txt, style = base.copy(color = CText))
    }
    Text(
        tr("Az Ompoly-Tecső 3 Android szabad szoftver (GPLv3). A felhasznált komponensek licencei a fenti linkeken, illetve a forráskódban olvashatók."),
        color = CMuted, fontSize = 11.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 480.dp).padding(top = 16.dp)
    )
    Spacer(Modifier.height(80.dp))
    DottText(tr("VÉGE"), 36.sp, CAccent, letterSpacing = 10.sp)
    Spacer(Modifier.height(40.dp))
}

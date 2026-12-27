package hu.ompolytecso.android.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import hu.ompolytecso.android.data.SearchHit
import hu.ompolytecso.android.i18n.I18n
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Fekvo mod: a fokepernyo lejatszoval + talalati listaval, ket oszlopban es egy oszlopban,
 * kis es nagy telefonon, tableten, normal es nagy betuvel. Elbukik, ha:
 *  - a lejatszo bezaro X-e nem latszik teljesen,
 *  - a talalati panelnek nem marad hasznalhato hely,
 *  - egy oszlopnal felgorgetes utan a lista nem kapja meg a kepernyot, vagy az X eltunik.
 *
 * Kepek: app/build/outputs/roborazzi/gallery/fekvo/<elrendezes>_<w>x<h>_<betu>.png
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class LandscapeScreenshotTest(
    private val layout: Int,
    private val widthDp: Int,
    private val heightDp: Int,
    private val fontScale: Float
) {
    @get:Rule
    val compose = createComposeRule()

    companion object {
        /** Kis telefon, Galaxy S / Pixel, nagy telefon, tablet (fekve; a rendszersav mar levonva). */
        private val SIZES = listOf(640 to 320, 780 to 360, 892 to 388, 1280 to 760)
        private val FONTS = listOf(1.0f, 1.3f)

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}x{2}_{3}x")
        fun params(): List<Array<Any>> =
            listOf(LANDSCAPE_TWO_COLUMNS, LANDSCAPE_ONE_COLUMN).flatMap { l ->
                SIZES.flatMap { (w, h) -> FONTS.map { f -> arrayOf<Any>(l, w, h, f) } }
            }
    }

    private val hits = List(8) { i ->
        SearchHit("https://www.youtube.com/watch?v=aaaaaaaaa%02d".format(i), "Beatrice - Azok a boldog szép napok ($i)", "magyarmetal", 195, null)
    }

    @Test
    fun landscape() {
        RuntimeEnvironment.setQualifiers("w${widthDp}dp-h${heightDp}dp-land-xxhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        I18n.init(ctx)
        I18n.set("hu")
        // A felso sav a letoltesek szamat a WorkManagerbol olvassa
        try {
            androidx.work.WorkManager.initialize(
                ctx, androidx.work.Configuration.Builder().setExecutor(java.util.concurrent.Executor { it.run() }).build()
            )
        } catch (_: IllegalStateException) { }

        compose.setContent {
            OmpolyTheme {
                Box(Modifier.fillMaxSize().background(OmpolyColors.Background)) {
                    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                        TopBar(onMixerClick = {}, onDownloadsClick = {}, onSettingsClick = {})
                        Spacer(Modifier.height(10.dp))
                        MainBody(
                            landscape = true,
                            layout = layout,
                            hasPlayer = true,
                            playerHeader = { m -> PlayerHeaderCard({}, m) },
                            player = { showHeader, area ->
                                PlayerCard("Beatrice - Azok a boldog szép napok", true, showHeader, area, {}) { mod ->
                                    Box(mod)
                                }
                            }
                        ) {
                            LazyColumn(
                                Modifier.testTag("resultList"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(hits) { ResultCard(it, controller = null, selected = false) }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }

        val name = (if (layout == LANDSCAPE_TWO_COLUMNS) "ket-oszlop" else "egy-oszlop") +
            "_${widthDp}x${heightDp}_${(fontScale * 100).toInt()}"
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/gallery/fekvo/$name.png")

        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val density = compose.onRoot().fetchSemanticsNode().layoutInfo.density.density
        fun closeVisible(where: String) {
            val x = compose.onNodeWithTag("playerClose", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("A bezaro X nem latszik ($name, $where): $x", x.width > 0f && x.top >= root.top && x.bottom <= root.bottom && x.right <= root.right)
        }
        closeVisible("kezdetben")

        val video = compose.onNodeWithTag("playerVideo", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("A video nem latszik ($name): $video", video.height / density >= 80f && video.bottom <= root.bottom)

        val panel = compose.onNodeWithTag("mainPanel", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        if (layout == LANDSCAPE_TWO_COLUMNS) {
            assertTrue("A talalati panel tul kicsi ($name): $panel", panel.height / density >= 150f && panel.bottom <= root.bottom + 1f)
        } else {
            // Felgorgetes: eloszor a lejatszo csuszik fel, a lista kitolti a helyet, az X marad
            compose.onRoot().performTouchInput { swipeUp(startY = bottom - 20f, endY = top + 20f) }
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/gallery/fekvo/${name}_gorgetve.png")
            closeVisible("felgorgetve")
            val p = compose.onNodeWithTag("mainPanel", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("Felgorgetve a lista nem kapja meg a helyet ($name): $p", p.height / density >= 150f && p.bottom <= root.bottom + 1f)
        }
    }
}

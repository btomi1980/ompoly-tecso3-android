package hu.ompolytecso.android.ui

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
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
 * Kepernyo-galeria + kiferes-ellenorzes: a talalati kartyak (normal, "MP3 megvan" +
 * "Tag" gomb, hosszu cim/csatornanev) kulonbozo telefonszelessegeken, betumereteken
 * es nyelveken. Ha egy gomb felirata vagy az "MP3 megvan" cimke nem fer ki, a teszt
 * (es igy a GitHub-forditas) elbukik.
 *
 * Kepek: app/build/outputs/roborazzi/gallery/<nyelv>_<szelesseg>dp_<betu>.png
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ResultCardScreenshotTest(
    private val lang: String,
    private val widthDp: Int,
    private val fontScale: Float
) {
    @get:Rule
    val compose = createComposeRule()

    companion object {
        /** 320: nagyon kicsi; 360: kisebb Samsung A / Redmi; 393: Galaxy S / Pixel; 412: nagy; 600: tablet. */
        private val WIDTHS = listOf(320, 360, 393, 412, 600)
        /** Az Android betumeret-beallitasa: normal ... legnagyobb. */
        private val FONT_SCALES = listOf(1.0f, 1.3f, 1.5f, 2.0f)
        /** Magyar + nemet (hosszu szavak) + angol. */
        private val LANGS = listOf("hu", "de", "en")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}dp_{2}x")
        fun params(): List<Array<Any>> =
            LANGS.flatMap { l -> WIDTHS.flatMap { w -> FONT_SCALES.map { f -> arrayOf<Any>(l, w, f) } } } +
                // Minden tovabbi nyelv a legszukebb esetben (320 dp, nagy betu)
                OTHER_LANGS.map { l -> arrayOf<Any>(l, 320, 1.3f) }

        private val OTHER_LANGS = listOf(
            "fr", "es", "it", "pt", "nl", "pl", "cs", "hr", "sl", "sr", "bg", "ru",
            "el", "tr", "sv", "no", "da", "fi", "et", "lv", "lt"
        )
    }

    private val owned = Uri.parse("content://media/external/audio/media/1")

    @Test
    fun resultCards() {
        RuntimeEnvironment.setQualifiers("w${widthDp}dp-h1000dp-xxhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        I18n.init(ApplicationProvider.getApplicationContext())
        I18n.set(lang)

        compose.setContent {
            OmpolyTheme {
                Column(
                    Modifier.fillMaxWidth().background(OmpolyColors.Background).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResultCard(
                        SearchHit("https://www.youtube.com/watch?v=aaaaaaaaaaa", "Beatrice - Azok a boldog szép napok", "magyarmetal", 195, null),
                        controller = null, selected = false
                    )
                    ResultCard(
                        SearchHit("https://www.youtube.com/watch?v=ryaePVNhb-U", "Azok A Boldog, Szép Napok", "Beatrice - Topic", 202, null),
                        controller = null, selected = true, ownedMp3 = owned
                    )
                    ResultCard(
                        SearchHit(
                            "https://www.youtube.com/watch?v=bbbbbbbbbbb",
                            "Beatrice vs Gene Loves Jezebel - Azok a boldog szép napok-Motion Of Love /Remixed by DJ Dali/",
                            "Nagyfero és a Beatrice Official", 228, null
                        ),
                        controller = null, selected = false, ownedMp3 = owned
                    )
                }
            }
        }

        val pct = (fontScale * 100).toInt()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/gallery/${lang}_${widthDp}dp_${pct}.png")

        // Kiferes 1: a gombfeliratok a legkisebb betuvel is kiferjenek
        val overflow = compose.onAllNodesWithTag("cardButtonLabelOverflow", useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: "?" }
        assertTrue("Nem fer ki ($lang, ${widthDp}dp, ${pct}%): $overflow", overflow.isEmpty())

        // Kiferes 2: az "MP3 megvan" cimke teljes egeszeben a kartyan belul legyen
        val rootRight = compose.onRoot().fetchSemanticsNode().boundsInRoot.right
        compose.onAllNodesWithTag("ownedBadge", useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val b = node.boundsInRoot
            assertTrue("Az 'MP3 megvan' cimke kilog ($lang, ${widthDp}dp, ${pct}%)", b.width > 0f && b.right <= rootRight - 1f)
        }
    }
}

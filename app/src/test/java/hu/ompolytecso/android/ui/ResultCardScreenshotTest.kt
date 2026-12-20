package hu.ompolytecso.android.ui

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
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
            LANGS.flatMap { l -> WIDTHS.flatMap { w -> FONT_SCALES.map { f -> arrayOf<Any>(l, w, f) } } }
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

        // Kiferes: a gombfeliratok es az "MP3 megvan" cimke sehol nem lehet levagva
        for (tag in listOf("cardButtonLabel", "ownedBadge")) {
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
                val results = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
                val r = results.firstOrNull() ?: return@forEach
                // Szelesseg: a felirat vizszintesen nem lehet levagva. (A ▶ jel tartalek
                // betutipusbol jon, magasabb sorral - az fuggolegesen nem hiba.)
                assertTrue(
                    "Nem fer ki ($lang, ${widthDp}dp, ${pct}%): \"${r.layoutInput.text}\"",
                    !r.didOverflowWidth
                )
            }
        }
    }
}

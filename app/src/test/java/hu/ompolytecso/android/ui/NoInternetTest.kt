package hu.ompolytecso.android.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import hu.ompolytecso.android.data.NoInternet
import hu.ompolytecso.android.i18n.I18n
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class NoInternetTest {
    @get:Rule
    val compose = createComposeRule()

    /** A 2026-12-29-i hibajelentes hibai nethianyt jelentenek, a 403 nem. */
    @Test
    fun recognises() {
        assertTrue(NoInternet.causedByOffline(RuntimeException("Source error", java.net.UnknownHostException("www.youtube.com"))))
        assertTrue(NoInternet.causedByOffline(Exception("ERROR: [youtube] x: Unable to download API page: [Errno 7] No address associated with hostname")))
        assertFalse(NoInternet.causedByOffline(java.io.IOException("Response code: 403")))
        assertFalse(NoInternet.causedByOffline(null))
    }

    @Test
    fun card() {
        RuntimeEnvironment.setQualifiers("w320dp-h640dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        I18n.init(ApplicationProvider.getApplicationContext())
        I18n.set("hu")
        NoInternet.show()
        compose.setContent {
            OmpolyTheme {
                Box(Modifier.fillMaxSize().background(OmpolyColors.Background)) {
                    NoInternetCard(Modifier.align(Alignment.BottomCenter).padding(16.dp))
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/gallery/fekvo/uzenet-nincs-internet.png")
        compose.onNodeWithText("Bezárás").performClick()
        assertNull(NoInternet.shownAt.value)
    }
}

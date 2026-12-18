package hu.ompolytecso.android.ui

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import hu.ompolytecso.android.player.PlaybackService

/** Kulso keres a felulet fele (pl. az Expert Jam mediavezerlojere koppintottak). */
object UiNav {
    var openMixer by mutableStateOf(false)
    const val EXTRA_OPEN = "hu.ompolytecso.OPEN"
    const val OPEN_MIXER = "mixer"
}

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private var controller by mutableStateOf<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
            .launch(Manifest.permission.POST_NOTIFICATIONS)
        handleShare(intent)
        handleOpen(intent)
        // (2026-12-18) Nevtelen inditasi jelzes (forgataskor nem ismetlodik)
        if (savedInstanceState == null) {
            lifecycleScope.launch { hu.ompolytecso.android.update.UsagePing.send(this@MainActivity) }
        }
        setContent {
            OmpolyTheme { MainScreen(vm, controller) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
        handleOpen(intent)
    }

    private fun handleOpen(intent: Intent?) {
        if (intent?.getStringExtra(UiNav.EXTRA_OPEN) == UiNav.OPEN_MIXER) UiNav.openMixer = true
    }

    /** Megosztott szöveg: YouTube-link esetén egy kártyán mutatjuk a videót (MainViewModel.search), más szövegre keresünk. */
    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val link = Regex("https?://\\S+").find(text)?.value ?: text
        vm.onQueryChange(link)
        vm.search()
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({ controller = runCatching { future.get() }.getOrNull() }, MoreExecutors.directExecutor())
    }

    override fun onStop() {
        controller?.release()
        controller = null
        super.onStop()
    }
}

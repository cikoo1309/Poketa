package com.poketa.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.poketa.app.proactive.ProactiveNotifier
import com.poketa.app.ui.PoketaApp
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.sound.SoundPlayer
import com.poketa.app.ui.theme.PoketaPalette
import com.poketa.app.ui.theme.PoketaTheme
import com.poketa.app.ui.theme.UiEffects
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val openInsightId = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SoundPlayer.init(applicationContext)
        captureInsightIntent(intent)
        setContent {
            val vm: PoketaViewModel = viewModel()
            val loaded by vm.settingsLoaded.collectAsState()
            val settings by vm.settings.collectAsState()
            val insightId by openInsightId.collectAsState()

            if (!loaded) {
                Box(
                    modifier = Modifier.fillMaxSize().background(PoketaPalette.mint),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = PoketaPalette.limeDeep)
                }
            } else {
                PoketaTheme(
                    effects = UiEffects(
                        soundEnabled = settings.soundEnabled,
                        soundVolume = settings.soundVolume,
                        hapticsEnabled = settings.hapticsEnabled,
                        reducedMotion = settings.reducedMotion
                    )
                ) {
                    PoketaApp(
                        vm = vm,
                        startOnboarding = !settings.onboardingCompleted,
                        openInsightId = insightId,
                        onInsightConsumed = { openInsightId.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureInsightIntent(intent)
    }

    private fun captureInsightIntent(intent: Intent?) {
        val id = intent?.getLongExtra(ProactiveNotifier.EXTRA_INSIGHT_ID, -1L) ?: -1L
        if (id > 0L) openInsightId.value = id
    }
}

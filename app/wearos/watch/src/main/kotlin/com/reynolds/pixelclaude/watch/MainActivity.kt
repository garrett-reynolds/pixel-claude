package com.reynolds.pixelclaude.watch

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalView
import com.reynolds.pixelclaude.chat.AppHidden
import com.reynolds.pixelclaude.chat.AppOpened
import com.reynolds.pixelclaude.chat.AppShown

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only on first creation, not after a configuration change. The Chat itself lives in
        // PixelClaudeApplication, so a new activity continues it.
        if (savedInstanceState == null) openApp(intent)
        setContent {
            val state by viewModel.state.collectAsState()
            // Keeps the screen awake only while an Answer is on its way (90 s at most, set by the Chat logic).
            val view = LocalView.current
            DisposableEffect(state.keepScreenOn) {
                view.keepScreenOn = state.keepScreenOn
                onDispose { view.keepScreenOn = false }
            }
            ChatScreen(
                screen = state.screen,
                onEvent = viewModel::onEvent,
                claimRecognizerLaunch = viewModel::claimRecognizerLaunch,
            )
        }
    }

    /** Back on view (also right after onCreate and on screen wake): an unseen end may wait. */
    override fun onStart() {
        super.onStart()
        viewModel.onEvent(AppShown)
    }

    /** Out of view (screen off, another app, the speech recognizer): the stream carries on. */
    override fun onStop() {
        viewModel.onEvent(AppHidden)
        super.onStop()
    }

    /**
     * The tile or app icon re-launching the running activity (singleTask reuses it): open again,
     * never reset the Chat.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openApp(intent)
    }

    /** Fast start (extra set) and the app icon (no extra) show an unseen end, else Listening; turns are kept. */
    private fun openApp(intent: Intent?) {
        android.util.Log.i(
            "PixelClaude",
            "[DEBUG-t44] openApp startVoice=${intent?.getBooleanExtra(EXTRA_START_VOICE, false)} screen=${viewModel.state.value.screen}",
        )
        viewModel.onEvent(AppOpened(startVoice = intent?.getBooleanExtra(EXTRA_START_VOICE, false) == true))
    }

    companion object {
        const val EXTRA_START_VOICE = "start_voice"
    }
}

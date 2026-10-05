package com.reynolds.pixelclaude.watch

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import com.reynolds.pixelclaude.chat.AppOpened

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only on first creation: a configuration change must not restart the Chat.
        if (savedInstanceState == null) openApp(intent)
        setContent {
            val state by viewModel.state.collectAsState()
            ChatScreen(
                screen = state.screen,
                onEvent = viewModel::onEvent,
                claimRecognizerLaunch = viewModel::claimRecognizerLaunch,
            )
        }
    }

    /** The tile (or adb) re-launching the running activity: open again, never reset the Chat. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openApp(intent)
    }

    /** Fast start (extra set) and the app icon (no extra) both go to Listening; turns are kept. */
    private fun openApp(intent: Intent?) {
        viewModel.onEvent(AppOpened(startVoice = intent?.getBooleanExtra(EXTRA_START_VOICE, false) == true))
    }

    companion object {
        const val EXTRA_START_VOICE = "start_voice"
    }
}

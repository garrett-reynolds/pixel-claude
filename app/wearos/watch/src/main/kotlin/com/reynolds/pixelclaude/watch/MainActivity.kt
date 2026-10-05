package com.reynolds.pixelclaude.watch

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
        if (savedInstanceState == null) viewModel.onEvent(AppOpened())
        setContent {
            val state by viewModel.state.collectAsState()
            ChatScreen(
                screen = state.screen,
                onEvent = viewModel::onEvent,
                claimRecognizerLaunch = viewModel::claimRecognizerLaunch,
            )
        }
    }
}

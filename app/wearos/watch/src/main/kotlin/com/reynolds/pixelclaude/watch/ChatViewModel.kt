package com.reynolds.pixelclaude.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reynolds.pixelclaude.chat.AppHidden
import com.reynolds.pixelclaude.chat.AppShown
import com.reynolds.pixelclaude.chat.ChatEvent
import com.reynolds.pixelclaude.chat.ChatLogic
import com.reynolds.pixelclaude.chat.ChatState
import com.reynolds.pixelclaude.chat.Clock
import com.reynolds.pixelclaude.claude.ClaudeConnection
import kotlinx.coroutines.flow.StateFlow

/** Owns the Chat logic so the Chat and its in-flight stream survive configuration changes. */
class ChatViewModel : ViewModel() {
    private val chat = ChatLogic(
        claude = ClaudeConnection(apiKey = BuildConfig.CLAUDE_API_KEY),
        clock = Clock { System.currentTimeMillis() },
        scope = viewModelScope,
    )

    val state: StateFlow<ChatState> = chat.state

    /**
     * True while a speech recognizer launch for the current Listening screen is out. Kept here
     * rather than in saved UI state: it survives configuration changes (the recognizer result
     * is still coming) but dies with the process, so a restarted app can always launch one.
     */
    private var recognizerLaunched = false

    /**
     * Returns true once per Listening screen; any Chat event (words heard, tap, ...) re-arms it,
     * except AppHidden/AppShown: the recognizer itself hides and re-shows the app.
     */
    fun claimRecognizerLaunch(): Boolean {
        if (recognizerLaunched) return false
        recognizerLaunched = true
        return true
    }

    fun onEvent(event: ChatEvent) {
        if (event != AppHidden && event != AppShown) recognizerLaunched = false
        chat.onEvent(event)
    }
}

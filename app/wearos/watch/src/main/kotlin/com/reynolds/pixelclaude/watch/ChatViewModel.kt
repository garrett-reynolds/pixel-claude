package com.reynolds.pixelclaude.watch

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.reynolds.pixelclaude.chat.AppHidden
import com.reynolds.pixelclaude.chat.AppShown
import com.reynolds.pixelclaude.chat.ChatEvent
import com.reynolds.pixelclaude.chat.ChatState
import kotlinx.coroutines.flow.StateFlow

/** The screen's view of the process-wide Chat, plus the recognizer launch guard for this screen. */
class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val chat = (application as PixelClaudeApplication).chat

    val state: StateFlow<ChatState> = chat.state

    /**
     * True while a speech recognizer launch for the current Listening screen is out. Kept here
     * rather than in saved UI state: it survives configuration changes (the recognizer result
     * is still coming) but dies with the activity, so a new screen can always launch one.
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

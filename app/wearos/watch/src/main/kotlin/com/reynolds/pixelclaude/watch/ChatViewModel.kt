package com.reynolds.pixelclaude.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

    fun onEvent(event: ChatEvent) = chat.onEvent(event)
}

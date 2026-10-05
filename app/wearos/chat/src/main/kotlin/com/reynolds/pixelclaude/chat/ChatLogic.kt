package com.reynolds.pixelclaude.chat

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ChatLogic(
    private val claude: ClaudePort,
    @Suppress("unused") private val clock: Clock,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ChatState(Screen.Listening))
    val state: StateFlow<ChatState> = _state.asStateFlow()

    fun onEvent(event: ChatEvent) {
        when (event) {
            is AppOpened -> show(Screen.Listening)
            is WordsHeard -> if (event.text.isNotBlank()) ask(event.text)
        }
    }

    private fun ask(question: String) {
        show(Screen.Waiting(question))
        scope.launch {
            var answer = ""
            claude.stream(emptyList(), question).collect { claudeEvent ->
                when (claudeEvent) {
                    is ClaudeEvent.Text -> {
                        answer += claudeEvent.piece
                        show(Screen.Answering(answer))
                    }
                    ClaudeEvent.Finished -> show(Screen.Answer(answer))
                }
            }
        }
    }

    private fun show(screen: Screen) {
        _state.value = ChatState(screen)
    }
}

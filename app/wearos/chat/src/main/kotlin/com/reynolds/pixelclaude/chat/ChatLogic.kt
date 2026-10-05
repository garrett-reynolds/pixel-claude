package com.reynolds.pixelclaude.chat

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val CHAT_IDLE_END_MILLIS = 15 * 60 * 1000L

class ChatLogic(
    private val claude: ClaudePort,
    private val clock: Clock,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ChatState(Screen.Listening))
    val state: StateFlow<ChatState> = _state.asStateFlow()

    /** Completed turns of the current Chat; only Answers that finished normally join. */
    private val turns = mutableListOf<Turn>()
    private var lastQuestionAtMillis: Long? = null
    private var streamJob: Job? = null

    fun onEvent(event: ChatEvent) {
        when (event) {
            is AppOpened -> show(Screen.Listening)
            is WordsHeard -> if (event.text.isNotBlank()) ask(event.text)
            Tap -> if (_state.value.screen is Screen.Answer) show(Screen.Listening)
            LongPress -> when (_state.value.screen) {
                is Screen.Answer, is Screen.Waiting, is Screen.Answering -> startNewChat()
                else -> Unit
            }
        }
    }

    /** Cancels any in-flight stream, forgets the Chat so far and listens for a fresh Question. */
    private fun startNewChat() {
        streamJob?.cancel()
        streamJob = null
        turns.clear()
        show(Screen.Listening)
    }

    private fun ask(question: String) {
        val now = clock.nowMillis()
        val last = lastQuestionAtMillis
        if (last != null && now - last >= CHAT_IDLE_END_MILLIS) turns.clear()
        lastQuestionAtMillis = now
        val earlierTurns = turns.toList()
        show(Screen.Waiting(question))
        streamJob?.cancel()
        streamJob = scope.launch {
            var answer = ""
            claude.stream(earlierTurns, question).collect { claudeEvent ->
                when (claudeEvent) {
                    is ClaudeEvent.Text -> {
                        answer += claudeEvent.piece
                        show(Screen.Answering(answer))
                    }
                    ClaudeEvent.Finished -> {
                        turns += Turn(question, answer)
                        show(Screen.Answer(answer))
                    }
                    // Error and cut-off screens arrive with the error-screen task; for now the turn is not added.
                    is ClaudeEvent.Failed -> Unit
                }
            }
        }
    }

    private fun show(screen: Screen) {
        _state.value = ChatState(screen)
    }
}

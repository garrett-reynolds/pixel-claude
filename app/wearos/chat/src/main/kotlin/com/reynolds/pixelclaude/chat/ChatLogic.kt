package com.reynolds.pixelclaude.chat

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val FIRST_TEXT_TIMEOUT_MILLIS = 20_000L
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
    /** The Question on screen or last sent, with the turns it was sent with, for Retry. */
    private var sentQuestion: Pair<String, List<Turn>>? = null

    fun onEvent(event: ChatEvent) {
        when (event) {
            is AppOpened -> show(Screen.Listening)
            is WordsHeard ->
                if (event.text.isBlank()) show(Screen.Error(ErrorReason.WORDS_NOT_CAUGHT)) else ask(event.text)
            Tap -> onTap()
            LongPress -> when (_state.value.screen) {
                is Screen.Answer, is Screen.Waiting, is Screen.Answering,
                is Screen.Error, is Screen.CutOff -> startNewChat()
                else -> Unit
            }
        }
    }

    private fun onTap() {
        when (val screen = _state.value.screen) {
            is Screen.Answer -> show(Screen.Listening)
            is Screen.CutOff -> retry()
            is Screen.Error -> when (screen.reason) {
                ErrorReason.WORDS_NOT_CAUGHT -> show(Screen.Listening)
                ErrorReason.LIMIT_REACHED -> Unit
                ErrorReason.NO_NETWORK, ErrorReason.CLAUDE_ERROR, ErrorReason.TOO_SLOW -> retry()
            }
            else -> Unit
        }
    }

    /** Cancels any in-flight stream, forgets the Chat so far and listens for a fresh Question. */
    private fun startNewChat() {
        streamJob?.cancel()
        streamJob = null
        sentQuestion = null
        turns.clear()
        show(Screen.Listening)
    }

    private fun ask(question: String) {
        val now = clock.nowMillis()
        val last = lastQuestionAtMillis
        if (last != null && now - last >= CHAT_IDLE_END_MILLIS) turns.clear()
        lastQuestionAtMillis = now
        send(question, turns.toList())
    }

    /** Sends the kept Question again with the earlier turns it first had. Nothing is spoken. */
    private fun retry() {
        val (question, earlierTurns) = sentQuestion ?: return
        lastQuestionAtMillis = clock.nowMillis()
        send(question, earlierTurns)
    }

    private fun send(question: String, earlierTurns: List<Turn>) {
        sentQuestion = question to earlierTurns
        show(Screen.Waiting(question))
        streamJob?.cancel()
        streamJob = scope.launch {
            val thisJob = coroutineContext.job
            val firstTextTimeout = launch {
                delay(FIRST_TEXT_TIMEOUT_MILLIS)
                show(Screen.Error(ErrorReason.TOO_SLOW))
                thisJob.cancel()
            }
            var answer = ""
            try {
                claude.stream(earlierTurns, question).collect { claudeEvent ->
                    when (claudeEvent) {
                        is ClaudeEvent.Text -> {
                            firstTextTimeout.cancel()
                            answer += claudeEvent.piece
                            show(Screen.Answering(answer))
                        }
                        ClaudeEvent.Finished -> {
                            turns += Turn(question, answer)
                            show(Screen.Answer(answer))
                        }
                        is ClaudeEvent.Failed -> show(failureScreen(claudeEvent.reason, answer))
                    }
                }
            } finally {
                firstTextTimeout.cancel()
            }
        }
    }

    /** Any failure after some text keeps that text on screen as a cut-off Answer. */
    private fun failureScreen(reason: ClaudeFailure, partialAnswer: String): Screen = when {
        partialAnswer.isNotEmpty() -> Screen.CutOff(partialAnswer)
        else -> Screen.Error(
            when (reason) {
                ClaudeFailure.NO_NETWORK -> ErrorReason.NO_NETWORK
                ClaudeFailure.LIMIT_REACHED -> ErrorReason.LIMIT_REACHED
                ClaudeFailure.CLAUDE_ERROR, ClaudeFailure.BROKEN_STREAM -> ErrorReason.CLAUDE_ERROR
            },
        )
    }

    private fun show(screen: Screen) {
        _state.value = ChatState(screen)
    }
}

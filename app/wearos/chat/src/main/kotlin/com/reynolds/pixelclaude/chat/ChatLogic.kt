package com.reynolds.pixelclaude.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val FIRST_TEXT_TIMEOUT_MILLIS = 20_000L
private const val CHAT_IDLE_END_MILLIS = 15 * 60 * 1000L
private const val KEEP_SCREEN_ON_CAP_MILLIS = 30_000L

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
    private var hidden = false
    /** A stream ended (Answer, Error or CutOff) while hidden and has not been on view since. */
    private var unseenEnd = false

    fun onEvent(event: ChatEvent) {
        when (event) {
            is AppOpened -> {
                hidden = false
                if (!isStreaming() && !(unseenEnd && isChatOpen())) {
                    unseenEnd = false
                    show(Screen.Listening)
                }
            }
            // Coming back into view never listens: only an open action (AppOpened) opens the mic.
            AppShown -> hidden = false
            AppHidden -> {
                // Whatever was on view until now has been seen.
                hidden = true
                unseenEnd = false
            }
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

    private fun isStreaming() = _state.value.screen.let { it is Screen.Waiting || it is Screen.Answering }

    /** Under 15 minutes since the last Question. */
    private fun isChatOpen(): Boolean {
        val last = lastQuestionAtMillis ?: return false
        return clock.nowMillis() - last < CHAT_IDLE_END_MILLIS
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
        keepScreenOn(false)
        show(Screen.Listening)
    }

    private fun ask(question: String) {
        if (!isChatOpen()) turns.clear()
        lastQuestionAtMillis = clock.nowMillis()
        send(question, turns.toList())
    }

    /**
     * Sends the kept Question again with the earlier turns it first had. Nothing is spoken.
     * If the Chat has ended meanwhile, the Question starts an empty Chat instead.
     */
    private fun retry() {
        val (question, earlierTurns) = sentQuestion ?: return
        val chatOpen = isChatOpen()
        if (!chatOpen) turns.clear()
        lastQuestionAtMillis = clock.nowMillis()
        send(question, if (chatOpen) earlierTurns else emptyList())
    }

    private fun send(question: String, earlierTurns: List<Turn>) {
        sentQuestion = question to earlierTurns
        show(Screen.Waiting(question))
        keepScreenOn(true)
        streamJob?.cancel()
        streamJob = scope.launch {
            val thisJob = coroutineContext.job
            val screenOnCap = launch {
                delay(KEEP_SCREEN_ON_CAP_MILLIS)
                keepScreenOn(false)
            }
            val firstTextTimeout = launch {
                delay(FIRST_TEXT_TIMEOUT_MILLIS)
                endStream(Screen.Error(ErrorReason.TOO_SLOW))
                thisJob.cancel()
            }
            var answer = ""
            var ended = false
            try {
                claude.stream(earlierTurns, question).collect { claudeEvent ->
                    when (claudeEvent) {
                        is ClaudeEvent.Text -> {
                            firstTextTimeout.cancel()
                            answer += claudeEvent.piece
                            show(Screen.Answering(answer))
                        }
                        ClaudeEvent.Finished -> {
                            ended = true
                            firstTextTimeout.cancel()
                            screenOnCap.cancel()
                            if (answer.isBlank()) {
                                // An empty Answer never joins the Chat: the API rejects empty turns.
                                endStream(Screen.Error(ErrorReason.CLAUDE_ERROR))
                            } else {
                                turns += Turn(question, answer)
                                endStream(Screen.Answer(answer))
                            }
                        }
                        is ClaudeEvent.Failed -> {
                            ended = true
                            firstTextTimeout.cancel()
                            screenOnCap.cancel()
                            endStream(failureScreen(claudeEvent.reason, answer))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // A port that breaks its contract by throwing still ends the stream.
            } finally {
                firstTextTimeout.cancel()
                screenOnCap.cancel()
            }
            // Thrown, or completed with no Finished/Failed: end it so the screen is released.
            // A superseded or timed-out stream is cancelled, so it never gets here.
            if (!ended && isActive) endStream(failureScreen(ClaudeFailure.BROKEN_STREAM, answer))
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

    /** Shows how the stream ended; an end that lands while hidden waits to be seen. */
    private fun endStream(screen: Screen) {
        keepScreenOn(false)
        unseenEnd = hidden
        show(screen)
    }

    private fun show(screen: Screen) {
        _state.update { it.copy(screen = screen) }
    }

    private fun keepScreenOn(on: Boolean) {
        _state.update { it.copy(keepScreenOn = on) }
    }
}

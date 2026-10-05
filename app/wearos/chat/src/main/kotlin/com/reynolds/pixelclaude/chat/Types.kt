package com.reynolds.pixelclaude.chat

import kotlinx.coroutines.flow.Flow

data class Turn(val question: String, val answer: String)

sealed interface ClaudeEvent {
    data class Text(val piece: String) : ClaudeEvent
    data object Finished : ClaudeEvent
    /** The Answer cannot continue. Always the last event; the stream completes after it. */
    data class Failed(val reason: ClaudeFailure) : ClaudeEvent
}

enum class ClaudeFailure { NO_NETWORK, CLAUDE_ERROR, LIMIT_REACHED, BROKEN_STREAM }

/** Cancelling the returned Flow's collection cancels the request. */
fun interface ClaudePort {
    fun stream(earlierTurns: List<Turn>, question: String): Flow<ClaudeEvent>
}

fun interface Clock {
    fun nowMillis(): Long
}

sealed interface Screen {
    data object Listening : Screen
    data class Waiting(val question: String) : Screen
    data class Answering(val text: String) : Screen
    data class Answer(val text: String) : Screen
    data class Error(val reason: ErrorReason) : Screen
    /** The stream broke after some text; [text] is the partial Answer. */
    data class CutOff(val text: String) : Screen
}

enum class ErrorReason { NO_NETWORK, WORDS_NOT_CAUGHT, CLAUDE_ERROR, TOO_SLOW, LIMIT_REACHED }

data class ChatState(val screen: Screen)

sealed interface ChatEvent
data class AppOpened(val startVoice: Boolean = false) : ChatEvent
data class WordsHeard(val text: String) : ChatEvent
data object Tap : ChatEvent
data object LongPress : ChatEvent

package com.reynolds.pixelclaude.chat

import kotlinx.coroutines.flow.Flow

data class Turn(val question: String, val answer: String)

sealed interface ClaudeEvent {
    data class Text(val piece: String) : ClaudeEvent
    data object Finished : ClaudeEvent
    /** The Answer cannot continue. Always the last event; the stream completes after it. */
    data class Failed(val reason: ClaudeFailure) : ClaudeEvent
}

enum class ClaudeFailure { NO_NETWORK, HERMES_UNREACHABLE, WRONG_KEY, CLAUDE_ERROR, TOO_SLOW, BROKEN_STREAM }

/**
 * The connection to Claude. Contract for [stream]: it never throws for network or API
 * problems; it emits exactly one terminal event ([ClaudeEvent.Finished] or
 * [ClaudeEvent.Failed]) and then completes; cancelling the collection stops it and its request.
 */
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

enum class ErrorReason { NO_NETWORK, WORDS_NOT_CAUGHT, HERMES_UNREACHABLE, WRONG_KEY, CLAUDE_ERROR, TOO_SLOW }

/** [keepScreenOn] is true from sending a Question until its Answer ends or fails, 90 s at most. */
data class ChatState(val screen: Screen, val keepScreenOn: Boolean = false)

sealed interface ChatEvent
/** An open action (tile or app icon): keep a streaming Answer, else show an unseen end of the open Chat, else listen. */
data class AppOpened(val startVoice: Boolean = false) : ChatEvent
data class WordsHeard(val text: String) : ChatEvent
data object Tap : ChatEvent
data object LongPress : ChatEvent
/** The app went out of view (lifecycle onStop). Nothing is cancelled. */
data object AppHidden : ChatEvent
/** The app came back into view (lifecycle onStart, e.g. screen wake): always stays put; it never goes to Listening. */
data object AppShown : ChatEvent

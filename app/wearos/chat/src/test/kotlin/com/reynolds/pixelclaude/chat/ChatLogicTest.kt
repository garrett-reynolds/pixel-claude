package com.reynolds.pixelclaude.chat

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatLogicTest {

    private class FakeClaude : ClaudePort {
        val sent = mutableListOf<Pair<List<Turn>, String>>()
        /** Events for the next stream to start; a stream that has started keeps its own channel. */
        var events = Channel<ClaudeEvent>(Channel.UNLIMITED)
            private set
        private var handedOut = false

        override fun stream(earlierTurns: List<Turn>, question: String): Flow<ClaudeEvent> {
            sent += earlierTurns to question
            if (handedOut) events = Channel(Channel.UNLIMITED)
            handedOut = true
            // Like a real connection, the stream ends after Finished.
            return events.receiveAsFlow().transformWhile { emit(it); it != ClaudeEvent.Finished }
        }
    }

    private class Fixture(testScope: TestScope) {
        val claude = FakeClaude()
        val chat = ChatLogic(claude, { testScope.testScheduler.currentTime }, testScope.backgroundScope)
        val screen get() = chat.state.value.screen
    }

    @Test
    fun opening_the_app_shows_Listening() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
    }

    @Test
    fun a_Question_goes_Waiting_then_Answering_then_Answer() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened(startVoice = true))
        f.chat.onEvent(WordsHeard("Why is the sky blue?"))
        runCurrent()
        assertEquals(Screen.Waiting("Why is the sky blue?"), f.screen)

        f.claude.events.send(ClaudeEvent.Text("Sunlight "))
        runCurrent()
        assertEquals(Screen.Answering("Sunlight "), f.screen)

        f.claude.events.send(ClaudeEvent.Text("scatters."))
        runCurrent()
        assertEquals(Screen.Answering("Sunlight scatters."), f.screen)

        f.claude.events.send(ClaudeEvent.Finished)
        runCurrent()
        assertEquals(Screen.Answer("Sunlight scatters."), f.screen)
    }

    @Test
    fun the_Answer_stays_on_screen() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        f.chat.onEvent(WordsHeard("Hi"))
        f.claude.events.send(ClaudeEvent.Text("Hello."))
        f.claude.events.send(ClaudeEvent.Finished)
        runCurrent()
        testScheduler.advanceTimeBy(60_000)
        runCurrent()
        assertEquals(Screen.Answer("Hello."), f.screen)
    }

    @Test
    fun the_first_Question_is_sent_to_Claude_with_no_earlier_turns() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        f.chat.onEvent(WordsHeard("Why is the sky blue?"))
        runCurrent()
        assertEquals(listOf(emptyList<Turn>() to "Why is the sky blue?"), f.claude.sent)
    }

    private fun TestScope.ask(f: Fixture, question: String, answer: String) {
        f.chat.onEvent(WordsHeard(question))
        runCurrent()
        f.claude.events.trySend(ClaudeEvent.Text(answer))
        f.claude.events.trySend(ClaudeEvent.Finished)
        runCurrent()
    }

    @Test
    fun a_Tap_on_the_Answer_goes_to_Listening() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        ask(f, "Hi", "Hello.")
        f.chat.onEvent(Tap)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
    }

    @Test
    fun a_Follow_up_is_sent_with_the_earlier_turn() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        ask(f, "Q1", "A1")
        f.chat.onEvent(Tap)
        ask(f, "Q2", "A2")
        assertEquals(
            listOf(emptyList<Turn>() to "Q1", listOf(Turn("Q1", "A1")) to "Q2"),
            f.claude.sent,
        )
    }

    @Test
    fun a_third_Question_is_sent_with_both_earlier_turns() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        ask(f, "Q1", "A1")
        f.chat.onEvent(Tap)
        ask(f, "Q2", "A2")
        f.chat.onEvent(Tap)
        ask(f, "Q3", "A3")
        assertEquals(listOf(Turn("Q1", "A1"), Turn("Q2", "A2")) to "Q3", f.claude.sent.last())
    }

    @Test
    fun a_LongPress_on_the_Answer_starts_a_New_chat() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        ask(f, "Q1", "A1")
        f.chat.onEvent(LongPress)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
        ask(f, "Q2", "A2")
        assertEquals(emptyList<Turn>() to "Q2", f.claude.sent.last())
    }

    @Test
    fun a_LongPress_while_Answering_cancels_the_stream_and_starts_a_New_chat() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        ask(f, "Q1", "A1")
        f.chat.onEvent(Tap)
        f.chat.onEvent(WordsHeard("Q2"))
        runCurrent()
        f.claude.events.send(ClaudeEvent.Text("Par"))
        runCurrent()
        assertEquals(Screen.Answering("Par"), f.screen)

        f.chat.onEvent(LongPress)
        f.claude.events.send(ClaudeEvent.Text("tial"))
        f.claude.events.send(ClaudeEvent.Finished)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)

        ask(f, "Q3", "A3")
        assertEquals(emptyList<Turn>() to "Q3", f.claude.sent.last())
    }

    @Test
    fun a_LongPress_while_Waiting_goes_to_Listening() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        f.chat.onEvent(WordsHeard("Q1"))
        runCurrent()
        f.chat.onEvent(LongPress)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
    }

    @Test
    fun an_Answer_still_streaming_is_not_in_the_history() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        f.chat.onEvent(WordsHeard("Q1"))
        f.claude.events.send(ClaudeEvent.Text("Partial"))
        runCurrent()
        f.chat.onEvent(LongPress)
        runCurrent()
        ask(f, "Q2", "A2")
        assertEquals(emptyList<Turn>() to "Q2", f.claude.sent.last())
    }

    @Test
    fun Tap_and_LongPress_are_ignored_while_Listening() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        f.chat.onEvent(Tap)
        f.chat.onEvent(LongPress)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
    }

    @Test
    fun a_Question_just_under_15_minutes_after_the_last_keeps_the_Chat() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        ask(f, "Q1", "A1")
        f.chat.onEvent(Tap)
        testScheduler.advanceTimeBy(15 * 60_000L - 1)
        ask(f, "Q2", "A2")
        assertEquals(listOf(Turn("Q1", "A1")) to "Q2", f.claude.sent.last())
    }

    @Test
    fun a_Question_15_minutes_after_the_last_starts_a_new_Chat() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        ask(f, "Q1", "A1")
        f.chat.onEvent(Tap)
        testScheduler.advanceTimeBy(15 * 60_000L)
        ask(f, "Q2", "A2")
        assertEquals(emptyList<Turn>() to "Q2", f.claude.sent.last())
    }

    @Test
    fun the_15_minutes_run_from_the_last_Question_not_the_first() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        ask(f, "Q1", "A1")
        f.chat.onEvent(Tap)
        testScheduler.advanceTimeBy(10 * 60_000L)
        ask(f, "Q2", "A2")
        f.chat.onEvent(Tap)
        testScheduler.advanceTimeBy(10 * 60_000L)
        ask(f, "Q3", "A3")
        assertEquals(listOf(Turn("Q1", "A1"), Turn("Q2", "A2")) to "Q3", f.claude.sent.last())
    }

    @Test
    fun a_second_Question_during_Answering_stops_the_first_stream_changing_the_screen() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        f.chat.onEvent(WordsHeard("Q1"))
        f.claude.events.send(ClaudeEvent.Text("Old"))
        runCurrent()
        assertEquals(Screen.Answering("Old"), f.screen)

        val firstStream = f.claude.events
        f.chat.onEvent(WordsHeard("Q2"))
        runCurrent()
        firstStream.send(ClaudeEvent.Text(" late"))
        firstStream.send(ClaudeEvent.Finished)
        runCurrent()
        assertEquals(Screen.Waiting("Q2"), f.screen)
    }
}

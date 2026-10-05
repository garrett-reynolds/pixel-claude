package com.reynolds.pixelclaude.chat

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatLogicTest {

    private class FakeClaude : ClaudePort {
        val sent = mutableListOf<Pair<List<Turn>, String>>()
        val events = Channel<ClaudeEvent>(Channel.UNLIMITED)

        override fun stream(earlierTurns: List<Turn>, question: String): Flow<ClaudeEvent> {
            sent += earlierTurns to question
            return events.receiveAsFlow()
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
}

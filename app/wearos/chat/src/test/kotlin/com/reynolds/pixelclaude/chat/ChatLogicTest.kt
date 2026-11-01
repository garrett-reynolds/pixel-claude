package com.reynolds.pixelclaude.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onCompletion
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
        /** How many streams were cancelled by the collector. */
        var cancelledStreams = 0
            private set
        /** Events for the next stream to start; a stream that has started keeps its own channel. */
        var events = Channel<ClaudeEvent>(Channel.UNLIMITED)
            private set
        private var handedOut = false

        override fun stream(earlierTurns: List<Turn>, question: String): Flow<ClaudeEvent> {
            sent += earlierTurns to question
            if (handedOut) events = Channel(Channel.UNLIMITED)
            handedOut = true
            // Like a real connection, the stream ends after Finished.
            return events.receiveAsFlow()
                .transformWhile { emit(it); it != ClaudeEvent.Finished && it !is ClaudeEvent.Failed }
                .onCompletion { if (it is CancellationException) cancelledStreams++ }
        }
    }

    private class Fixture(testScope: TestScope) {
        val claude = FakeClaude()
        /** Real time that passed while the CPU slept: the clock counts it, delay() does not. */
        var sleptMillis = 0L
        val chat = ChatLogic(claude, { testScope.testScheduler.currentTime + sleptMillis }, testScope.backgroundScope)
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
    fun opening_the_app_again_keeps_the_open_Chat_so_the_next_Question_is_a_Follow_up() = runTest {
        for (startVoice in listOf(true, false)) {
            val f = Fixture(this)
            f.chat.onEvent(AppOpened())
            ask(f, "Q1", "A1")
            f.chat.onEvent(AppOpened(startVoice = startVoice))
            runCurrent()
            assertEquals(Screen.Listening, f.screen)
            ask(f, "Q2", "A2")
            assertEquals(
                listOf(emptyList<Turn>() to "Q1", listOf(Turn("Q1", "A1")) to "Q2"),
                f.claude.sent,
            )
        }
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

    // ---- Error screen and Retry ----

    private fun TestScope.send(f: Fixture, question: String) {
        f.chat.onEvent(WordsHeard(question))
        runCurrent()
    }

    @Test
    fun blank_words_show_WORDS_NOT_CAUGHT_and_a_tap_listens_again() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened())
        f.chat.onEvent(WordsHeard("  "))
        runCurrent()
        assertEquals(Screen.Error(ErrorReason.WORDS_NOT_CAUGHT), f.screen)
        assertEquals(emptyList<Pair<List<Turn>, String>>(), f.claude.sent)
        f.chat.onEvent(Tap)
        assertEquals(Screen.Listening, f.screen)
    }

    @Test
    fun each_failure_before_any_text_shows_its_Error() = runTest {
        val cases = mapOf(
            ClaudeFailure.NO_NETWORK to ErrorReason.NO_NETWORK,
            ClaudeFailure.CLAUDE_ERROR to ErrorReason.CLAUDE_ERROR,
            ClaudeFailure.HERMES_UNREACHABLE to ErrorReason.HERMES_UNREACHABLE,
            ClaudeFailure.WRONG_KEY to ErrorReason.WRONG_KEY,
            ClaudeFailure.TOO_SLOW to ErrorReason.TOO_SLOW,
            ClaudeFailure.BROKEN_STREAM to ErrorReason.CLAUDE_ERROR,
        )
        for ((failure, reason) in cases) {
            val f = Fixture(this)
            send(f, "Hi")
            f.claude.events.send(ClaudeEvent.Failed(failure))
            runCurrent()
            assertEquals(Screen.Error(reason), f.screen, "failure $failure")
        }
    }

    @Test
    fun a_broken_stream_after_some_text_shows_CutOff_with_the_partial_text() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Text("Sunlight "))
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.BROKEN_STREAM))
        runCurrent()
        assertEquals(Screen.CutOff("Sunlight "), f.screen)
    }

    @Test
    fun no_Answer_within_90_seconds_shows_TOO_SLOW_and_cancels_the_request() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        testScheduler.advanceTimeBy(89_900)
        runCurrent()
        assertEquals(Screen.Waiting("Hi"), f.screen)
        assertEquals(0, f.claude.cancelledStreams)
        testScheduler.advanceTimeBy(100)
        runCurrent()
        assertEquals(Screen.Error(ErrorReason.TOO_SLOW), f.screen)
        assertEquals(1, f.claude.cancelledStreams)
    }

    @Test
    fun text_arriving_does_not_lift_the_90_second_cap_and_the_partial_Answer_is_cut_off() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        testScheduler.advanceTimeBy(19_000)
        f.claude.events.send(ClaudeEvent.Text("Hello"))
        runCurrent()
        testScheduler.advanceTimeBy(70_900) // 89.9 s after sending
        runCurrent()
        assertEquals(Screen.Answering("Hello"), f.screen)
        assertEquals(0, f.claude.cancelledStreams)
        testScheduler.advanceTimeBy(100)
        runCurrent()
        assertEquals(Screen.CutOff("Hello"), f.screen)
        assertEquals(1, f.claude.cancelledStreams)
    }

    @Test
    fun an_Answer_finishing_just_under_the_90_second_cap_is_shown_and_the_cap_does_not_fire_later() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        testScheduler.advanceTimeBy(89_900)
        f.claude.events.send(ClaudeEvent.Text("Done"))
        f.claude.events.send(ClaudeEvent.Finished)
        runCurrent()
        testScheduler.advanceTimeBy(60_000)
        runCurrent()
        assertEquals(Screen.Answer("Done"), f.screen)
    }

    @Test
    fun a_tap_on_a_retryable_Error_sends_the_same_Question_and_turns_again() = runTest {
        for (failure in listOf(ClaudeFailure.NO_NETWORK, ClaudeFailure.CLAUDE_ERROR)) {
            val f = Fixture(this)
            ask(f, "One", "First.")
            f.chat.onEvent(Tap)
            send(f, "Two")
            f.claude.events.send(ClaudeEvent.Failed(failure))
            runCurrent()
            f.chat.onEvent(Tap)
            runCurrent()
            assertEquals(Screen.Waiting("Two"), f.screen)
            val turns = listOf(Turn("One", "First."))
            assertEquals(listOf(emptyList<Turn>() to "One", turns to "Two", turns to "Two"), f.claude.sent)
            f.claude.events.send(ClaudeEvent.Text("Second."))
            f.claude.events.send(ClaudeEvent.Finished)
            runCurrent()
            assertEquals(Screen.Answer("Second."), f.screen)
        }
    }

    @Test
    fun a_tap_on_TOO_SLOW_retries_and_the_90_second_cap_starts_over() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        testScheduler.advanceTimeBy(90_000)
        runCurrent()
        f.chat.onEvent(Tap)
        runCurrent()
        assertEquals(Screen.Waiting("Hi"), f.screen)
        assertEquals(listOf(emptyList<Turn>() to "Hi", emptyList<Turn>() to "Hi"), f.claude.sent)
        testScheduler.advanceTimeBy(89_900)
        runCurrent()
        assertEquals(Screen.Waiting("Hi"), f.screen)
        testScheduler.advanceTimeBy(100)
        runCurrent()
        assertEquals(Screen.Error(ErrorReason.TOO_SLOW), f.screen)
    }

    @Test
    fun a_tap_on_CutOff_retries_the_whole_Answer() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Text("Partial"))
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.BROKEN_STREAM))
        runCurrent()
        f.chat.onEvent(Tap)
        runCurrent()
        assertEquals(Screen.Waiting("Hi"), f.screen)
        assertEquals(listOf(emptyList<Turn>() to "Hi", emptyList<Turn>() to "Hi"), f.claude.sent)
    }

    @Test
    fun a_tap_on_WRONG_KEY_has_no_Retry_and_listens_like_WORDS_NOT_CAUGHT() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.WRONG_KEY))
        runCurrent()
        f.chat.onEvent(Tap)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
        assertEquals(1, f.claude.sent.size)
    }

    @Test
    fun a_tap_on_HERMES_UNREACHABLE_retries_the_same_Question() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.HERMES_UNREACHABLE))
        runCurrent()
        assertEquals(Screen.Error(ErrorReason.HERMES_UNREACHABLE), f.screen)
        f.chat.onEvent(Tap)
        runCurrent()
        assertEquals(Screen.Waiting("Hi"), f.screen)
        assertEquals(listOf(emptyList<Turn>() to "Hi", emptyList<Turn>() to "Hi"), f.claude.sent)
    }

    @Test
    fun a_skill_confirmation_Answer_joins_the_history_and_goes_out_in_the_next_request() = runTest {
        val f = Fixture(this)
        ask(f, "Add milk to my shopping list", "Added milk to your shopping list.")
        f.chat.onEvent(Tap)
        send(f, "What is on it?")
        assertEquals(
            listOf(Turn("Add milk to my shopping list", "Added milk to your shopping list.")) to "What is on it?",
            f.claude.sent.last(),
        )
    }

    @Test
    fun a_long_press_on_Error_or_CutOff_starts_a_New_chat() = runTest {
        val f = Fixture(this)
        ask(f, "One", "First.")
        f.chat.onEvent(Tap)
        send(f, "Two")
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.WRONG_KEY))
        runCurrent()
        f.chat.onEvent(LongPress)
        assertEquals(Screen.Listening, f.screen)
        send(f, "Three")
        assertEquals(emptyList<Turn>() to "Three", f.claude.sent.last())
        f.claude.events.send(ClaudeEvent.Text("Part"))
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.BROKEN_STREAM))
        runCurrent()
        assertEquals(Screen.CutOff("Part"), f.screen)
        f.chat.onEvent(LongPress)
        assertEquals(Screen.Listening, f.screen)
    }

    @Test
    fun failed_and_cut_off_turns_never_join_the_Chat() = runTest {
        val f = Fixture(this)
        ask(f, "One", "First.")
        f.chat.onEvent(Tap)
        send(f, "Failed")
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.NO_NETWORK))
        runCurrent()
        f.chat.onEvent(Tap) // Retry
        runCurrent()
        f.claude.events.send(ClaudeEvent.Text("Part"))
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.BROKEN_STREAM))
        runCurrent()
        assertEquals(Screen.CutOff("Part"), f.screen)
        f.chat.onEvent(AppOpened())
        send(f, "Three")
        assertEquals(listOf(Turn("One", "First.")) to "Three", f.claude.sent.last())
    }

    @Test
    fun a_failed_stream_is_not_retried_automatically() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.NO_NETWORK))
        runCurrent()
        testScheduler.advanceTimeBy(120_000)
        runCurrent()
        assertEquals(1, f.claude.sent.size)
    }

    // ---- Screen on, screen sleep and reopen ----

    private val Fixture.keepScreenOn get() = chat.state.value.keepScreenOn

    @Test
    fun the_screen_is_kept_on_from_send_until_the_Answer_ends() = runTest {
        val f = Fixture(this)
        assertEquals(false, f.keepScreenOn)
        send(f, "Hi")
        assertEquals(true, f.keepScreenOn)
        f.claude.events.send(ClaudeEvent.Text("Hello"))
        runCurrent()
        assertEquals(true, f.keepScreenOn)
        f.claude.events.send(ClaudeEvent.Finished)
        runCurrent()
        assertEquals(false, f.keepScreenOn)
    }

    @Test
    fun the_screen_is_no_longer_kept_on_after_a_failure() = runTest {
        for (afterText in listOf(false, true)) {
            val f = Fixture(this)
            send(f, "Hi")
            if (afterText) f.claude.events.send(ClaudeEvent.Text("Part"))
            f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.NO_NETWORK))
            runCurrent()
            assertEquals(false, f.keepScreenOn)
        }
    }

    @Test
    fun the_screen_is_no_longer_kept_on_after_TOO_SLOW() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        testScheduler.advanceTimeBy(90_000)
        runCurrent()
        assertEquals(Screen.Error(ErrorReason.TOO_SLOW), f.screen)
        assertEquals(false, f.keepScreenOn)
    }

    @Test
    fun the_screen_is_kept_on_for_the_whole_wait_up_to_the_90_second_cap() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Text("Long"))
        runCurrent()
        for (elapsed in listOf(29_900L, 30_000L, 59_900L)) {
            testScheduler.advanceTimeBy(elapsed - testScheduler.currentTime)
            runCurrent()
            assertEquals(true, f.keepScreenOn, "at $elapsed ms")
        }
        testScheduler.advanceTimeBy(89_900 - testScheduler.currentTime)
        runCurrent()
        assertEquals(true, f.keepScreenOn)
        testScheduler.advanceTimeBy(100)
        runCurrent()
        assertEquals(Screen.CutOff("Long"), f.screen)
        assertEquals(false, f.keepScreenOn)
    }

    @Test
    fun a_second_Question_mid_stream_keeps_the_screen_on_and_restarts_the_90_seconds() = runTest {
        val f = Fixture(this)
        send(f, "Q1")
        f.claude.events.send(ClaudeEvent.Text("Old"))
        runCurrent()
        testScheduler.advanceTimeBy(20_000)
        send(f, "Q2")
        f.claude.events.send(ClaudeEvent.Text("New"))
        runCurrent()
        assertEquals(true, f.keepScreenOn)
        testScheduler.advanceTimeBy(89_900)
        runCurrent()
        assertEquals(true, f.keepScreenOn)
        testScheduler.advanceTimeBy(100)
        runCurrent()
        assertEquals(false, f.keepScreenOn)
    }

    @Test
    fun a_New_chat_mid_stream_stops_keeping_the_screen_on() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Text("Hel"))
        runCurrent()
        f.chat.onEvent(LongPress)
        runCurrent()
        assertEquals(false, f.keepScreenOn)
    }

    @Test
    fun a_Retry_keeps_the_screen_on_again() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.NO_NETWORK))
        runCurrent()
        f.chat.onEvent(Tap)
        runCurrent()
        assertEquals(Screen.Waiting("Hi"), f.screen)
        assertEquals(true, f.keepScreenOn)
    }

    @Test
    fun opening_mid_stream_keeps_showing_the_Answer_and_does_not_cancel_it() = runTest {
        for (open in listOf(AppOpened(startVoice = true), AppOpened(), AppShown)) {
            val f = Fixture(this)
            send(f, "Hi")
            f.chat.onEvent(AppHidden)
            f.chat.onEvent(open)
            runCurrent()
            assertEquals(Screen.Waiting("Hi"), f.screen)
            f.claude.events.send(ClaudeEvent.Text("Hel"))
            runCurrent()
            f.chat.onEvent(AppHidden)
            f.chat.onEvent(open)
            runCurrent()
            assertEquals(Screen.Answering("Hel"), f.screen)
            f.claude.events.send(ClaudeEvent.Text("lo."))
            f.claude.events.send(ClaudeEvent.Finished)
            runCurrent()
            assertEquals(Screen.Answer("Hello."), f.screen)
            assertEquals(0, f.claude.cancelledStreams)
        }
    }

    @Test
    fun hiding_the_app_does_not_cancel_the_stream_and_the_Answer_is_kept() = runTest {
        val f = Fixture(this)
        send(f, "Q1")
        f.chat.onEvent(AppHidden)
        f.claude.events.send(ClaudeEvent.Text("A1"))
        f.claude.events.send(ClaudeEvent.Finished)
        runCurrent()
        assertEquals(0, f.claude.cancelledStreams)
        assertEquals(Screen.Answer("A1"), f.screen)
    }

    /** Sends [question], hides the app, then lets the Answer finish while hidden. */
    private fun TestScope.answerWhileHidden(f: Fixture, question: String, answer: String) {
        send(f, question)
        f.chat.onEvent(AppHidden)
        f.claude.events.trySend(ClaudeEvent.Text(answer))
        f.claude.events.trySend(ClaudeEvent.Finished)
        runCurrent()
    }

    @Test
    fun an_Answer_finished_while_hidden_is_shown_first_on_reopen_whatever_the_order_of_open_and_shown() = runTest {
        val orders = listOf(
            listOf(AppOpened(startVoice = true), AppShown),
            listOf(AppShown, AppOpened(startVoice = true)),
            listOf(AppOpened(), AppShown),
            listOf(AppShown),
        )
        for (order in orders) {
            val f = Fixture(this)
            answerWhileHidden(f, "Q1", "A1")
            testScheduler.advanceTimeBy(5 * 60_000L)
            order.forEach { f.chat.onEvent(it) }
            runCurrent()
            assertEquals(Screen.Answer("A1"), f.screen, "order $order")
        }
    }

    @Test
    fun a_tap_on_the_unseen_Answer_asks_a_Follow_up() = runTest {
        val f = Fixture(this)
        answerWhileHidden(f, "Q1", "A1")
        f.chat.onEvent(AppOpened(startVoice = true))
        f.chat.onEvent(AppShown)
        f.chat.onEvent(Tap)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
        ask(f, "Q2", "A2")
        assertEquals(listOf(Turn("Q1", "A1")) to "Q2", f.claude.sent.last())
    }

    @Test
    fun a_failure_while_hidden_is_shown_first_on_reopen() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.chat.onEvent(AppHidden)
        testScheduler.advanceTimeBy(90_000)
        runCurrent()
        f.chat.onEvent(AppOpened(startVoice = true))
        f.chat.onEvent(AppShown)
        runCurrent()
        assertEquals(Screen.Error(ErrorReason.TOO_SLOW), f.screen)
    }

    @Test
    fun a_seen_Answer_goes_to_Listening_on_reopen() = runTest {
        val f = Fixture(this)
        answerWhileHidden(f, "Q1", "A1")
        f.chat.onEvent(AppShown) // screen wake: the Answer is seen now
        runCurrent()
        assertEquals(Screen.Answer("A1"), f.screen)
        f.chat.onEvent(AppHidden)
        f.chat.onEvent(AppOpened(startVoice = true))
        f.chat.onEvent(AppShown)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
    }

    @Test
    fun the_app_coming_back_into_view_stays_on_a_seen_Answer() = runTest {
        val f = Fixture(this)
        ask(f, "Q1", "A1")
        f.chat.onEvent(AppHidden)
        f.chat.onEvent(AppShown)
        runCurrent()
        assertEquals(Screen.Answer("A1"), f.screen)
    }

    @Test
    fun reopening_15_minutes_after_the_last_Question_goes_to_Listening_with_an_empty_Chat() = runTest {
        val f = Fixture(this)
        answerWhileHidden(f, "Q1", "A1")
        testScheduler.advanceTimeBy(15 * 60_000L)
        f.chat.onEvent(AppOpened(startVoice = true))
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
        ask(f, "Q2", "A2")
        assertEquals(emptyList<Turn>() to "Q2", f.claude.sent.last())
    }

    @Test
    fun a_wrist_raise_15_minutes_after_the_last_Question_never_opens_the_mic() = runTest {
        val f = Fixture(this)
        answerWhileHidden(f, "Q1", "A1")
        testScheduler.advanceTimeBy(15 * 60_000L)
        f.chat.onEvent(AppShown)
        runCurrent()
        assertEquals(Screen.Answer("A1"), f.screen)
        f.chat.onEvent(AppOpened(startVoice = true))
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
        ask(f, "Q2", "A2")
        assertEquals(emptyList<Turn>() to "Q2", f.claude.sent.last())
    }

    @Test
    fun a_Retry_after_the_Chat_ended_sends_no_earlier_turns() = runTest {
        val f = Fixture(this)
        ask(f, "Q1", "A1")
        f.chat.onEvent(Tap)
        send(f, "Q2")
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.NO_NETWORK))
        runCurrent()
        testScheduler.advanceTimeBy(15 * 60_000L)
        f.chat.onEvent(Tap)
        runCurrent()
        assertEquals(Screen.Waiting("Q2"), f.screen)
        assertEquals(emptyList<Turn>() to "Q2", f.claude.sent.last())
        f.claude.events.send(ClaudeEvent.Text("A2"))
        f.claude.events.send(ClaudeEvent.Finished)
        runCurrent()
        f.chat.onEvent(Tap)
        ask(f, "Q3", "A3")
        assertEquals(listOf(Turn("Q2", "A2")) to "Q3", f.claude.sent.last())
    }

    @Test
    fun a_blank_Answer_shows_CLAUDE_ERROR_and_never_joins_the_Chat() = runTest {
        for (pieces in listOf(emptyList(), listOf("  "))) {
            val f = Fixture(this)
            ask(f, "Q1", "A1")
            f.chat.onEvent(Tap)
            send(f, "Q2")
            pieces.forEach { f.claude.events.send(ClaudeEvent.Text(it)) }
            f.claude.events.send(ClaudeEvent.Finished)
            runCurrent()
            assertEquals(Screen.Error(ErrorReason.CLAUDE_ERROR), f.screen, "pieces $pieces")
            assertEquals(false, f.keepScreenOn)

            f.chat.onEvent(Tap) // Retry
            runCurrent()
            assertEquals(listOf(Turn("Q1", "A1")) to "Q2", f.claude.sent.last())
            f.claude.events.send(ClaudeEvent.Text("A2"))
            f.claude.events.send(ClaudeEvent.Finished)
            runCurrent()
            f.chat.onEvent(Tap)
            ask(f, "Q3", "A3")
            assertEquals(listOf(Turn("Q1", "A1"), Turn("Q2", "A2")) to "Q3", f.claude.sent.last())
        }
    }

    @Test
    fun a_Claude_stream_that_throws_ends_as_CLAUDE_ERROR_or_CutOff_and_releases_the_screen() = runTest {
        for (textFirst in listOf(false, true)) {
            val f = Fixture(this)
            send(f, "Q1")
            if (textFirst) f.claude.events.send(ClaudeEvent.Text("Part"))
            f.claude.events.close(IllegalStateException("boom"))
            runCurrent()
            val expected = if (textFirst) Screen.CutOff("Part") else Screen.Error(ErrorReason.CLAUDE_ERROR)
            assertEquals(expected, f.screen, "textFirst $textFirst")
            assertEquals(false, f.keepScreenOn)
        }
    }

    @Test
    fun a_Claude_stream_that_completes_without_an_end_ends_as_CLAUDE_ERROR_or_CutOff_and_releases_the_screen() = runTest {
        for (textFirst in listOf(false, true)) {
            val f = Fixture(this)
            send(f, "Q1")
            if (textFirst) f.claude.events.send(ClaudeEvent.Text("Part"))
            f.claude.events.close()
            runCurrent()
            val expected = if (textFirst) Screen.CutOff("Part") else Screen.Error(ErrorReason.CLAUDE_ERROR)
            assertEquals(expected, f.screen, "textFirst $textFirst")
            assertEquals(false, f.keepScreenOn)
        }
    }

    @Test
    fun reopening_with_an_open_Chat_sends_the_next_Question_with_the_earlier_turns() = runTest {
        val f = Fixture(this)
        ask(f, "Q1", "A1")
        f.chat.onEvent(AppHidden)
        testScheduler.advanceTimeBy(10 * 60_000L)
        f.chat.onEvent(AppOpened(startVoice = true))
        f.chat.onEvent(AppShown)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
        ask(f, "Q2", "A2")
        assertEquals(listOf(Turn("Q1", "A1")) to "Q2", f.claude.sent.last())
    }

    @Test
    fun a_cold_start_open_followed_by_shown_stays_on_Listening() = runTest {
        val f = Fixture(this)
        f.chat.onEvent(AppOpened(startVoice = true))
        f.chat.onEvent(AppShown)
        runCurrent()
        assertEquals(Screen.Listening, f.screen)
    }

    // ---- Black screen (#43) ----

    @Test
    fun whitespace_only_text_keeps_Waiting_on_screen() = runTest {
        val f = Fixture(this)
        send(f, "Record that I had water")
        f.claude.events.send(ClaudeEvent.Text("\n\n"))
        runCurrent()
        assertEquals(Screen.Waiting("Record that I had water"), f.screen)
        f.claude.events.send(ClaudeEvent.Text("Saved."))
        runCurrent()
        assertEquals(Screen.Answering("\n\nSaved."), f.screen)
    }

    @Test
    fun a_failure_after_only_whitespace_shows_the_Error_not_a_blank_CutOff() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Text("  \n"))
        f.claude.events.send(ClaudeEvent.Failed(ClaudeFailure.BROKEN_STREAM))
        runCurrent()
        assertEquals(Screen.Error(ErrorReason.CLAUDE_ERROR), f.screen)
    }

    @Test
    fun reopening_after_90_seconds_of_real_time_ends_a_stuck_stream_with_TOO_SLOW() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Text("\n\n"))
        runCurrent()
        f.chat.onEvent(AppHidden)
        f.sleptMillis = 120_000 // wrist down: the CPU slept, so the delay() cap did not run
        f.chat.onEvent(AppOpened())
        runCurrent()
        assertEquals(Screen.Error(ErrorReason.TOO_SLOW), f.screen)
        assertEquals(1, f.claude.cancelledStreams)
    }

    @Test
    fun coming_back_into_view_after_90_seconds_of_real_time_cuts_off_the_partial_Answer() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.claude.events.send(ClaudeEvent.Text("Hello"))
        runCurrent()
        f.chat.onEvent(AppHidden)
        f.sleptMillis = 95_000
        f.chat.onEvent(AppShown)
        runCurrent()
        assertEquals(Screen.CutOff("Hello"), f.screen)
    }

    @Test
    fun a_tap_after_90_seconds_of_real_time_ends_a_stuck_stream() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.sleptMillis = 91_000
        f.chat.onEvent(Tap)
        runCurrent()
        assertEquals(Screen.Error(ErrorReason.TOO_SLOW), f.screen)
    }

    @Test
    fun reopening_within_90_seconds_keeps_the_stream_going() = runTest {
        val f = Fixture(this)
        send(f, "Hi")
        f.chat.onEvent(AppHidden)
        f.sleptMillis = 60_000
        f.chat.onEvent(AppOpened())
        runCurrent()
        assertEquals(Screen.Waiting("Hi"), f.screen)
        assertEquals(0, f.claude.cancelledStreams)
    }
}

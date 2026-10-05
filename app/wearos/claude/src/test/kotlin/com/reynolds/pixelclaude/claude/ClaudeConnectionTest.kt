package com.reynolds.pixelclaude.claude

import com.reynolds.pixelclaude.chat.ClaudeEvent
import com.reynolds.pixelclaude.chat.ClaudeFailure
import com.reynolds.pixelclaude.chat.Turn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit

class ClaudeConnectionTest {
    private lateinit var server: MockWebServer

    @BeforeEach
    fun start() {
        server = MockWebServer().also { it.start() }
    }

    @AfterEach
    fun stop() {
        server.close()
    }

    private fun sse(stopReason: String) = """
        event: message_start
        data: {"type": "message_start", "message": {"id": "msg_1", "type": "message", "role": "assistant", "content": [], "model": "claude-sonnet-5-5", "stop_reason": null, "stop_sequence": null, "usage": {"input_tokens": 25, "output_tokens": 1}}}

        event: content_block_start
        data: {"type": "content_block_start", "index": 0, "content_block": {"type": "text", "text": ""}}

        event: ping
        data: {"type": "ping"}

        event: content_block_delta
        data: {"type": "content_block_delta", "index": 0, "delta": {"type": "text_delta", "text": "Hello"}}

        event: content_block_delta
        data: {"type": "content_block_delta", "index": 0, "delta": {"type": "text_delta", "text": ", watch"}}

        event: content_block_stop
        data: {"type": "content_block_stop", "index": 0}

        event: message_delta
        data: {"type": "message_delta", "delta": {"stop_reason": "$stopReason", "stop_sequence": null}, "usage": {"output_tokens": 15}}

        event: message_stop
        data: {"type": "message_stop"}

    """.trimIndent() + "\n"

    private fun enqueue(body: String) = server.enqueue(
        MockResponse.Builder().addHeader("content-type", "text/event-stream").body(body).build()
    )

    private fun connection() = ClaudeConnection("test-key", server.url("/").toString().trimEnd('/'))

    @Test
    fun requestCarriesModelSystemCapStreamHeadersAndTurnsInOrder() = runBlocking {
        enqueue(sse("end_turn"))
        connection().stream(
            listOf(Turn("first question", "first answer"), Turn("second question", "second answer")),
            "new question",
        ).toList()

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/messages", request.url.encodedPath)
        assertEquals("test-key", request.headers["x-api-key"])
        assertEquals("2023-06-01", request.headers["anthropic-version"])
        assertEquals("application/json", request.headers["content-type"]?.substringBefore(";"))

        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("claude-sonnet-5-5", body["model"]!!.jsonPrimitive.content)
        assertEquals(ClaudeConnection.SYSTEM_INSTRUCTION, body["system"]!!.jsonPrimitive.content)
        assertEquals(ClaudeConnection.MAX_TOKENS, body["max_tokens"]!!.jsonPrimitive.int)
        assertEquals(true, body["stream"]!!.jsonPrimitive.boolean)
        val pairs = body["messages"]!!.jsonArray.map {
            it.jsonObject["role"]!!.jsonPrimitive.content to it.jsonObject["content"]!!.jsonPrimitive.content
        }
        assertEquals(
            listOf(
                "user" to "first question", "assistant" to "first answer",
                "user" to "second question", "assistant" to "second answer",
                "user" to "new question",
            ),
            pairs,
        )
    }

    @Test
    fun normalStreamBecomesTextPiecesThenFinished() = runBlocking {
        enqueue(sse("end_turn"))
        val events = connection().stream(emptyList(), "hi").toList()
        assertEquals(listOf(ClaudeEvent.Text("Hello"), ClaudeEvent.Text(", watch"), ClaudeEvent.Finished), events)
    }

    @Test
    fun maxTokensStopIsAlsoAFinishedAnswer() = runBlocking {
        enqueue(sse("max_tokens"))
        val events = connection().stream(emptyList(), "hi").toList()
        assertEquals(listOf(ClaudeEvent.Text("Hello"), ClaudeEvent.Text(", watch"), ClaudeEvent.Finished), events)
    }

    private fun enqueueStatus(code: Int, body: String) = server.enqueue(
        MockResponse.Builder().code(code).addHeader("content-type", "application/json").body(body).build()
    )

    private fun events() = runBlocking { connection().stream(emptyList(), "hi").toList() }

    private fun failed(reason: ClaudeFailure) = listOf<ClaudeEvent>(ClaudeEvent.Failed(reason))

    private fun errorJson(type: String, message: String, details: String = "") =
        """{"type":"error","error":{"type":"$type","message":"$message"$details},"request_id":"req_1"}"""

    private fun deltaLine(text: String) =
        """data: {"type": "content_block_delta", "index": 0, "delta": {"type": "text_delta", "text": "$text"}}"""

    @Test
    fun unreachableHostIsNoNetwork() {
        val dead = ClaudeConnection("k", server.url("/").toString().trimEnd('/'))
        server.close() // the port now refuses connections
        val events = runBlocking { dead.stream(emptyList(), "hi").toList() }
        assertEquals(failed(ClaudeFailure.NO_NETWORK), events)
    }

    @Test
    fun serverErrorStatusesAreClaudeError() {
        enqueueStatus(500, errorJson("api_error", "Internal server error"))
        assertEquals(failed(ClaudeFailure.CLAUDE_ERROR), events())
        enqueueStatus(529, errorJson("overloaded_error", "Overloaded"))
        assertEquals(failed(ClaudeFailure.CLAUDE_ERROR), events())
    }

    @Test
    fun statusWithUnreadableBodyIsClaudeError() {
        enqueueStatus(502, "<html>bad gateway</html>")
        assertEquals(failed(ClaudeFailure.CLAUDE_ERROR), events())
    }

    @Test
    fun ordinaryRateLimitIsClaudeError() {
        enqueueStatus(429, errorJson("rate_limit_error", "Number of request tokens has exceeded your per-minute rate limit"))
        assertEquals(failed(ClaudeFailure.CLAUDE_ERROR), events())
    }

    @Test
    fun tierSpendCapIsLimitReached() {
        enqueueStatus(
            429,
            errorJson(
                "rate_limit_error",
                "You have reached your API usage limits: your organization has crossed its monthly API usage threshold.",
                ""","details":{"error_code":"enforced_spend_limit_reached"}""",
            ),
        )
        assertEquals(failed(ClaudeFailure.LIMIT_REACHED), events())
    }

    @Test
    fun spendLimitYouSetIsLimitReached() {
        enqueueStatus(
            400,
            errorJson(
                "invalid_request_error",
                "You have reached your specified workspace API usage limits. You will regain access on 2026-11-01 at 00:00 UTC.",
            ),
        )
        assertEquals(failed(ClaudeFailure.LIMIT_REACHED), events())
    }

    @Test
    fun otherBadRequestIsClaudeError() {
        enqueueStatus(400, errorJson("invalid_request_error", "max_tokens: field required"))
        assertEquals(failed(ClaudeFailure.CLAUDE_ERROR), events())
    }

    @Test
    fun errorEventMidStreamKeepsTextThenIsClaudeError() {
        enqueue(
            deltaLine("Hello") + "\n\n" +
                """data: {"type": "error", "error": {"type": "overloaded_error", "message": "Overloaded"}}""" + "\n\n"
        )
        assertEquals(listOf(ClaudeEvent.Text("Hello"), ClaudeEvent.Failed(ClaudeFailure.CLAUDE_ERROR)), events())
    }

    @Test
    fun malformedEventsAreClaudeErrorNotACrash() {
        val badLines = listOf(
            """data: {"type": "content_block_delta", "index": 0, "delta": {"type": "text_delta"}}""",
            """data: {"type": "content_block_delta", "index": 0}""",
            "data: this is not json",
            "data: [1, 2]",
        )
        for (bad in badLines) {
            enqueue(bad + "\n\n")
            assertEquals(failed(ClaudeFailure.CLAUDE_ERROR), events(), bad)
        }
    }

    @Test
    fun streamEndingWithoutMessageStopAfterTextIsBrokenStream() {
        enqueue(deltaLine("Hello") + "\n\n")
        assertEquals(listOf(ClaudeEvent.Text("Hello"), ClaudeEvent.Failed(ClaudeFailure.BROKEN_STREAM)), events())
    }

    @Test
    fun streamEndingBeforeAnyTextIsBrokenStream() {
        enqueue("""data: {"type": "ping"}""" + "\n\n")
        assertEquals(failed(ClaudeFailure.BROKEN_STREAM), events())
    }

    @Test
    fun connectionDroppedMidStreamIsBrokenStreamAfterTextPieces() {
        server.enqueue(
            MockResponse.Builder()
                .addHeader("content-type", "text/event-stream")
                .chunkedBody((deltaLine("Hello") + "\n\n").repeat(20), 40)
                .onResponseBody(SocketEffect.CloseSocket()) // no terminating chunk, no message_stop
                .build()
        )
        val events = events()
        assertEquals(ClaudeEvent.Failed(ClaudeFailure.BROKEN_STREAM), events.last())
        val pieces = events.dropLast(1)
        assertTrue(pieces.isNotEmpty() && pieces.all { it == ClaudeEvent.Text("Hello") })
    }

    @Test
    fun cancellingTheCollectorStopsTheStreamPromptly() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .addHeader("content-type", "text/event-stream")
                .body(sse("end_turn"))
                .bodyDelay(30, TimeUnit.SECONDS) // headers arrive, then the body stalls
                .build()
        )
        val collector = launch(Dispatchers.Default) { connection().stream(emptyList(), "hi").toList() }
        while (server.requestCount == 0) delay(10) // the request has reached the server
        delay(300) // let the collector block on the stalled body
        val started = System.nanoTime()
        withTimeout(3_000) { collector.cancelAndJoin() }
        assertTrue(collector.isCancelled)
        assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(3))
    }

    @Test
    fun defaultClientWaitsLongerThanChatLogicsFirstWordTimeout() {
        assertTrue(ClaudeConnection.READ_TIMEOUT_SECONDS > 20)
    }
}

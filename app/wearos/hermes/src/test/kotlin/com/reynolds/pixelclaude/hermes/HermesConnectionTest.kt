package com.reynolds.pixelclaude.hermes

import com.reynolds.pixelclaude.chat.ClaudeEvent
import com.reynolds.pixelclaude.chat.ClaudeFailure
import com.reynolds.pixelclaude.chat.Turn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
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
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class HermesConnectionTest {
    private lateinit var server: MockWebServer

    @BeforeEach
    fun start() {
        server = MockWebServer().also { it.start() }
    }

    @AfterEach
    fun stop() {
        server.close()
    }

    private fun chunk(content: String?, finishReason: String? = null): String {
        val delta = if (content == null) "{}" else """{"content": "$content"}"""
        val finish = finishReason?.let { "\"$it\"" } ?: "null"
        return """data: {"id": "chatcmpl-1", "object": "chat.completion.chunk", "created": 1, "model": "hermes-agent", "choices": [{"index": 0, "delta": $delta, "finish_reason": $finish}]}""" + "\n\n"
    }

    private val roleChunk =
        """data: {"id": "chatcmpl-1", "object": "chat.completion.chunk", "model": "hermes-agent", "choices": [{"index": 0, "delta": {"role": "assistant"}, "finish_reason": null}]}""" + "\n\n"

    private fun normalStream() = roleChunk + chunk("Hello") + chunk(", watch") + chunk(null, "stop") + "data: [DONE]\n\n"

    private fun enqueue(body: String) = server.enqueue(
        MockResponse.Builder().addHeader("content-type", "text/event-stream").body(body).build()
    )

    private fun connection(hasNetwork: Boolean = true, silenceTimeoutMillis: Long = 30_000L) =
        HermesConnection(server.url("/").toString().trimEnd('/'), "test-key", { hasNetwork }, silenceTimeoutMillis)

    private fun events() = runBlocking { connection().stream(emptyList(), "hi").toList() }

    private fun failed(reason: ClaudeFailure) = listOf<ClaudeEvent>(ClaudeEvent.Failed(reason))

    private val helloThenFinished =
        listOf(ClaudeEvent.Text("Hello"), ClaudeEvent.Text(", watch"), ClaudeEvent.Finished)

    @Test
    fun requestCarriesUrlBearerModelStreamSystemFirstTurnsInOrderAndNoCap() = runBlocking {
        enqueue(normalStream())
        connection().stream(
            listOf(Turn("first question", "first answer"), Turn("second question", "second answer")),
            "new question",
        ).toList()

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/chat/completions", request.url.encodedPath)
        assertEquals("Bearer test-key", request.headers["Authorization"])
        assertEquals("application/json", request.headers["content-type"]?.substringBefore(";"))

        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("hermes-agent", body["model"]!!.jsonPrimitive.content)
        assertEquals(true, body["stream"]!!.jsonPrimitive.boolean)
        // No max_tokens, and no session, user or conversation field.
        assertEquals(setOf("model", "stream", "messages"), body.keys)
        val pairs = body["messages"]!!.jsonArray.map {
            it.jsonObject["role"]!!.jsonPrimitive.content to it.jsonObject["content"]!!.jsonPrimitive.content
        }
        // No system message: Hermes appends it after the skills, so it overrides them.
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
    fun normalStreamBecomesTextPiecesThenFinishedOnDone() {
        enqueue(normalStream())
        assertEquals(helloThenFinished, events())
    }

    @Test
    fun finishReasonStopEndsTheAnswerWithoutDone() {
        enqueue(chunk("Hello") + chunk(", watch") + chunk(null, "stop"))
        assertEquals(helloThenFinished, events())
    }

    @Test
    fun keepaliveCommentsEventLinesAndProgressEventsAreSkipped() {
        enqueue(
            ": keepalive\n\n" +
                roleChunk +
                "event: hermes.tool.progress\n" +
                """data: {"tool": "search", "emoji": "x", "label": "Searching", "content": "should not show"}""" + "\n\n" +
                ": keepalive\n\n" +
                chunk("Hello") +
                chunk(", watch") +
                chunk(null, "stop") +
                "data: [DONE]\n\n"
        )
        assertEquals(helloThenFinished, events())
    }

    @Test
    fun emptyAndMissingContentIsSkippedNotAnError() {
        enqueue(chunk("") + chunk(null) + chunk("Hello") + chunk(", watch") + "data: [DONE]\n\n")
        assertEquals(helloThenFinished, events())
    }

    @Test
    fun finishReasonLengthIsStillAFinishedAnswer() {
        enqueue(chunk("Hello") + chunk(", watch") + chunk(null, "length") + "data: [DONE]\n\n")
        assertEquals(helloThenFinished, events())
    }

    @Test
    fun finishReasonErrorIsClaudeErrorAfterTheTextSoFar() {
        enqueue(chunk("Hello") + chunk(null, "error") + "data: [DONE]\n\n")
        assertEquals(listOf(ClaudeEvent.Text("Hello"), ClaudeEvent.Failed(ClaudeFailure.CLAUDE_ERROR)), events())
    }

    @Test
    fun blankOrInvalidAddressIsOneClaudeErrorNotAThrow() {
        for (address in listOf("", "not a url")) {
            val events = runBlocking { HermesConnection(address, "k", { true }).stream(emptyList(), "hi").toList() }
            assertEquals(failed(ClaudeFailure.CLAUDE_ERROR), events, "address '$address'")
        }
    }

    @Test
    fun reasoningContentChunksAreSkippedNotShownAsAnswer() {
        val reasoning =
            """data: {"id": "chatcmpl-1", "object": "chat.completion.chunk", "model": "hermes-agent", "choices": [{"index": 0, "delta": {"reasoning_content": "thinking it over"}, "finish_reason": null}]}""" + "\n\n"
        enqueue(roleChunk + reasoning + chunk("Hello") + chunk(", watch") + chunk(null, "stop") + "data: [DONE]\n\n")
        assertEquals(helloThenFinished, events())
    }

    @Test
    fun connectFailureWithoutNetworkIsNoNetwork() {
        val dead = connection(hasNetwork = false)
        server.close() // the port now refuses connections
        val events = runBlocking { dead.stream(emptyList(), "hi").toList() }
        assertEquals(failed(ClaudeFailure.NO_NETWORK), events)
    }

    @Test
    fun connectFailureWithNetworkIsHermesUnreachable() {
        val dead = connection(hasNetwork = true)
        server.close()
        val events = runBlocking { dead.stream(emptyList(), "hi").toList() }
        assertEquals(failed(ClaudeFailure.HERMES_UNREACHABLE), events)
    }

    private fun assertStatusMapsTo(expected: ClaudeFailure, vararg codes: Int) {
        for (code in codes) {
            server.enqueue(MockResponse.Builder().code(code).body("""{"error": {"message": "nope"}}""").build())
            assertEquals(failed(expected), events(), "status $code")
        }
    }

    @Test
    fun status401IsWrongKey() = assertStatusMapsTo(ClaudeFailure.WRONG_KEY, 401)

    @Test
    fun statuses502503504AreHermesUnreachable() =
        assertStatusMapsTo(ClaudeFailure.HERMES_UNREACHABLE, 502, 503, 504)

    @Test
    fun otherNonSuccessStatusesAreClaudeError() = assertStatusMapsTo(ClaudeFailure.CLAUDE_ERROR, 400, 429, 500)

    @Test
    fun silenceLongerThanTheTimeoutIsTooSlow() {
        server.enqueue(
            MockResponse.Builder()
                .addHeader("content-type", "text/event-stream")
                .body(normalStream())
                .bodyDelay(5, TimeUnit.SECONDS) // headers arrive, then nothing
                .build()
        )
        val events = runBlocking {
            withTimeout(4_000) { connection(silenceTimeoutMillis = 300).stream(emptyList(), "hi").toList() }
        }
        assertEquals(failed(ClaudeFailure.TOO_SLOW), events)
    }

    @Test
    fun headersHeldBackLongerThanTheTimeoutIsTooSlow() {
        server.enqueue(
            MockResponse.Builder()
                .addHeader("content-type", "text/event-stream")
                .body(normalStream())
                .headersDelay(5, TimeUnit.SECONDS)
                .build()
        )
        val events = runBlocking {
            withTimeout(4_000) { connection(silenceTimeoutMillis = 300).stream(emptyList(), "hi").toList() }
        }
        assertEquals(failed(ClaudeFailure.TOO_SLOW), events)
    }

    @Test
    fun keepalivesKeepASlowAnswerAlive() {
        // A hand-rolled server: MockWebServer cannot pause between body writes. A keepalive every 200 ms keeps
        // the whole Answer going for over a second against a 600 ms silence timeout, though no single gap is long.
        val answer = chunk("Hello") + chunk(", watch") + chunk(null, "stop") + "data: [DONE]\n\n"
        ServerSocket(0).use { listener ->
            val serving = thread {
                listener.accept().use { socket ->
                    // Read the whole request (headers and body) first, so closing the socket cannot reset the reply.
                    val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    var contentLength = 0
                    while (true) {
                        val header = input.readLine()
                        if (header.isNullOrEmpty()) break
                        if (header.startsWith("content-length:", ignoreCase = true)) {
                            contentLength = header.substringAfter(':').trim().toInt()
                        }
                    }
                    input.skip(contentLength.toLong())
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\ncontent-type: text/event-stream\r\nconnection: close\r\n\r\n".toByteArray())
                    repeat(6) {
                        out.write(": keepalive\n\n".toByteArray())
                        out.flush()
                        Thread.sleep(200)
                    }
                    out.write(answer.toByteArray())
                    out.flush()
                }
            }
            val connection = HermesConnection("http://localhost:${listener.localPort}", "k", { true }, 600)
            val started = System.nanoTime()
            val events = runBlocking { connection.stream(emptyList(), "hi").toList() }
            serving.join()
            assertEquals(helloThenFinished, events)
            assertTrue(System.nanoTime() - started > TimeUnit.MILLISECONDS.toNanos(1_000))
        }
    }

    @Test
    fun malformedDataIsClaudeErrorNotACrash() {
        val badLines = listOf(
            "data: this is not json",
            "data: [1, 2]",
            """data: {"choices": []}""",
            """data: {"id": "x"}""",
        )
        for (bad in badLines) {
            enqueue(bad + "\n\n")
            assertEquals(failed(ClaudeFailure.CLAUDE_ERROR), events(), bad)
        }
    }

    @Test
    fun streamEndingWithoutDoneOrFinishReasonIsBrokenStream() {
        enqueue(chunk("Hello"))
        assertEquals(listOf(ClaudeEvent.Text("Hello"), ClaudeEvent.Failed(ClaudeFailure.BROKEN_STREAM)), events())
    }

    @Test
    fun streamEndingBeforeAnyTextIsBrokenStream() {
        enqueue(": keepalive\n\n")
        assertEquals(failed(ClaudeFailure.BROKEN_STREAM), events())
    }

    @Test
    fun connectionDroppedMidStreamIsBrokenStreamAfterTextPieces() {
        server.enqueue(
            MockResponse.Builder()
                .addHeader("content-type", "text/event-stream")
                .chunkedBody(chunk("Hello").repeat(20), 40)
                .onResponseBody(SocketEffect.CloseSocket()) // no terminating chunk, no [DONE]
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
                .body(normalStream())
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
}

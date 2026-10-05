package com.reynolds.pixelclaude.claude

import com.reynolds.pixelclaude.chat.ClaudeEvent
import com.reynolds.pixelclaude.chat.Turn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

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
}

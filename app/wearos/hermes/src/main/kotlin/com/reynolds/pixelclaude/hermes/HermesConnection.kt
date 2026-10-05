package com.reynolds.pixelclaude.hermes

import com.reynolds.pixelclaude.chat.ClaudeEvent
import com.reynolds.pixelclaude.chat.ClaudeFailure
import com.reynolds.pixelclaude.chat.ClaudePort
import com.reynolds.pixelclaude.chat.Turn
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Call
import okhttp3.Connection
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Streams a Hermes (OpenAI-compatible chat completions) reply as [ClaudeEvent]s. Cancelling the collector cancels
 * the HTTP call. Network and server problems never throw: each becomes exactly one [ClaudeEvent.Failed], then the
 * Flow completes.
 */
class HermesConnection(
    private val baseUrl: String,
    private val apiKey: String,
    /** Whether the watch has a network at all; tells "No network." from "Hermes unreachable." */
    private val hasNetwork: () -> Boolean,
    /** How long Hermes may stay silent (not even a keepalive) before the Answer is too slow. */
    silenceTimeoutMillis: Long = SILENCE_TIMEOUT_MILLIS,
) : ClaudePort {
    private val client = OkHttpClient.Builder()
        .readTimeout(silenceTimeoutMillis, TimeUnit.MILLISECONDS)
        .build()

    override fun stream(earlierTurns: List<Turn>, question: String): Flow<ClaudeEvent> = flow {
        // A blank or malformed address (no config file) is a server problem, not a throw.
        val request = buildRequest(earlierTurns, question)
        if (request == null) {
            emit(ClaudeEvent.Failed(ClaudeFailure.CLAUDE_ERROR))
            return@flow
        }
        // Tells a timeout while connecting (unreachable) from one after connecting (too slow).
        var connected = false
        val call = client.newBuilder()
            .eventListener(object : EventListener() {
                override fun connectionAcquired(call: Call, connection: Connection) {
                    connected = true
                }
            })
            .build()
            .newCall(request)
        coroutineScope {
            // The reads below block, so cancel the call itself to unblock them the moment the collector is
            // cancelled. (Job.invokeOnCompletion would only fire once the blocked read had already returned.)
            val callCanceller = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    call.cancel()
                }
            }
            var failure: ClaudeFailure? = null
            val response = try {
                call.execute()
            } catch (_: SocketTimeoutException) {
                // An IOException subclass, so it must be caught first. Once connected, the read timeout also
                // covers waiting for the response headers: that is Hermes being slow, not unreachable.
                failure = if (connected) ClaudeFailure.TOO_SLOW else unreachable()
                null
            } catch (_: IOException) {
                failure = unreachable()
                null
            }
            response?.use {
                if (!it.isSuccessful) {
                    failure = when (it.code) {
                        401 -> ClaudeFailure.WRONG_KEY
                        502, 503, 504 -> ClaudeFailure.HERMES_UNREACHABLE
                        else -> ClaudeFailure.CLAUDE_ERROR
                    }
                } else {
                    val source = it.body.source()
                    var finished = false
                    var inNamedEvent = false
                    while (!finished && failure == null) {
                        var silent = false
                        val line = try {
                            source.readUtf8Line()
                        } catch (_: SocketTimeoutException) {
                            silent = true
                            null
                        } catch (_: IOException) {
                            null
                        }
                        if (line == null) {
                            failure = if (silent) ClaudeFailure.TOO_SLOW else ClaudeFailure.BROKEN_STREAM
                        } else {
                            // A named event (`event: hermes.tool.progress`) owns the data lines up to the blank line.
                            if (line.isEmpty()) inNamedEvent = false
                            if (line.startsWith(EVENT_PREFIX)) inNamedEvent = true
                            if (!inNamedEvent) {
                                when (val step = parseLine(line)) {
                                    is Step.Piece -> {
                                        if (step.text.isNotEmpty()) emit(ClaudeEvent.Text(step.text))
                                        if (step.ends) finished = true
                                    }
                                    Step.Problem -> failure = ClaudeFailure.CLAUDE_ERROR
                                    Step.Skip -> Unit
                                }
                            }
                        }
                    }
                }
            }
            // A cancelled collector must see cancellation, not a Failed caused by our own call.cancel().
            currentCoroutineContext().ensureActive()
            emit(failure?.let { ClaudeEvent.Failed(it) } ?: ClaudeEvent.Finished)
            callCanceller.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun unreachable() = if (hasNetwork()) ClaudeFailure.HERMES_UNREACHABLE else ClaudeFailure.NO_NETWORK

    private sealed interface Step {
        /** [text] may be empty; [ends] is true when this chunk (or `[DONE]`) ends the Answer. */
        data class Piece(val text: String, val ends: Boolean) : Step
        data object Problem : Step
        data object Skip : Step
    }

    /**
     * Turns one SSE line into a [Step]. Comment lines (`: keepalive`), `event:` lines and blanks are skipped.
     * Malformed data is a [Step.Problem], never an exception.
     */
    private fun parseLine(line: String): Step {
        if (!line.startsWith(DATA_PREFIX)) return Step.Skip
        val payload = line.removePrefix(DATA_PREFIX).trim()
        if (payload == DONE) return Step.Piece("", ends = true)
        return try {
            val choice = Json.parseToJsonElement(payload).jsonObject["choices"]!!.jsonArray[0].jsonObject
            val text = choice["delta"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
            val finishReason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull
            when (finishReason) {
                null -> Step.Piece(text, ends = false)
                "error" -> Step.Problem
                else -> Step.Piece(text, ends = true)
            }
        } catch (_: SerializationException) {
            Step.Problem
        } catch (_: IllegalArgumentException) { // not an object / primitive
            Step.Problem
        } catch (_: IllegalStateException) {
            Step.Problem
        } catch (_: NullPointerException) { // no choices
            Step.Problem
        } catch (_: IndexOutOfBoundsException) { // empty choices
            Step.Problem
        }
    }

    private fun buildRequest(earlierTurns: List<Turn>, question: String): Request? {
        val url = "${baseUrl.trimEnd('/')}/v1/chat/completions".toHttpUrlOrNull() ?: return null
        val body = buildJsonObject {
            put("model", MODEL)
            put("stream", true)
            put("messages", buildJsonArray {
                add(message("system", SYSTEM_INSTRUCTION))
                for (turn in earlierTurns) {
                    add(message("user", turn.question))
                    add(message("assistant", turn.answer))
                }
                add(message("user", question))
            })
        }
        return Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    private fun message(role: String, content: String) = buildJsonObject {
        put("role", role)
        put("content", JsonPrimitive(content))
    }

    companion object {
        /** What GET /v1/models returns by default (gateway/platforms/api_server.py:1323-1331, :2295). */
        const val MODEL = "hermes-agent"
        const val SYSTEM_INSTRUCTION =
            "You answer on a smartwatch. Reply in 1 to 3 short sentences, about 50 words at most, " +
                "in plain text with no markdown, lists or headings."
        /** Keepalive comment lines are bytes, so they reset it; only real silence trips it. */
        const val SILENCE_TIMEOUT_MILLIS = 30_000L
        private const val DATA_PREFIX = "data:"
        private const val EVENT_PREFIX = "event:"
        private const val DONE = "[DONE]"
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}

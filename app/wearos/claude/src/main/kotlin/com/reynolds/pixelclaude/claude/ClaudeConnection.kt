package com.reynolds.pixelclaude.claude

import com.reynolds.pixelclaude.chat.ClaudeEvent
import com.reynolds.pixelclaude.chat.ClaudeFailure
import com.reynolds.pixelclaude.chat.ClaudePort
import com.reynolds.pixelclaude.chat.Turn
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Streams a Claude Messages API reply as [ClaudeEvent]s. Cancelling the collector cancels the HTTP call.
 * Network and API problems never throw: each becomes exactly one [ClaudeEvent.Failed], then the Flow completes.
 */
class ClaudeConnection(
    private val apiKey: String,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = defaultClient(),
) : ClaudePort {

    override fun stream(earlierTurns: List<Turn>, question: String): Flow<ClaudeEvent> = flow {
        val call = client.newCall(buildRequest(earlierTurns, question))
        coroutineScope {
            // The reads below block, so cancel the call itself to unblock them the moment the collector is
            // cancelled. (Job.invokeOnCompletion would only fire once the blocked read had already returned.)
            val callCanceller = launch {
                try {
                    awaitCancellation()
                } finally {
                    call.cancel()
                }
            }
            var failure: ClaudeFailure? = null
            val response = try {
                call.execute()
            } catch (_: IOException) {
                failure = ClaudeFailure.NO_NETWORK
                null
            }
            response?.use {
                if (!it.isSuccessful) {
                    failure = failureForStatus(it.code, readBody(it))
                } else {
                    val source = it.body.source()
                    var finished = false
                    while (!finished && failure == null) {
                        val line = try {
                            source.readUtf8Line()
                        } catch (_: IOException) {
                            null
                        }
                        if (line == null) {
                            failure = ClaudeFailure.BROKEN_STREAM
                        } else {
                            when (val step = parseLine(line)) {
                                is Step.Piece -> emit(ClaudeEvent.Text(step.text))
                                Step.End -> finished = true
                                Step.Problem -> failure = ClaudeFailure.CLAUDE_ERROR
                                Step.Skip -> Unit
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

    private sealed interface Step {
        data class Piece(val text: String) : Step
        data object End : Step
        data object Problem : Step
        data object Skip : Step
    }

    /** Turns one SSE line into a [Step]. Malformed or unrecognised data is a [Step.Problem], never an exception. */
    private fun parseLine(line: String): Step {
        if (!line.startsWith(DATA_PREFIX)) return Step.Skip
        return try {
            val data = Json.parseToJsonElement(line.removePrefix(DATA_PREFIX).trim()).jsonObject
            when (data["type"]?.jsonPrimitive?.contentOrNull) {
                "content_block_delta" -> {
                    val delta = data["delta"]!!.jsonObject
                    if (delta["type"]?.jsonPrimitive?.contentOrNull == "text_delta") {
                        Step.Piece(delta["text"]!!.jsonPrimitive.content)
                    } else {
                        Step.Skip
                    }
                }
                "message_stop" -> Step.End
                "error" -> Step.Problem
                else -> Step.Skip
            }
        } catch (_: SerializationException) {
            Step.Problem
        } catch (_: IllegalArgumentException) { // not an object / primitive
            Step.Problem
        } catch (_: IllegalStateException) {
            Step.Problem
        } catch (_: NullPointerException) { // delta without text
            Step.Problem
        }
    }

    private fun readBody(response: Response): String =
        try {
            response.body.string()
        } catch (_: IOException) {
            ""
        }

    /**
     * Spend limits per https://platform.claude.com/docs/en/api/rate-limits#reaching-your-spend-cap :
     * a tier cap is HTTP 429 with `error.details.error_code` = `enforced_spend_limit_reached`;
     * a limit you set is HTTP 400 `invalid_request_error` whose message begins
     * "You have reached your specified (workspace) API usage limits".
     */
    private fun failureForStatus(code: Int, body: String): ClaudeFailure {
        val error = try {
            Json.parseToJsonElement(body).jsonObject["error"]?.jsonObject
        } catch (_: Exception) {
            null
        }
        val message = error?.get("message")?.jsonPrimitive?.contentOrNull.orEmpty()
        val errorCode = error?.get("details")?.jsonObject?.get("error_code")?.jsonPrimitive?.contentOrNull
        val isLimit = when (code) {
            429 -> errorCode == "enforced_spend_limit_reached"
            400 -> message.startsWith("You have reached your specified")
            else -> false
        }
        return if (isLimit) ClaudeFailure.LIMIT_REACHED else ClaudeFailure.CLAUDE_ERROR
    }

    private fun buildRequest(earlierTurns: List<Turn>, question: String): Request {
        val body = buildJsonObject {
            put("model", MODEL)
            put("system", SYSTEM_INSTRUCTION)
            put("max_tokens", MAX_TOKENS)
            put("stream", true)
            put("messages", buildJsonArray {
                for (turn in earlierTurns) {
                    add(message("user", turn.question))
                    add(message("assistant", turn.answer))
                }
                add(message("user", question))
            })
        }
        return Request.Builder()
            .url("$baseUrl/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    private fun message(role: String, content: String) = buildJsonObject {
        put("role", role)
        put("content", JsonPrimitive(content))
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.anthropic.com"
        const val MODEL = "claude-sonnet-5-5"
        const val ANTHROPIC_VERSION = "2023-06-01"
        const val MAX_TOKENS = 200
        const val SYSTEM_INSTRUCTION =
            "You answer on a smartwatch. Reply in 1 to 3 short sentences, about 50 words at most, " +
                "in plain text with no markdown, lists or headings."
        /** Longer than Chat logic's 20 s first-word timeout, so Chat logic owns the "too slow" rule. */
        const val READ_TIMEOUT_SECONDS = 60L
        private fun defaultClient() = OkHttpClient.Builder().readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS).build()
        private const val DATA_PREFIX = "data:"
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}

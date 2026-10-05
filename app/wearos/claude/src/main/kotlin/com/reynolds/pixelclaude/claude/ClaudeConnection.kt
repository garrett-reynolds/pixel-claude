package com.reynolds.pixelclaude.claude

import com.reynolds.pixelclaude.chat.ClaudeEvent
import com.reynolds.pixelclaude.chat.ClaudePort
import com.reynolds.pixelclaude.chat.Turn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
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
import java.io.IOException

/** Streams a Claude Messages API reply as [ClaudeEvent]s. Cancelling the collector cancels the HTTP call. */
class ClaudeConnection(
    private val apiKey: String,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = OkHttpClient(),
) : ClaudePort {

    override fun stream(earlierTurns: List<Turn>, question: String): Flow<ClaudeEvent> = flow {
        val call = client.newCall(buildRequest(earlierTurns, question))
        // The read below blocks, so cancel the call itself to unblock it when the collector is cancelled.
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw IOException("Claude replied HTTP ${response.code}")
                val source = response.body.source()
                var finished = false
                while (!finished) {
                    val line = source.readUtf8Line() ?: throw IOException("Stream ended before message_stop")
                    if (!line.startsWith(DATA_PREFIX)) continue
                    val data = Json.parseToJsonElement(line.removePrefix(DATA_PREFIX).trim()).jsonObject
                    when (data["type"]?.jsonPrimitive?.contentOrNull) {
                        "content_block_delta" -> {
                            val delta = data["delta"]?.jsonObject
                            if (delta?.get("type")?.jsonPrimitive?.contentOrNull == "text_delta") {
                                emit(ClaudeEvent.Text(delta["text"]!!.jsonPrimitive.content))
                            }
                        }
                        "message_stop" -> finished = true
                    }
                }
                emit(ClaudeEvent.Finished)
            }
        } finally {
            cancelHandle.dispose()
        }
    }.flowOn(Dispatchers.IO)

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
        private const val DATA_PREFIX = "data:"
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}

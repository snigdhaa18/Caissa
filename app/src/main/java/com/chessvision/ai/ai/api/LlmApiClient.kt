package com.chessvision.ai.ai.api

import com.chessvision.ai.utils.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

@Serializable
data class ChatMessageDto(
    val role: String,
    val content: String
)

@Serializable
data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessageDto>,
    val temperature: Double = 0.25,
    @SerialName("max_tokens") val maxTokens: Int = 900
)

@Serializable
data class ChatChoiceDto(
    val message: ChatMessageDto? = null
)

@Serializable
data class ChatCompletionResponse(
    val choices: List<ChatChoiceDto> = emptyList()
)

@Serializable
data class TtsSpeechRequest(
    val model: String = "tts-1",
    val input: String,
    val voice: String = "nova",
    @SerialName("response_format") val responseFormat: String = "mp3"
)

class LlmApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
) {
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun completeChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessageDto>,
        temperature: Double = 0.25
    ): AppResult<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AppResult.Error("AI API key is not configured.")
        }
        val endpoint = "${baseUrl.trim().trimEnd('/')}/chat/completions"
        val bodyObj = ChatCompletionRequest(
            model = model.ifBlank { "gpt-4o-mini" },
            messages = messages,
            temperature = temperature
        )
        val bodyJson = json.encodeToString(bodyObj)

        try {
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toRequestBody(mediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext AppResult.Error(
                        "LLM API returned HTTP ${response.code}: ${raw.take(240)}"
                    )
                }
                val parsed = json.decodeFromString<ChatCompletionResponse>(raw)
                val content = parsed.choices.firstOrNull()?.message?.content?.trim()
                if (content.isNullOrBlank()) {
                    AppResult.Error("LLM API returned an empty response.")
                } else {
                    AppResult.Success(content)
                }
            }
        } catch (e: Exception) {
            AppResult.Error("LLM API request failed: ${e.message ?: "network error"}", e)
        }
    }

    suspend fun testConnection(baseUrl: String, apiKey: String, model: String): AppResult<String> {
        return completeChat(
            baseUrl = baseUrl,
            apiKey = apiKey,
            model = model,
            messages = listOf(
                ChatMessageDto("system", "Reply with OK."),
                ChatMessageDto("user", "ping")
            ),
            temperature = 0.0
        )
    }

    suspend fun synthesizeSpeech(
        baseUrl: String,
        apiKey: String,
        input: String,
        voice: String = "nova"
    ): AppResult<ByteArray> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AppResult.Error("AI API key is not configured.")
        }
        val endpoint = "${baseUrl.trim().trimEnd('/')}/audio/speech"
        val bodyJson = json.encodeToString(
            TtsSpeechRequest(
                model = "tts-1",
                input = input,
                voice = voice
            )
        )
        try {
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toRequestBody(mediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val bytes = response.body?.bytes() ?: ByteArray(0)
                if (!response.isSuccessful || bytes.isEmpty()) {
                    AppResult.Error("TTS HTTP ${response.code}")
                } else {
                    AppResult.Success(bytes)
                }
            }
        } catch (e: Exception) {
            AppResult.Error("TTS failed: ${e.message ?: "network error"}", e)
        }
    }
}

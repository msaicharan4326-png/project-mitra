package com.mitra.assistant.ai

import com.mitra.assistant.data.AiProviderType
import com.mitra.assistant.data.CommandIntent
import com.mitra.assistant.data.Direction
import com.mitra.assistant.data.ScrollDirection
import com.mitra.assistant.data.SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class AiProviderResponse(
    val intent: CommandIntent,
    val replyText: String,
    val rawJson: String? = null
)

/**
 * Real HTTP client for configurable AI providers:
 * - Google Gemini (REST generateContent)
 * - OpenAI (Chat Completions)
 * - Anthropic Claude (Messages API)
 * - Local Ollama / LM Studio (OpenAI-compatible endpoint)
 *
 * Security:
 * - Cloud providers strictly require HTTPS URLs.
 * - API keys are passed only via provider headers, never logged.
 * - In-flight requests can be immediately aborted via [cancelActiveRequest].
 */
class AiProviderClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
) {

    private val activeCall = AtomicReference<Call?>(null)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun cancelActiveRequest() {
        activeCall.getAndSet(null)?.cancel()
    }

    suspend fun processWithProvider(
        provider: AiProviderType,
        model: String,
        endpoint: String,
        apiKey: String,
        userText: String,
        languageHint: String
    ): Result<AiProviderResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedEndpoint = endpoint.trim().trimEnd('/').ifEmpty { provider.defaultEndpoint }
            val trimmedModel = model.trim().ifEmpty { provider.defaultModel }

            if (provider.requiresApiKey && apiKey.isBlank()) {
                throw IllegalStateException(
                    "No API key configured for ${provider.displayName}. Add one in Settings."
                )
            }

            val isLoopbackHttp = trimmedEndpoint.startsWith("http://localhost") ||
                trimmedEndpoint.startsWith("http://127.0.0.1") ||
                trimmedEndpoint.startsWith("http://10.0.2.2")

            if (!trimmedEndpoint.startsWith("https://") &&
                !(provider == AiProviderType.OLLAMA_LOCAL && isLoopbackHttp)
            ) {
                throw SecurityException(
                    "For security, all remote AI endpoints must use HTTPS (plain HTTP is allowed only for localhost/127.0.0.1/10.0.2.2)."
                )
            }

            val request = when (provider) {
                AiProviderType.GEMINI -> buildGeminiRequest(trimmedEndpoint, trimmedModel, apiKey, userText, languageHint)
                AiProviderType.OPENAI, AiProviderType.OLLAMA_LOCAL ->
                    buildOpenAiRequest(trimmedEndpoint, trimmedModel, apiKey, userText, languageHint)
                AiProviderType.CLAUDE -> buildClaudeRequest(trimmedEndpoint, trimmedModel, apiKey, userText, languageHint)
                AiProviderType.LOCAL_RULE_ENGINE ->
                    throw IllegalArgumentException("Local rule engine does not use network calls.")
            }

            val call = httpClient.newCall(request)
            activeCall.set(call)
            try {
                call.execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val safeErr = extractErrorMessage(bodyStr, response.code)
                        throw IllegalStateException("${provider.displayName} error: $safeErr")
                    }
                    val textOutput = extractProviderText(provider, bodyStr)
                    parseStructuredResponse(textOutput, userText)
                }
            } finally {
                activeCall.compareAndSet(call, null)
            }
        }
    }

    private fun buildGeminiRequest(
        endpoint: String,
        model: String,
        apiKey: String,
        userText: String,
        languageHint: String
    ): Request {
        val url = "$endpoint/v1beta/models/$model:generateContent"
        val body = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", "Language hint: $languageHint\nUser: $userText")
                            )
                        )
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.2)
                    .put("maxOutputTokens", 300)
            )
        }
        return Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()
    }

    private fun buildOpenAiRequest(
        endpoint: String,
        model: String,
        apiKey: String,
        userText: String,
        languageHint: String
    ): Request {
        val url = if (endpoint.endsWith("/chat/completions")) endpoint else "$endpoint/chat/completions"
        val body = JSONObject().apply {
            put("model", model)
            put("temperature", 0.2)
            put("max_tokens", 300)
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                    .put(
                        JSONObject().put("role", "user")
                            .put("content", "Language hint: $languageHint\nUser: $userText")
                    )
            )
        }
        val builder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMediaType))
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        return builder.build()
    }

    private fun buildClaudeRequest(
        endpoint: String,
        model: String,
        apiKey: String,
        userText: String,
        languageHint: String
    ): Request {
        val url = if (endpoint.endsWith("/messages")) endpoint else "$endpoint/messages"
        val body = JSONObject().apply {
            put("model", model)
            put("max_tokens", 300)
            put("system", SYSTEM_PROMPT)
            put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user")
                        .put("content", "Language hint: $languageHint\nUser: $userText")
                )
            )
        }
        return Request.Builder()
            .url(url)
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()
    }

    companion object {
        const val SYSTEM_PROMPT = """
You are Project Mitra, a privacy-first bilingual (English and Telugu) Android assistant.
Return ONLY a valid JSON object (no markdown fences) with this schema:
{
  "intent": "open_app|volume_up|volume_down|mute|unmute|brightness_up|brightness_down|scroll_up|scroll_down|back|home|screenshot|tap|enter_text|search_google|search_youtube|tell_time|set_alarm|stop|send_message|delete|payment|reply",
  "target": "string or empty",
  "text": "string or empty",
  "reply": "concise natural spoken reply in the user's language (English or Telugu)"
}
Never advise bypassing security, passwords, or payment screens. If unclear, use intent "reply" and ask a brief clarifying question.
"""

        internal fun extractProviderText(provider: AiProviderType, responseJson: String): String {
            val root = JSONObject(responseJson)
            return when (provider) {
                AiProviderType.GEMINI -> {
                    val candidates = root.optJSONArray("candidates") ?: JSONArray()
                    val first = candidates.optJSONObject(0)
                    val content = first?.optJSONObject("content")
                    val parts = content?.optJSONArray("parts")
                    parts?.optJSONObject(0)?.optString("text").orEmpty()
                }
                AiProviderType.OPENAI, AiProviderType.OLLAMA_LOCAL -> {
                    val choices = root.optJSONArray("choices") ?: JSONArray()
                    choices.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                }
                AiProviderType.CLAUDE -> {
                    val content = root.optJSONArray("content") ?: JSONArray()
                    content.optJSONObject(0)?.optString("text").orEmpty()
                }
                AiProviderType.LOCAL_RULE_ENGINE -> ""
            }.trim()
        }

        internal fun parseStructuredResponse(rawText: String, originalUserText: String): AiProviderResponse {
            val cleaned = rawText
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            val obj = runCatching { JSONObject(cleaned) }.getOrNull()
            if (obj == null) {
                val spoken = rawText.ifBlank { "I didn't receive a response from the AI provider." }
                return AiProviderResponse(
                    intent = CommandIntent.ReplyOnly(spoken),
                    replyText = spoken
                )
            }

            val intentStr = obj.optString("intent", "reply").lowercase()
            val target = obj.optString("target", "").trim()
            val text = obj.optString("text", "").trim()
            val reply = obj.optString("reply", "").trim()

            val intent = when (intentStr) {
                "open_app" -> if (target.isNotEmpty()) CommandIntent.OpenApp(target) else CommandIntent.ReplyOnly(reply)
                "volume_up" -> CommandIntent.AdjustVolume(Direction.UP)
                "volume_down" -> CommandIntent.AdjustVolume(Direction.DOWN)
                "mute" -> CommandIntent.SetMute(true)
                "unmute" -> CommandIntent.SetMute(false)
                "brightness_up" -> CommandIntent.AdjustBrightness(Direction.UP)
                "brightness_down" -> CommandIntent.AdjustBrightness(Direction.DOWN)
                "scroll_up" -> CommandIntent.Scroll(ScrollDirection.UP)
                "scroll_down" -> CommandIntent.Scroll(ScrollDirection.DOWN)
                "back" -> CommandIntent.NavigateBack
                "home" -> CommandIntent.NavigateHome
                "screenshot" -> CommandIntent.TakeScreenshot
                "tap" -> if (target.isNotEmpty()) CommandIntent.TapElement(target) else CommandIntent.ReplyOnly(reply)
                "enter_text" -> if (text.isNotEmpty()) CommandIntent.EnterText(text, target.ifEmpty { null }) else CommandIntent.ReplyOnly(reply)
                "search_google" -> if (text.isNotEmpty() || target.isNotEmpty()) {
                    CommandIntent.SearchWeb(text.ifEmpty { target }, SearchEngine.GOOGLE)
                } else CommandIntent.ReplyOnly(reply)
                "search_youtube" -> if (text.isNotEmpty() || target.isNotEmpty()) {
                    CommandIntent.SearchWeb(text.ifEmpty { target }, SearchEngine.YOUTUBE)
                } else CommandIntent.ReplyOnly(reply)
                "tell_time" -> CommandIntent.TellTime(includeDate = false)
                "stop" -> CommandIntent.StopListening
                "send_message" -> CommandIntent.SendMessage(null, target.ifEmpty { null }, text.ifEmpty { originalUserText })
                "delete" -> CommandIntent.DeleteAction(originalUserText)
                "payment" -> CommandIntent.PaymentAction(originalUserText)
                else -> CommandIntent.ReplyOnly(reply.ifEmpty { cleaned })
            }

            return AiProviderResponse(
                intent = intent,
                replyText = reply.ifEmpty { "Done." },
                rawJson = cleaned
            )
        }

        private fun extractErrorMessage(bodyStr: String, statusCode: Int): String {
            val fromJson = runCatching {
                val obj = JSONObject(bodyStr)
                obj.optJSONObject("error")?.optString("message")
                    ?.takeIf { it.isNotBlank() }
                    ?: obj.optString("message").takeIf { it.isNotBlank() }
            }.getOrNull()
            return fromJson ?: "HTTP $statusCode"
        }
    }
}

package com.alam.phoneagent.llm

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Universal multi-protocol LLM HTTP client.
 * Supports OpenAI-Compatible (OpenAI/OpenRouter/Groq/DeepSeek/Mistral/Together/Custom),
 * Google Gemini Native, and Anthropic Claude Native — including optional vision screenshots
 * and dynamic model discovery (/models).
 */
class UniversalLlmClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun generate(
        profile: ApiProviderProfile,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String? = null
    ): Result<LlmResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val base = profile.baseUrl.trim().trimEnd('/')
            require(base.startsWith("https://")) {
                "Base URL must start with https:// (secure transport enforced)."
            }
            require(profile.modelId.isNotBlank()) { "Model ID is empty." }

            val start = System.currentTimeMillis()
            val useImage = imageBase64Jpeg != null && profile.supportsVision

            val request = when (profile.protocol) {
                ProviderProtocol.OPENAI_COMPATIBLE -> buildOpenAiRequest(
                    profile, apiKey, base, systemPrompt, userPrompt, if (useImage) imageBase64Jpeg else null
                )
                ProviderProtocol.GEMINI_NATIVE -> buildGeminiRequest(
                    profile, apiKey, base, systemPrompt, userPrompt, if (useImage) imageBase64Jpeg else null
                )
                ProviderProtocol.ANTHROPIC_NATIVE -> buildAnthropicRequest(
                    profile, apiKey, base, systemPrompt, userPrompt, if (useImage) imageBase64Jpeg else null
                )
            }

            client.newCall(request).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val snippet = rawBody.take(300)
                    error("HTTP ${resp.code}: $snippet")
                }
                val text = when (profile.protocol) {
                    ProviderProtocol.OPENAI_COMPATIBLE -> parseOpenAiResponse(rawBody)
                    ProviderProtocol.GEMINI_NATIVE -> parseGeminiResponse(rawBody)
                    ProviderProtocol.ANTHROPIC_NATIVE -> parseAnthropicResponse(rawBody)
                }
                LlmResponse(
                    text = text.trim(),
                    latencyMs = System.currentTimeMillis() - start,
                    modelUsed = profile.modelId
                )
            }
        }
    }

    suspend fun testConnection(profile: ApiProviderProfile, apiKey: String): Result<LlmResponse> {
        return generate(
            profile = profile,
            apiKey = apiKey,
            systemPrompt = "Reply with only OK.",
            userPrompt = "Ping",
            imageBase64Jpeg = null
        )
    }

    /**
     * Ultra-fast direct WAV speech transcription used by ContinuousVadRecorder so
     * Live Mode stays 100% beep-free and never blinks the mic on/off!
     */
    suspend fun transcribeAudioWav(
        profile: ApiProviderProfile,
        apiKey: String,
        wavBytes: ByteArray,
        languageTag: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = profile.baseUrl.trim().trimEnd('/')
            require(base.startsWith("https://")) { "Base URL must start with https://" }

            val request = when {
                profile.protocol == ProviderProtocol.GEMINI_NATIVE -> {
                    val cleanModel = profile.modelId.removePrefix("models/")
                    val url = "$base/models/$cleanModel:generateContent"
                    val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
                    val genCfg = JSONObject()
                        .put("temperature", 0.0)
                        .put("maxOutputTokens", 64)
                    if (cleanModel.contains("2.5-flash")) {
                        genCfg.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                    }
                    val parts = JSONArray().apply {
                        put(
                            JSONObject().put(
                                "text",
                                "Transcribe only the exact spoken words in English, Hindi, or Hinglish. " +
                                    "Output ONLY the spoken transcript, no quotes or commentary. " +
                                    "If there is only silence, breathing, tapping, or faint background noise, return strictly empty string."
                            )
                        )
                        put(
                            JSONObject().put(
                                "inline_data",
                                JSONObject()
                                    .put("mime_type", "audio/wav")
                                    .put("data", b64)
                            )
                        )
                    }
                    val body = JSONObject()
                        .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                        .put("generationConfig", genCfg)
                    Request.Builder()
                        .url(url)
                        .post(body.toString().toRequestBody(jsonMedia))
                        .also { applyAuthAndHeaders(it, profile, apiKey) }
                        .build()
                }
                base.contains("api.groq.com") || base.contains("api.openai.com") -> {
                    val url = "$base/audio/transcriptions"
                    val model = if (base.contains("api.groq.com")) "whisper-large-v3-turbo" else "whisper-1"
                    val mpBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
                        .addFormDataPart(
                            "file",
                            "speech.wav",
                            wavBytes.toRequestBody("audio/wav".toMediaType())
                        )
                        .addFormDataPart("model", model)
                        .addFormDataPart("temperature", "0")
                    if (languageTag.startsWith("hi")) {
                        mpBuilder.addFormDataPart("language", "hi")
                    }
                    Request.Builder()
                        .url(url)
                        .post(mpBuilder.build())
                        .also { applyAuthAndHeaders(it, profile, apiKey) }
                        .build()
                }
                base.contains("openrouter.ai") && profile.modelId.lowercase().contains("gemini") -> {
                    val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
                    val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
                    val contentArr = JSONArray().apply {
                        put(
                            JSONObject().put("type", "text").put(
                                "text",
                                "Transcribe only the exact spoken words in English, Hindi, or Hinglish. " +
                                    "Output ONLY the transcript text. If silent/noise, output empty."
                            )
                        )
                        put(
                            JSONObject().put("type", "input_audio").put(
                                "input_audio",
                                JSONObject()
                                    .put("data", b64)
                                    .put("format", "wav")
                            )
                        )
                    }
                    val body = JSONObject()
                        .put("model", profile.modelId)
                        .put("temperature", 0.0)
                        .put("max_tokens", 64)
                        .put("reasoning", JSONObject().put("effort", "none"))
                        .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentArr)))
                    Request.Builder()
                        .url(url)
                        .post(body.toString().toRequestBody(jsonMedia))
                        .also { applyAuthAndHeaders(it, profile, apiKey) }
                        .build()
                }
                else -> error("No direct audio transcription endpoint for ${profile.name}")
            }

            client.newCall(request).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("STT HTTP ${resp.code}: ${rawBody.take(180)}")
                val text = when {
                    profile.protocol == ProviderProtocol.GEMINI_NATIVE -> parseGeminiResponse(rawBody)
                    base.contains("api.groq.com") || base.contains("api.openai.com") ->
                        JSONObject(rawBody).optString("text", "")
                    else -> parseOpenAiResponse(rawBody)
                }
                text.trim().trim('"', '\'', '“', '”').trim()
            }
        }
    }

    fun supportsDirectAudioStt(profile: ApiProviderProfile): Boolean {
        val base = profile.baseUrl.lowercase()
        val model = profile.modelId.lowercase()
        return profile.protocol == ProviderProtocol.GEMINI_NATIVE ||
            base.contains("api.groq.com") ||
            base.contains("api.openai.com") ||
            (base.contains("openrouter.ai") && model.contains("gemini"))
    }

    suspend fun fetchAvailableModels(
        profile: ApiProviderProfile,
        apiKey: String
    ): ModelListResult = withContext(Dispatchers.IO) {
        try {
            val base = profile.baseUrl.trim().trimEnd('/')
            if (!base.startsWith("https://")) {
                return@withContext ModelListResult(emptyList(), "Base URL must start with https://")
            }

            val url = when (profile.protocol) {
                ProviderProtocol.OPENAI_COMPATIBLE ->
                    if (base.endsWith("/models")) base else "$base/models"
                ProviderProtocol.GEMINI_NATIVE ->
                    "$base/models?pageSize=100"
                ProviderProtocol.ANTHROPIC_NATIVE ->
                    "$base/models"
            }

            val reqBuilder = Request.Builder().url(url).get()
            applyAuthAndHeaders(reqBuilder, profile, apiKey)
            if (profile.protocol == ProviderProtocol.ANTHROPIC_NATIVE) {
                reqBuilder.header("anthropic-version", "2023-06-01")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ModelListResult(emptyList(), "HTTP ${resp.code}: ${raw.take(200)}")
                }
                val json = JSONObject(raw)
                val models = mutableListOf<String>()

                when (profile.protocol) {
                    ProviderProtocol.OPENAI_COMPATIBLE,
                    ProviderProtocol.ANTHROPIC_NATIVE -> {
                        val arr = json.optJSONArray("data") ?: JSONArray()
                        for (i in 0 until arr.length()) {
                            val id = arr.optJSONObject(i)?.optString("id").orEmpty()
                            if (id.isNotBlank()) models += id
                        }
                    }
                    ProviderProtocol.GEMINI_NATIVE -> {
                        val arr = json.optJSONArray("models") ?: JSONArray()
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val name = item.optString("name").removePrefix("models/")
                            val methods = item.optJSONArray("supportedGenerationMethods")
                            val supportsGen = methods == null || (0 until methods.length()).any {
                                methods.optString(it) == "generateContent"
                            }
                            if (name.isNotBlank() && supportsGen) models += name
                        }
                    }
                }
                ModelListResult(models.distinct().sorted())
            }
        } catch (e: Exception) {
            ModelListResult(emptyList(), e.message ?: "Failed to load models")
        }
    }

    private fun buildOpenAiRequest(
        profile: ApiProviderProfile,
        apiKey: String,
        base: String,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?
    ): Request {
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val userContent: Any = if (imageBase64Jpeg != null) {
            JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", userPrompt))
                put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,$imageBase64Jpeg")
                        )
                )
            }
        } else {
            userPrompt
        }

        val body = JSONObject().apply {
            put("model", profile.modelId)
            put("temperature", profile.temperature.toDouble())
            put("max_tokens", profile.maxTokens.coerceIn(128, 600))
            // Eliminate hidden thinking latency on OpenRouter Gemini 2.5 Flash
            if (base.contains("openrouter.ai") && profile.modelId.lowercase().contains("gemini-2.5-flash")) {
                put("reasoning", JSONObject().put("effort", "none"))
            }
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    put(JSONObject().put("role", "user").put("content", userContent))
                }
            )
        }

        return Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMedia))
            .also { applyAuthAndHeaders(it, profile, apiKey) }
            .build()
    }

    private fun buildGeminiRequest(
        profile: ApiProviderProfile,
        apiKey: String,
        base: String,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?
    ): Request {
        val cleanModel = profile.modelId.removePrefix("models/")
        val url = "$base/models/$cleanModel:generateContent"

        val parts = JSONArray().apply {
            put(JSONObject().put("text", userPrompt))
            if (imageBase64Jpeg != null) {
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", imageBase64Jpeg)
                    )
                )
            }
        }

        val body = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            put(
                "generationConfig",
                JSONObject()
                    .put("temperature", profile.temperature.toDouble())
                    .put("maxOutputTokens", profile.maxTokens.coerceIn(128, 600))
                    .apply {
                        // Disable hidden thinking tokens on Gemini 2.5 Flash for 3-5x faster actions!
                        if (cleanModel.contains("2.5-flash")) {
                            put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                        }
                    }
            )
        }

        return Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMedia))
            .also { applyAuthAndHeaders(it, profile, apiKey) }
            .build()
    }

    private fun buildAnthropicRequest(
        profile: ApiProviderProfile,
        apiKey: String,
        base: String,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?
    ): Request {
        val url = if (base.endsWith("/messages")) base else "$base/messages"

        val contentArr = JSONArray().apply {
            if (imageBase64Jpeg != null) {
                put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", "image/jpeg")
                                .put("data", imageBase64Jpeg)
                        )
                )
            }
            put(JSONObject().put("type", "text").put("text", userPrompt))
        }

        val body = JSONObject().apply {
            put("model", profile.modelId)
            put("max_tokens", profile.maxTokens.coerceIn(128, 600))
            put("temperature", profile.temperature.toDouble())
            put("system", systemPrompt)
            put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentArr)))
        }

        return Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMedia))
            .header("anthropic-version", "2023-06-01")
            .also { applyAuthAndHeaders(it, profile, apiKey) }
            .build()
    }

    private fun applyAuthAndHeaders(
        builder: Request.Builder,
        profile: ApiProviderProfile,
        apiKey: String
    ) {
        if (apiKey.isNotBlank() && profile.authHeaderName.isNotBlank()) {
            builder.header(profile.authHeaderName.trim(), "${profile.authPrefix}$apiKey")
        }
        val extra = profile.customHeadersJson.trim()
        if (extra.isNotEmpty()) {
            runCatching {
                val json = JSONObject(extra)
                val keys = json.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = json.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) {
                        builder.header(k, v)
                    }
                }
            }
        }
    }

    private fun parseOpenAiResponse(raw: String): String {
        val json = JSONObject(raw)
        val choices = json.optJSONArray("choices") ?: error("No choices in response")
        val msg = choices.optJSONObject(0)?.optJSONObject("message") ?: error("Empty choice")
        val content = msg.opt("content")
        return when (content) {
            is String -> content
            is JSONArray -> buildString {
                for (i in 0 until content.length()) {
                    append(content.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
            else -> content?.toString().orEmpty()
        }
    }

    private fun parseGeminiResponse(raw: String): String {
        val json = JSONObject(raw)
        val candidates = json.optJSONArray("candidates") ?: error("No candidates in response")
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: error("Empty Gemini response")
        return buildString {
            for (i in 0 until parts.length()) {
                val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                if (t.isNotEmpty()) append(t)
            }
        }
    }

    private fun parseAnthropicResponse(raw: String): String {
        val json = JSONObject(raw)
        val content = json.optJSONArray("content") ?: error("No content in Anthropic response")
        return buildString {
            for (i in 0 until content.length()) {
                val block = content.optJSONObject(i) ?: continue
                if (block.optString("type") == "text") {
                    append(block.optString("text"))
                }
            }
        }
    }
}

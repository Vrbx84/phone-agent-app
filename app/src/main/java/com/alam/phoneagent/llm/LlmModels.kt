package com.alam.phoneagent.llm

import java.util.UUID

enum class ProviderProtocol(val displayName: String) {
    OPENAI_COMPATIBLE("OpenAI-Compatible (/chat/completions)"),
    GEMINI_NATIVE("Google Gemini Native"),
    ANTHROPIC_NATIVE("Anthropic Claude Native")
}

data class ApiProviderProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: ProviderProtocol,
    val baseUrl: String,
    val modelId: String,
    val supportsVision: Boolean = true,
    val authHeaderName: String = "Authorization",
    val authPrefix: String = "Bearer ",
    val customHeadersJson: String = "",
    val maxTokens: Int = 1024,
    val temperature: Float = 0.2f,
    val lastLatencyMs: Long = 0L,
    val totalCalls: Int = 0,
    val lastError: String = ""
)

data class ProviderPreset(
    val name: String,
    val protocol: ProviderProtocol,
    val baseUrl: String,
    val defaultModel: String,
    val supportsVision: Boolean,
    val authHeaderName: String = "Authorization",
    val authPrefix: String = "Bearer "
)

object ProviderPresets {
    val ALL: List<ProviderPreset> = listOf(
        ProviderPreset(
            name = "OpenRouter (Any Model)",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "google/gemini-2.5-flash",
            supportsVision = true
        ),
        ProviderPreset(
            name = "OpenAI",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            supportsVision = true
        ),
        ProviderPreset(
            name = "Google Gemini",
            protocol = ProviderProtocol.GEMINI_NATIVE,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            defaultModel = "gemini-2.5-flash",
            supportsVision = true,
            authHeaderName = "x-goog-api-key",
            authPrefix = ""
        ),
        ProviderPreset(
            name = "Anthropic Claude",
            protocol = ProviderProtocol.ANTHROPIC_NATIVE,
            baseUrl = "https://api.anthropic.com/v1",
            defaultModel = "claude-sonnet-4-20250514",
            supportsVision = true,
            authHeaderName = "x-api-key",
            authPrefix = ""
        ),
        ProviderPreset(
            name = "Groq",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.groq.com/openai/v1",
            defaultModel = "llama-3.3-70b-versatile",
            supportsVision = false
        ),
        ProviderPreset(
            name = "DeepSeek",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            supportsVision = false
        ),
        ProviderPreset(
            name = "Mistral AI",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.mistral.ai/v1",
            defaultModel = "mistral-small-latest",
            supportsVision = true
        ),
        ProviderPreset(
            name = "Together AI",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.together.xyz/v1",
            defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo",
            supportsVision = false
        ),
        ProviderPreset(
            name = "Custom OpenAI-Compatible",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://",
            defaultModel = "",
            supportsVision = true
        )
    )
}

data class LlmResponse(
    val text: String,
    val latencyMs: Long,
    val modelUsed: String
)

data class ModelListResult(
    val models: List<String>,
    val error: String? = null
)

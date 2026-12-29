package com.drdisagree.teledrive.domain.model

/** Everything but [CLAUDE] speaks the OpenAI chat format. */
enum class AiProvider(val baseUrl: String, val keyPage: String?) {
    CLAUDE("https://api.anthropic.com/v1", "https://platform.claude.com/settings/keys"),
    GEMINI("https://generativelanguage.googleapis.com/v1beta/openai", "https://aistudio.google.com/apikey"),
    OPENAI("https://api.openai.com/v1", "https://platform.openai.com/api-keys"),
    OPENROUTER("https://openrouter.ai/api/v1", "https://openrouter.ai/settings/keys"),
    CUSTOM("", null);

    companion object {
        fun of(name: String?): AiProvider? = entries.firstOrNull { it.name == name }
    }
}

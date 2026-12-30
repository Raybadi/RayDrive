package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.domain.model.AiProvider
import kotlinx.serialization.Serializable

@Serializable
data class AiAccount(
    val provider: AiProvider,
    val apiKey: String,
    val model: String,
    /** Only for [AiProvider.CUSTOM]; the others have a fixed address. */
    val customUrl: String = ""
) {
    val baseUrl: String
        get() = (if (provider == AiProvider.CUSTOM) customUrl else provider.baseUrl).trim().trimEnd('/')
}

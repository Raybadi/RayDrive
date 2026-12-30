package com.drdisagree.teledrive.core.ai

import kotlinx.serialization.Serializable

class AiException(
    val reason: Reason,
    message: String? = null,
    cause: Throwable? = null
) : Exception(message, cause) {

    @Serializable
    enum class Reason {
        NOT_SET_UP,
        KEY_REFUSED,
        NO_CREDIT,
        RATE_LIMITED,
        MODEL_MISSING,
        UNSAFE_ADDRESS,
        NETWORK,
        REFUSED,
        TOO_LONG,
        OTHER
    }
}

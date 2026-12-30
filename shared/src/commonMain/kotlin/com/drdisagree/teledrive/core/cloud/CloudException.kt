package com.drdisagree.teledrive.core.cloud

class CloudException(
    val reason: Reason,
    message: String? = null,
    cause: Throwable? = null
) : Exception(message, cause) {

    enum class Reason {
        SIGN_IN,
        STORAGE_FULL,
        RATE_LIMITED,
        NOT_FOUND,
        NETWORK,
        API_DISABLED,
        OTHER
    }

    /** Worth trying again later without the user changing anything. */
    val transient: Boolean get() = reason == Reason.NETWORK || reason == Reason.RATE_LIMITED
}

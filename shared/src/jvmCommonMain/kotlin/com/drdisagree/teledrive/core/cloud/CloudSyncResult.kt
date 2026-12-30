package com.drdisagree.teledrive.core.cloud

enum class CloudSyncResult {
    DONE,

    /** The connection failed; the same work should run again soon. */
    RETRY,

    /** Only second copies are left, and they wait for Wi-Fi or a charger. */
    HELD
}

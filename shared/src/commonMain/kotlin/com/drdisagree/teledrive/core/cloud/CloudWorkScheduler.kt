package com.drdisagree.teledrive.core.cloud

interface CloudWorkScheduler {

    /** Safe to call at any time; does nothing when no cloud work is waiting. */
    fun kick()
}

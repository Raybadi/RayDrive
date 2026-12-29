package com.drdisagree.teledrive.core.files


/** What this device is called, to tell backups apart. */
fun interface DeviceName {

    fun get(): String
}

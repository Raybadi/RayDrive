package com.drdisagree.teledrive.presentation.tools

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

class FileToolsState {

    var request by mutableStateOf<FileToolRequest?>(null)
        private set

    fun open(request: FileToolRequest) {
        this.request = request
    }

    fun close() {
        request = null
    }
}

val LocalFileTools = staticCompositionLocalOf { FileToolsState() }

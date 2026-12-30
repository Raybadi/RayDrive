package com.drdisagree.teledrive.presentation.tools

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.presentation.navigation.Route
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** [filesOf] looks up what the ids stand for, so a menu can offer what fits the kind of file. */
class FileToolsState(val filesOf: suspend (List<String>) -> List<DriveFile> = { emptyList() }) {

    var request by mutableStateOf<FileToolRequest?>(null)
        private set

    /** The open drive is someone else's, and only for looking. */
    var readOnly by mutableStateOf(false)
        internal set

    /** Other people are in the open drive. */
    var shared by mutableStateOf(false)
        internal set

    private val _routes = MutableSharedFlow<Route>(extraBufferCapacity = 1)

    /** Screens a tool wants to open; the scaffold follows them. */
    val routes: SharedFlow<Route> = _routes.asSharedFlow()

    fun go(route: Route) {
        _routes.tryEmit(route)
    }

    fun open(request: FileToolRequest) {
        this.request = request
    }

    fun close() {
        request = null
    }
}

val LocalFileTools = staticCompositionLocalOf { FileToolsState() }

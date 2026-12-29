package com.drdisagree.teledrive.presentation.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import com.drdisagree.teledrive.presentation.preview.pdf.plainTextClipEntry
import kotlinx.coroutines.launch

@Composable
fun rememberTextCopier(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) {
        { text -> scope.launch { clipboard.setClipEntry(plainTextClipEntry(text)) } }
    }
}

package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.lan.SharePage
import com.drdisagree.teledrive.presentation.automation.CheckRow
import com.drdisagree.teledrive.presentation.components.QrCode
import com.drdisagree.teledrive.presentation.platform.LocalLanAccess
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_close
import com.drdisagree.teledrive.resources.common_download
import com.drdisagree.teledrive.resources.wifi_allow_upload
import com.drdisagree.teledrive.resources.wifi_connected
import com.drdisagree.teledrive.resources.wifi_no_network
import com.drdisagree.teledrive.resources.wifi_page_choose
import com.drdisagree.teledrive.resources.wifi_page_empty
import com.drdisagree.teledrive.resources.wifi_page_failed
import com.drdisagree.teledrive.resources.wifi_page_sending
import com.drdisagree.teledrive.resources.wifi_page_sent
import com.drdisagree.teledrive.resources.wifi_page_title
import com.drdisagree.teledrive.resources.wifi_page_upload
import com.drdisagree.teledrive.resources.wifi_qr
import com.drdisagree.teledrive.resources.wifi_receive
import com.drdisagree.teledrive.resources.wifi_received
import com.drdisagree.teledrive.resources.wifi_refused
import com.drdisagree.teledrive.resources.wifi_safety
import com.drdisagree.teledrive.resources.wifi_send
import com.drdisagree.teledrive.resources.wifi_sent
import com.drdisagree.teledrive.resources.wifi_stop
import com.drdisagree.teledrive.resources.wifi_text
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Shares for as long as it is open. No [fileIds] means this device only receives. */
@Composable
internal fun WifiShareDialog(fileIds: List<String>, folderId: String?, onDismiss: () -> Unit, viewModel: WifiShareViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val access = LocalLanAccess.current
    val readOnly = LocalFileTools.current.readOnly
    var uploads by rememberSaveable { mutableStateOf(fileIds.isEmpty()) }
    var refused by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(false) }
    val words = SharePage.Words(
        language = Locale.current.language,
        title = stringResource(Res.string.wifi_page_title),
        download = stringResource(Res.string.common_download),
        empty = stringResource(Res.string.wifi_page_empty),
        upload = stringResource(Res.string.wifi_page_upload),
        choose = stringResource(Res.string.wifi_page_choose),
        sending = stringResource(Res.string.wifi_page_sending),
        sent = stringResource(Res.string.wifi_page_sent),
        failed = stringResource(Res.string.wifi_page_failed)
    )
    LaunchedEffect(Unit) { access.prepare(onRefused = { refused = true }) { allowed = true } }
    LaunchedEffect(allowed) { if (allowed) viewModel.start(fileIds, folderId, uploads && !readOnly, words) }
    DisposableEffect(Unit) { onDispose { viewModel.stop() } }

    ToolDialog(
        title = stringResource(if (fileIds.isEmpty()) Res.string.wifi_receive else Res.string.wifi_send),
        confirmLabel = stringResource(if (state.url == null) Res.string.common_close else Res.string.wifi_stop),
        dismissLabel = null,
        onConfirm = onDismiss,
        onOutside = { },
        onDismiss = onDismiss
    ) {
        val url = state.url
        when {
            refused -> Text(stringResource(Res.string.wifi_refused), color = MaterialTheme.colorScheme.error)
            state.noNetwork -> Text(stringResource(Res.string.wifi_no_network), color = MaterialTheme.colorScheme.error)
            url == null -> Working()
            else -> {
                Text(stringResource(Res.string.wifi_text))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.background(Color.White, MaterialTheme.shapes.large).padding(12.dp)) {
                        QrCode(url, stringResource(Res.string.wifi_qr), Modifier.size(176.dp))
                    }
                    SelectionContainer {
                        Text(url, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                }
                if (fileIds.isNotEmpty() && !readOnly) CheckRow(stringResource(Res.string.wifi_allow_upload), uploads) {
                    uploads = it
                    viewModel.takeFiles(it)
                }
                if (state.sent > 0) Text(pluralStringResource(Res.plurals.wifi_sent, state.sent, state.sent))
                if (state.received.isNotEmpty()) {
                    Text(pluralStringResource(Res.plurals.wifi_received, state.received.size, state.received.size, state.received.last()))
                } else if (state.connected && state.sent == 0) {
                    Text(stringResource(Res.string.wifi_connected))
                }
                Text(
                    stringResource(Res.string.wifi_safety),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

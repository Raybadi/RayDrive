package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.presentation.cloud.titleRes
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_copy
import com.drdisagree.teledrive.resources.common_done
import com.drdisagree.teledrive.resources.share_link
import com.drdisagree.teledrive.resources.share_link_action
import com.drdisagree.teledrive.resources.share_link_no_account
import com.drdisagree.teledrive.resources.share_link_remove
import com.drdisagree.teledrive.resources.share_link_text
import com.drdisagree.teledrive.resources.share_link_text_encrypted
import com.drdisagree.teledrive.resources.share_link_title
import com.drdisagree.teledrive.resources.share_link_working
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ShareLinkDialog(
    fileId: String,
    viewModel: FileToolsViewModel,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val connected by viewModel.connectedClouds.collectAsStateWithLifecycle()
    val file by remember(fileId) { viewModel.observeFile(fileId) }.collectAsStateWithLifecycle(null)
    val links by remember(fileId) { viewModel.observeLinks(fileId) }.collectAsStateWithLifecycle(emptyList())
    val sharing by viewModel.sharing.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<CloudProvider?>(null) }
    val clouds = connected ?: return
    val open = clouds.filter { cloud -> links.none { it.provider == cloud } }
    val provider = chosen?.takeIf { it in open } ?: open.firstOrNull()

    ToolDialog(
        title = stringResource(if (provider == null) Res.string.share_link else Res.string.share_link_title),
        confirmLabel = stringResource(
            if (provider == null) Res.string.common_done else Res.string.share_link_action
        ),
        canConfirm = sharing == null,
        onConfirm = {
            if (provider == null) onDismiss() else viewModel.shareLink(fileId, provider, onCopy)
        },
        onDismiss = onDismiss
    ) {
        links.forEach { link ->
            Column {
                Text(stringResource(link.provider.titleRes), style = MaterialTheme.typography.titleSmall)
                Text(link.url, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(onClick = { onCopy(link.url) }) { Text(stringResource(Res.string.ai_copy)) }
                    TextButton(onClick = { viewModel.unshare(fileId, link.provider) }) {
                        Text(stringResource(Res.string.share_link_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (clouds.isEmpty()) Text(stringResource(Res.string.share_link_no_account))
        if (provider != null) {
            if (open.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    open.forEach { cloud ->
                        FilterChip(
                            selected = cloud == provider,
                            onClick = { chosen = cloud },
                            label = { Text(stringResource(cloud.titleRes)) }
                        )
                    }
                }
            }
            Text(stringResource(Res.string.share_link_text, stringResource(provider.titleRes)))
            if (file?.isEncrypted == true) {
                Text(stringResource(Res.string.share_link_text_encrypted), color = MaterialTheme.colorScheme.error)
            }
        }
        if (sharing != null) {
            Text(stringResource(Res.string.share_link_working))
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

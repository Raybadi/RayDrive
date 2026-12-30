package com.drdisagree.teledrive.presentation.channels.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.QrCode
import com.drdisagree.teledrive.presentation.tools.rememberTextCopier
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_copy
import com.drdisagree.teledrive.resources.people_copied
import com.drdisagree.teledrive.resources.people_link_qr
import com.drdisagree.teledrive.resources.people_send_telegram
import com.drdisagree.teledrive.resources.people_share_message
import java.net.URLEncoder
import org.jetbrains.compose.resources.stringResource

/** The link as text and as a code another phone can scan. */
@Composable
internal fun InviteLink(link: String) {
    val copy = rememberTextCopier()
    val uri = LocalUriHandler.current
    var copied by remember(link) { mutableStateOf(false) }
    val message = stringResource(Res.string.people_share_message)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.background(Color.White, MaterialTheme.shapes.large).padding(12.dp)) {
            QrCode(link, stringResource(Res.string.people_link_qr), Modifier.size(168.dp))
        }
        SelectionContainer {
            Text(link, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                copy(link)
                copied = true
            }) { Text(stringResource(if (copied) Res.string.people_copied else Res.string.ai_copy)) }
            TextButton(onClick = {
                uri.openUri("https://t.me/share/url?url=${link.urlEncoded()}&text=${message.urlEncoded()}")
            }) { Text(stringResource(Res.string.people_send_telegram)) }
        }
    }
}

private fun String.urlEncoded(): String = URLEncoder.encode(this, "UTF-8")

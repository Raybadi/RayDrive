package com.drdisagree.teledrive.presentation.channels.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.model.DriveMember
import com.drdisagree.teledrive.domain.model.DriveRole
import com.drdisagree.teledrive.presentation.channels.DrivePeopleViewModel
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.glass.GlassDropdownMenu
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_done
import com.drdisagree.teledrive.resources.people_change
import com.drdisagree.teledrive.resources.people_invite
import com.drdisagree.teledrive.resources.people_invite_account_key
import com.drdisagree.teledrive.resources.people_invite_album
import com.drdisagree.teledrive.resources.people_invite_app_data
import com.drdisagree.teledrive.resources.people_invite_own_key
import com.drdisagree.teledrive.resources.people_invite_text
import com.drdisagree.teledrive.resources.people_let_edit
import com.drdisagree.teledrive.resources.people_make_link
import com.drdisagree.teledrive.resources.people_only_view
import com.drdisagree.teledrive.resources.people_only_you
import com.drdisagree.teledrive.resources.people_remove
import com.drdisagree.teledrive.resources.people_remove_text
import com.drdisagree.teledrive.resources.people_remove_title
import com.drdisagree.teledrive.resources.people_revoke
import com.drdisagree.teledrive.resources.people_title
import com.drdisagree.teledrive.resources.people_you
import com.drdisagree.teledrive.resources.role_editor
import com.drdisagree.teledrive.resources.role_owner
import com.drdisagree.teledrive.resources.role_viewer
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Members of an own drive, what each may do, and the link that lets others in. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DrivePeopleDialog(channel: DriveChannel, onDismiss: () -> Unit, viewModel: DrivePeopleViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var inviting by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<DriveMember?>(null) }
    LaunchedEffect(channel.chatId) { viewModel.open(channel.chatId) }

    removing?.let { member ->
        ToolDialog(
            title = stringResource(Res.string.people_remove_title, member.name),
            confirmLabel = stringResource(Res.string.people_remove),
            onConfirm = {
                viewModel.remove(channel.chatId, member.userId)
                removing = null
            },
            onDismiss = { removing = null }
        ) { Text(stringResource(Res.string.people_remove_text)) }
        return
    }
    if (inviting && state.link == null) {
        ToolDialog(
            title = stringResource(Res.string.people_invite),
            confirmLabel = stringResource(Res.string.people_make_link),
            canConfirm = !state.busy,
            onConfirm = { viewModel.invite(channel.chatId) },
            onDismiss = { inviting = false }
        ) {
            InviteWarnings(channel)
            state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
            if (state.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        }
        return
    }
    ToolDialog(
        title = stringResource(Res.string.people_title, channel.displayName),
        confirmLabel = stringResource(Res.string.common_done),
        dismissLabel = null,
        onConfirm = onDismiss,
        onDismiss = onDismiss
    ) {
        val link = state.link
        if (link == null) {
            Button(onClick = { inviting = true }, enabled = !state.busy, shapes = ButtonDefaults.shapes()) {
                Icon(Icons.Filled.PersonAdd, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.people_invite))
            }
        } else {
            InviteLink(link)
        }
        TextButton(onClick = { viewModel.revoke(channel.chatId) }, enabled = !state.busy) {
            Text(stringResource(Res.string.people_revoke), color = MaterialTheme.colorScheme.error)
        }
        state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
        if (state.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        state.people?.forEach { member ->
            MemberRow(
                member = member,
                enabled = !state.busy,
                onRole = { viewModel.setRole(channel.chatId, member.userId, it) },
                onRemove = { removing = member }
            )
        }
        if (state.people?.size == 1) {
            Text(stringResource(Res.string.people_only_you), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InviteWarnings(channel: DriveChannel) {
    Text(stringResource(Res.string.people_invite_text))
    Text(stringResource(Res.string.people_invite_app_data))
    Text(stringResource(Res.string.people_invite_album), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (channel.ownKey) Text(stringResource(Res.string.people_invite_own_key), color = MaterialTheme.colorScheme.error)
    if (channel.usesAccountKey) Text(stringResource(Res.string.people_invite_account_key), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun MemberRow(member: DriveMember, enabled: Boolean, onRole: (DriveRole) -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(if (member.isMe) stringResource(Res.string.people_you, member.name) else member.name)
            Text(
                stringResource(member.role.titleRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (member.role != DriveRole.OWNER) Box {
            val label = stringResource(Res.string.people_change, member.name)
            IconTooltip(label = label) {
                IconButton(onClick = { menu = true }, enabled = enabled) { Icon(Icons.Filled.MoreVert, contentDescription = label) }
            }
            GlassDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                val other = if (member.role == DriveRole.EDITOR) DriveRole.VIEWER else DriveRole.EDITOR
                DropdownMenuItem(
                    text = {
                        Text(stringResource(if (other == DriveRole.EDITOR) Res.string.people_let_edit else Res.string.people_only_view))
                    },
                    leadingIcon = {
                        Icon(if (other == DriveRole.EDITOR) Icons.Filled.Edit else Icons.Filled.Visibility, contentDescription = null)
                    },
                    onClick = {
                        menu = false
                        onRole(other)
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.people_remove)) },
                    leadingIcon = { Icon(Icons.Filled.PersonRemove, contentDescription = null) },
                    onClick = {
                        menu = false
                        onRemove()
                    }
                )
            }
        }
    }
}

internal val DriveRole.titleRes: StringResource
    get() = when (this) {
        DriveRole.OWNER -> Res.string.role_owner
        DriveRole.EDITOR -> Res.string.role_editor
        DriveRole.VIEWER -> Res.string.role_viewer
    }

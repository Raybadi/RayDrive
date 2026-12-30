package com.drdisagree.teledrive.presentation.channels.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.ChannelAvatar
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.glass.GlassDropdownMenu
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.channels_backup_folders
import com.drdisagree.teledrive.resources.channels_backup_paused
import com.drdisagree.teledrive.resources.channels_change_picture
import com.drdisagree.teledrive.resources.channels_channel_container
import com.drdisagree.teledrive.resources.channels_delete_telegram
import com.drdisagree.teledrive.resources.channels_drive_actions
import com.drdisagree.teledrive.resources.channels_encrypted_files
import com.drdisagree.teledrive.resources.channels_open_drive
import com.drdisagree.teledrive.resources.channels_opens_first_use
import com.drdisagree.teledrive.resources.channels_pause_backup
import com.drdisagree.teledrive.resources.channels_resume_backup
import com.drdisagree.teledrive.resources.channels_shared
import com.drdisagree.teledrive.resources.common_rename
import com.drdisagree.teledrive.resources.file_count
import com.drdisagree.teledrive.resources.leave_action
import com.drdisagree.teledrive.resources.people_count
import com.drdisagree.teledrive.resources.people_menu
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChannelRow(
    channel: DriveChannel,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onChangePicture: () -> Unit,
    onDelete: () -> Unit,
    onPeople: () -> Unit,
    onLeave: () -> Unit,
    onBackupPaused: (Boolean) -> Unit,
    canDelete: Boolean,
    actionsFocusable: Boolean,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    val container by animateColorAsState(
        targetValue = if (channel.isActive) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(CONTAINER_FADE_MS),
        label = stringResource(Res.string.channels_channel_container)
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(container)
            .clickable(enabled = !channel.isActive, role = Role.Button, onClick = onOpen)
            .focusable(enabled = channel.isActive)
            .semantics { selected = channel.isActive }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        ChannelAvatar(channel = channel)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp)
        ) {
            Text(
                text = channel.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = channelSubtitle(channel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (channel.isShared) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    val people = channel.memberCount.takeIf { it > 0 }
                        ?.let { pluralStringResource(Res.plurals.people_count, it, it) }
                    Text(
                        text = listOfNotNull(
                            stringResource(if (channel.isOwn) Res.string.channels_shared else channel.role.titleRes),
                            people
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (channel.backupPaused) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PauseCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(Res.string.channels_backup_paused),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = channel.isActive,
            enter = scaleIn() + fadeIn(),
            exit = scaleOut() + fadeOut()
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = stringResource(Res.string.channels_open_drive),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        Box {
            IconTooltip(label = stringResource(Res.string.channels_drive_actions)) {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.focusProperties { canFocus = actionsFocusable }
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = stringResource(Res.string.channels_drive_actions)
                    )
                }
            }
            GlassDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                FocusRingHost {
                    if (channel.isOwn) DropdownMenuItem(
                        text = { Text(stringResource(Res.string.people_menu)) },
                        leadingIcon = { Icon(Icons.Filled.Group, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onPeople()
                        }
                    )
                    if (channel.isOwn) DropdownMenuItem(
                        text = { Text(stringResource(Res.string.common_rename)) },
                        leadingIcon = {
                            Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null)
                        },
                        onClick = {
                            showMenu = false
                            onRename()
                        }
                    )
                    if (channel.isOwn) DropdownMenuItem(
                        text = { Text(stringResource(Res.string.channels_change_picture)) },
                        leadingIcon = { Icon(Icons.Filled.AddAPhoto, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onChangePicture()
                        }
                    )
                    if (channel.backupPaused || channel.activeBackupFolders.isNotEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (channel.backupPaused) {
                                            Res.string.channels_resume_backup
                                        } else {
                                            Res.string.channels_pause_backup
                                        }
                                    )
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (channel.backupPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showMenu = false
                                onBackupPaused(!channel.backupPaused)
                            }
                        )
                    }
                    if (!channel.isOwn) DropdownMenuItem(
                        text = { Text(stringResource(Res.string.leave_action)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                        enabled = canDelete,
                        onClick = {
                            showMenu = false
                            onLeave()
                        }
                    ) else DropdownMenuItem(
                        text = { Text(stringResource(Res.string.channels_delete_telegram)) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                        enabled = canDelete,
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun channelSubtitle(channel: DriveChannel): String {
    val folders = channel.activeBackupFolders.size
    val locked = channel.lockedFiles.takeIf { it > 0 && channel.fileCount == 0 }
    val files = if (locked != null) {
        pluralStringResource(Res.plurals.channels_encrypted_files, locked, locked)
    } else {
        val count = if (channel.isIndexed) channel.fileCount else channel.remoteFileCount
        pluralStringResource(Res.plurals.file_count, count, count)
    }
    return listOfNotNull(
        files,
        when {
            locked != null -> null
            channel.isIndexed -> Formatters.bytes(channel.storedBytes)
            else -> stringResource(Res.string.channels_opens_first_use)
        },
        if (folders > 0) pluralStringResource(Res.plurals.channels_backup_folders, folders, folders) else null
    ).joinToString(" · ")
}

private const val CONTAINER_FADE_MS = 220

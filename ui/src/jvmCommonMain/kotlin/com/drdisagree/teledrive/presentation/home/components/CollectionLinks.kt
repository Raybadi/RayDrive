package com.drdisagree.teledrive.presentation.home.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.collection.CollectionType
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.GroupedList
import com.drdisagree.teledrive.presentation.theme.accentTint
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cloud_home_subtitle
import com.drdisagree.teledrive.resources.cloud_title
import com.drdisagree.teledrive.resources.collection_offline_on_device
import com.drdisagree.teledrive.resources.home_active_transfers
import com.drdisagree.teledrive.resources.home_deleted_files_kept_removal
import com.drdisagree.teledrive.resources.home_transfer_history
import com.drdisagree.teledrive.resources.home_transfer_history_subtitle
import com.drdisagree.teledrive.resources.playlists_subtitle
import com.drdisagree.teledrive.resources.playlists_title
import com.drdisagree.teledrive.resources.trash
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CollectionLinks(
    showArchived: Boolean,
    showHidden: Boolean,
    activeTransferCount: Int,
    offlineBytes: Long,
    onOpenCollection: (CollectionType) -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenCloud: () -> Unit,
    onOpenPlaylists: () -> Unit
) {
    GroupedList(horizontalPadding = 0.dp) {
        CollectionType.entries.forEach { collection ->
            val visible = when (collection) {
                CollectionType.ARCHIVED -> showArchived
                CollectionType.HIDDEN -> showHidden
                else -> true
            }
            add(visible = visible) {
                CollectionRow(
                    icon = collection.icon,
                    title = stringResource(collection.titleRes),
                    subtitle = if (
                        collection == CollectionType.AVAILABLE_OFFLINE && offlineBytes > 0
                    ) {
                        stringResource(
                            Res.string.collection_offline_on_device,
                            Formatters.bytes(offlineBytes)
                        )
                    } else {
                        stringResource(collection.subtitleRes)
                    },
                    onClick = { onOpenCollection(collection) },
                    accent = accentTint(collection.ordinal + 1)
                )
            }
        }
        add {
            CollectionRow(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                title = stringResource(Res.string.playlists_title),
                subtitle = stringResource(Res.string.playlists_subtitle),
                onClick = onOpenPlaylists,
                accent = accentTint(5)
            )
        }
        add {
            CollectionRow(
                icon = Icons.Filled.CloudQueue,
                title = stringResource(Res.string.cloud_title),
                subtitle = stringResource(Res.string.cloud_home_subtitle),
                onClick = onOpenCloud,
                accent = accentTint(3)
            )
        }
        add {
            CollectionRow(
                icon = Icons.Filled.SwapVert,
                title = stringResource(Res.string.home_transfer_history),
                subtitle = if (activeTransferCount > 0) {
                    pluralStringResource(
                        Res.plurals.home_active_transfers,
                        activeTransferCount,
                        activeTransferCount
                    )
                } else {
                    stringResource(Res.string.home_transfer_history_subtitle)
                },
                onClick = onOpenTransfers,
                accent = accentTint(0)
            )
        }
        add {
            CollectionRow(
                icon = Icons.Filled.Delete,
                title = stringResource(Res.string.trash),
                subtitle = stringResource(Res.string.home_deleted_files_kept_removal),
                onClick = onOpenTrash,
                accent = accentTint(4)
            )
        }
    }
}

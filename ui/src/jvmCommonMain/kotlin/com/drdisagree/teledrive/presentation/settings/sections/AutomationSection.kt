package com.drdisagree.teledrive.presentation.settings.sections

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.repository.SmartFolderRepository
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.phone.PhoneBackupDialog
import com.drdisagree.teledrive.presentation.platform.LocalPhoneDataAccess
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import com.drdisagree.teledrive.presentation.settings.SettingsSectionTitle
import com.drdisagree.teledrive.presentation.tools.FileToolRequest
import com.drdisagree.teledrive.presentation.tools.LocalFileTools
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.activity_subtitle
import com.drdisagree.teledrive.resources.activity_title
import com.drdisagree.teledrive.resources.check_subtitle
import com.drdisagree.teledrive.resources.check_title
import com.drdisagree.teledrive.resources.cleanup_subtitle
import com.drdisagree.teledrive.resources.cleanup_title
import com.drdisagree.teledrive.resources.link_subtitle
import com.drdisagree.teledrive.resources.link_title
import com.drdisagree.teledrive.resources.map_subtitle
import com.drdisagree.teledrive.resources.map_title
import com.drdisagree.teledrive.resources.people_subtitle
import com.drdisagree.teledrive.resources.people_title
import com.drdisagree.teledrive.resources.phone_subtitle
import com.drdisagree.teledrive.resources.phone_title
import com.drdisagree.teledrive.resources.reminders_subtitle
import com.drdisagree.teledrive.resources.reminders_title
import com.drdisagree.teledrive.resources.report_subtitle
import com.drdisagree.teledrive.resources.report_title
import com.drdisagree.teledrive.resources.rules_subtitle
import com.drdisagree.teledrive.resources.rules_title
import com.drdisagree.teledrive.resources.smart_folder_delete
import com.drdisagree.teledrive.resources.smart_folders
import com.drdisagree.teledrive.resources.smart_folders_empty
import com.drdisagree.teledrive.resources.sync_subtitle
import com.drdisagree.teledrive.resources.sync_title
import com.drdisagree.teledrive.resources.wifi_receive
import com.drdisagree.teledrive.resources.wifi_receive_subtitle
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun AutomationSection(smartFolders: SmartFolderRepository = koinInject()) {
    val tools = LocalFileTools.current
    val scope = rememberCoroutineScope()
    val folders by smartFolders.observeSmartFolders().collectAsStateWithLifecycle(emptyList())
    val phoneAccess = LocalPhoneDataAccess.current
    var phoneOpen by remember { mutableStateOf(false) }
    if (phoneOpen && phoneAccess != null) PhoneBackupDialog(phoneAccess, onDismiss = { phoneOpen = false })
    val syncs = LocalPlatformCapabilities.current.supportsFolderSync
    SettingsGroup {
        add(visible = phoneAccess != null) {
            SettingsClickRow(
                icon = Icons.Filled.Contacts,
                title = stringResource(Res.string.phone_title),
                subtitle = stringResource(Res.string.phone_subtitle),
                onClick = { phoneOpen = true }
            )
        }
        add(visible = syncs) {
            SettingsClickRow(
                icon = Icons.Filled.Sync,
                title = stringResource(Res.string.sync_title),
                subtitle = stringResource(Res.string.sync_subtitle),
                onClick = { tools.go(Route.FolderSync) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.AutoFixHigh,
                title = stringResource(Res.string.rules_title),
                subtitle = stringResource(Res.string.rules_subtitle),
                onClick = { tools.go(Route.Rules) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.History,
                title = stringResource(Res.string.activity_title),
                subtitle = stringResource(Res.string.activity_subtitle),
                onClick = { tools.go(Route.Activity) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.NotificationsActive,
                title = stringResource(Res.string.reminders_title),
                subtitle = stringResource(Res.string.reminders_subtitle),
                onClick = { tools.go(Route.Reminders) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.HealthAndSafety,
                title = stringResource(Res.string.check_title),
                subtitle = stringResource(Res.string.check_subtitle),
                onClick = { tools.go(Route.BackupCheck) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.Face,
                title = stringResource(Res.string.people_title),
                subtitle = stringResource(Res.string.people_subtitle),
                onClick = { tools.go(Route.People) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.Map,
                title = stringResource(Res.string.map_title),
                subtitle = stringResource(Res.string.map_subtitle),
                onClick = { tools.go(Route.PhotoMap) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.CleaningServices,
                title = stringResource(Res.string.cleanup_title),
                subtitle = stringResource(Res.string.cleanup_subtitle),
                onClick = { tools.go(Route.PhotoCleanup) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.BarChart,
                title = stringResource(Res.string.report_title),
                subtitle = stringResource(Res.string.report_subtitle),
                onClick = { tools.go(Route.MonthlyReport) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.Wifi,
                title = stringResource(Res.string.wifi_receive),
                subtitle = stringResource(Res.string.wifi_receive_subtitle),
                onClick = { tools.open(FileToolRequest.WifiShare(emptyList())) }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.AddLink,
                title = stringResource(Res.string.link_title),
                subtitle = stringResource(Res.string.link_subtitle),
                onClick = { tools.open(FileToolRequest.FromLink(null)) }
            )
        }
    }
    SettingsSectionTitle(stringResource(Res.string.smart_folders))
    if (folders.isEmpty()) {
        Text(
            stringResource(Res.string.smart_folders_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
    SettingsGroup {
        folders.forEach { folder ->
            add {
                SettingsClickRow(
                    icon = Icons.Filled.FolderSpecial,
                    title = folder.name,
                    subtitle = listOfNotNull(folder.query.ifEmpty { null }, folder.tag?.let { "#$it" }).joinToString(" · ")
                        .ifEmpty { null },
                    onClick = { tools.go(Route.Search(category = folder.category?.name, text = folder.query, tag = folder.tag)) },
                    trailing = {
                        IconButton(onClick = { scope.launch { smartFolders.delete(folder.id) } }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(Res.string.smart_folder_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }
        }
    }
}

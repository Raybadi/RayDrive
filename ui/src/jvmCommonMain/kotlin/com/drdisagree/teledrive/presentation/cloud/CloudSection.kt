package com.drdisagree.teledrive.presentation.cloud

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.CloudProgress
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.domain.model.CloudQuota
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.label
import com.drdisagree.teledrive.presentation.platform.LocalUrlOpener
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import com.drdisagree.teledrive.presentation.settings.SettingsSwitchRow
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cloud_browse
import com.drdisagree.teledrive.resources.cloud_connect
import com.drdisagree.teledrive.resources.cloud_connected
import com.drdisagree.teledrive.resources.cloud_connected_message
import com.drdisagree.teledrive.resources.cloud_disconnect
import com.drdisagree.teledrive.resources.cloud_disconnect_message
import com.drdisagree.teledrive.resources.cloud_disconnect_title
import com.drdisagree.teledrive.resources.cloud_error_sign_in
import com.drdisagree.teledrive.resources.cloud_expired
import com.drdisagree.teledrive.resources.cloud_mirror
import com.drdisagree.teledrive.resources.cloud_mirror_enable
import com.drdisagree.teledrive.resources.cloud_mirror_enable_message
import com.drdisagree.teledrive.resources.cloud_mirror_enable_title
import com.drdisagree.teledrive.resources.cloud_mirror_progress
import com.drdisagree.teledrive.resources.cloud_mirror_summary
import com.drdisagree.teledrive.resources.cloud_not_connected
import com.drdisagree.teledrive.resources.cloud_quota
import com.drdisagree.teledrive.resources.cloud_quota_unlimited
import com.drdisagree.teledrive.resources.cloud_reconnect
import com.drdisagree.teledrive.resources.cloud_setup_title
import com.drdisagree.teledrive.resources.cloud_waiting_browser
import com.drdisagree.teledrive.resources.common_cancel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun CloudSection(
    onBrowse: (CloudProvider) -> Unit,
    showMessage: (String) -> Unit,
    viewModel: CloudAccountsViewModel = koinViewModel()
) {
    val drives by viewModel.drives.collectAsStateWithLifecycle()
    val quotas by viewModel.quotas.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val connecting by viewModel.connecting.collectAsStateWithLifecycle()
    val urlOpener = LocalUrlOpener.current
    var setup by remember { mutableStateOf<CloudProvider?>(null) }
    var disconnecting by remember { mutableStateOf<CloudProvider?>(null) }
    var enablingMirror by remember { mutableStateOf<CloudProvider?>(null) }

    var message by remember { mutableStateOf<CloudMessage?>(null) }
    LaunchedEffect(Unit) { viewModel.messages.collect { message = it } }
    message?.let { current ->
        val text = when (current) {
            is CloudMessage.Connected -> stringResource(
                Res.string.cloud_connected_message, stringResource(current.provider.titleRes)
            )

            CloudMessage.SignInFailed -> stringResource(Res.string.cloud_error_sign_in)
            is CloudMessage.Problem -> current.reason.label(current.provider)
        }
        LaunchedEffect(current, text) {
            if (text.isNotEmpty()) {
                showMessage(text)
                message = null
            }
        }
    }

    drives?.forEach { drive ->
        CloudDriveGroup(
            drive = drive,
            quota = quotas[drive.provider],
            progress = progress?.takeIf { it.provider == drive.provider },
            onConnect = { setup = drive.provider },
            onDisconnect = { disconnecting = drive.provider },
            onBrowse = { onBrowse(drive.provider) },
            onMirror = { enabled ->
                if (enabled) enablingMirror = drive.provider
                else viewModel.setMirroring(drive.provider, false)
            },
            onRetry = { viewModel.retryFailed(drive.provider) },
            onClear = { viewModel.clearFailed(drive.provider) }
        )
    }

    setup?.let { provider ->
        var clientId by remember(provider) { mutableStateOf<String?>(null) }
        LaunchedEffect(provider) { clientId = viewModel.savedClientId(provider) }
        clientId?.let { saved ->
            CloudSetupDialog(
                provider = provider,
                initialClientId = saved,
                onConnect = { id, secret ->
                    setup = null
                    viewModel.connect(provider, id, secret, urlOpener::open)
                },
                onDismiss = { setup = null }
            )
        }
    }
    connecting?.let { provider ->
        ConfirmDialog(
            title = stringResource(Res.string.cloud_setup_title, stringResource(provider.titleRes)),
            message = stringResource(Res.string.cloud_waiting_browser),
            confirmLabel = stringResource(Res.string.common_cancel),
            onConfirm = viewModel::cancelConnecting,
            onDismiss = {}
        )
    }
    disconnecting?.let { provider ->
        ConfirmDialog(
            title = stringResource(
                Res.string.cloud_disconnect_title, stringResource(provider.titleRes)
            ),
            message = stringResource(Res.string.cloud_disconnect_message),
            confirmLabel = stringResource(Res.string.cloud_disconnect),
            destructive = true,
            onConfirm = {
                disconnecting = null
                viewModel.disconnect(provider)
            },
            onDismiss = { disconnecting = null }
        )
    }
    enablingMirror?.let { provider ->
        ConfirmDialog(
            title = stringResource(Res.string.cloud_mirror_enable_title),
            message = stringResource(
                Res.string.cloud_mirror_enable_message, stringResource(provider.titleRes)
            ),
            confirmLabel = stringResource(Res.string.cloud_mirror_enable),
            onConfirm = {
                enablingMirror = null
                viewModel.setMirroring(provider, true)
            },
            onDismiss = { enablingMirror = null }
        )
    }
}

@Composable
private fun CloudDriveGroup(
    drive: CloudDriveState,
    quota: CloudQuota?,
    progress: CloudProgress?,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onBrowse: () -> Unit,
    onMirror: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onClear: () -> Unit
) {
    val account = drive.account
    val usable = account != null && !account.signInExpired
    SettingsGroup(stringResource(drive.provider.titleRes)) {
        add {
            SettingsClickRow(
                icon = Icons.Filled.AccountCircle,
                title = when {
                    account == null -> stringResource(Res.string.cloud_not_connected)
                    account.name.isBlank() -> stringResource(Res.string.cloud_connected)
                    else -> account.name
                },
                subtitle = when {
                    account?.signInExpired == true -> stringResource(Res.string.cloud_expired)
                    quota == null -> null
                    else -> quota.totalBytes?.let { total ->
                        stringResource(
                            Res.string.cloud_quota,
                            Formatters.bytes(quota.usedBytes),
                            Formatters.bytes(total)
                        )
                    } ?: stringResource(Res.string.cloud_quota_unlimited, Formatters.bytes(quota.usedBytes))
                },
                onClick = null,
                trailing = {
                    if (usable) {
                        TextButton(onClick = onDisconnect) {
                            Text(stringResource(Res.string.cloud_disconnect))
                        }
                    } else {
                        TextButton(onClick = onConnect) {
                            Text(
                                stringResource(
                                    if (account == null) Res.string.cloud_connect
                                    else Res.string.cloud_reconnect
                                )
                            )
                        }
                    }
                }
            )
        }
        add(visible = usable) {
            SettingsClickRow(
                icon = Icons.Filled.FolderOpen,
                title = stringResource(Res.string.cloud_browse),
                onClick = onBrowse
            )
        }
        add(visible = usable) {
            SettingsSwitchRow(
                icon = Icons.Filled.CloudUpload,
                title = stringResource(Res.string.cloud_mirror),
                subtitle = if (drive.mirroring) {
                    stringResource(
                        Res.string.cloud_mirror_progress,
                        drive.mirrored.copied,
                        drive.mirrored.eligible
                    )
                } else {
                    stringResource(Res.string.cloud_mirror_summary)
                },
                checked = drive.mirroring,
                onChange = onMirror
            )
        }
        add(visible = progress != null || drive.jobs.waiting > 0 ||
                drive.jobs.failed > 0 || (usable && drive.problem != null)) {
            CloudActivity(drive.provider, drive.jobs, progress, drive.problem, onRetry, onClear)
        }
    }
}

package com.drdisagree.teledrive.presentation.channels.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.telegram.DriveInvite
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.presentation.channels.JoinDriveViewModel
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.join_action
import com.drdisagree.teledrive.resources.join_already
import com.drdisagree.teledrive.resources.join_link
import com.drdisagree.teledrive.resources.join_look
import com.drdisagree.teledrive.resources.join_seen
import com.drdisagree.teledrive.resources.join_text
import com.drdisagree.teledrive.resources.join_title
import com.drdisagree.teledrive.resources.people_count
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Looks at what a link leads to before anything is joined. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun JoinDriveDialog(onJoined: (String) -> Unit, onDismiss: () -> Unit, viewModel: JoinDriveViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var link by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { viewModel.reset() }
    LaunchedEffect(state.joined) { state.joined?.let { onJoined(it.displayName) } }
    val found = state.found

    ToolDialog(
        title = stringResource(Res.string.join_title),
        confirmLabel = stringResource(if (found == null) Res.string.join_look else Res.string.join_action),
        canConfirm = !state.busy && DriveInvite.linkIn(link) != null,
        onConfirm = { if (found == null) viewModel.look(link) else viewModel.join(link) },
        onDismiss = onDismiss
    ) {
        Text(stringResource(Res.string.join_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = link,
            onValueChange = {
                link = it
                viewModel.reset()
            },
            label = { Text(stringResource(Res.string.join_link)) },
            enabled = !state.busy,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        if (found != null) {
            Column {
                Text(DriveChannel.displayNameOf(found.title), style = MaterialTheme.typography.titleMedium)
                Text(
                    pluralStringResource(Res.plurals.people_count, found.memberCount, found.memberCount),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(stringResource(if (found.alreadyIn) Res.string.join_already else Res.string.join_seen))
        }
        state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
        if (state.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    }
}

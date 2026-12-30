package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.automation.CheckRow
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_select_all
import com.drdisagree.teledrive.resources.lock_open
import com.drdisagree.teledrive.resources.unpack_action
import com.drdisagree.teledrive.resources.unpack_chosen
import com.drdisagree.teledrive.resources.unpack_more
import com.drdisagree.teledrive.resources.unpack_password
import com.drdisagree.teledrive.resources.unpack_skipped
import com.drdisagree.teledrive.resources.unpack_title
import com.drdisagree.teledrive.resources.unpack_where
import kotlinx.coroutines.cancel
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Chooses what comes out of an archive. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UnpackDialog(fileId: String, onDismiss: () -> Unit, viewModel: UnpackViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var left by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(fileId) { viewModel.load(fileId) }
    LaunchedEffect(state.done) { if (state.done) onDismiss() }
    val listing = state.listing
    val items = listing?.items.orEmpty()
    val chosen = items.filterNot { it.name in left }
    val locked = items.any { it.encrypted } || state.needsPassword
    val secret = password.ifEmpty { null }

    ToolDialog(
        title = stringResource(Res.string.unpack_title),
        confirmLabel = stringResource(if (listing == null && state.needsPassword) Res.string.lock_open else Res.string.unpack_action),
        canConfirm = !state.busy && if (listing == null) state.needsPassword && secret != null else chosen.isNotEmpty() && (!locked || secret != null),
        onConfirm = {
            if (listing == null) viewModel.load(fileId, secret) else viewModel.unpack(fileId, chosen.map { it.name }.toSet(), secret)
        },
        onOutside = { if (!state.busy) onDismiss() },
        onDismiss = {
            viewModel.cancel()
            onDismiss()
        }
    ) {
        if (listing != null) {
            Text(
                pluralStringResource(Res.plurals.unpack_chosen, chosen.size, chosen.size, items.size, Formatters.bytes(chosen.sumOf { it.sizeBytes.coerceAtLeast(0) }))
            )
            Text(stringResource(Res.string.unpack_where), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (listing.skipped > 0) Text(
                pluralStringResource(Res.plurals.unpack_skipped, listing.skipped, listing.skipped),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (locked) PasswordField(password, { password = it }, stringResource(Res.string.unpack_password), enabled = !state.busy)
        state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
        val progress = state.progress
        when {
            progress != null -> LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            state.busy -> Working()
        }
        if (items.isNotEmpty() && !state.busy) {
            CheckRow(stringResource(Res.string.common_select_all), left.isEmpty()) { all ->
                left = if (all) emptySet() else items.map { it.name }.toSet()
            }
            HorizontalDivider()
            items.take(SHOWN).forEach { item ->
                CheckRow(item.name, item.name !in left) { on -> left = if (on) left - item.name else left + item.name }
            }
            if (items.size > SHOWN) Text(
                pluralStringResource(Res.plurals.unpack_more, items.size - SHOWN, items.size - SHOWN),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private const val SHOWN = 200

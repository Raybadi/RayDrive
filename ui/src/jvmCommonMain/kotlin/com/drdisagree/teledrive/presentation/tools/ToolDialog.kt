package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.glass.GlassAlertDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_cancel
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ToolDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    canConfirm: Boolean = true,
    /** Null leaves only the other button. */
    dismissLabel: String? = stringResource(Res.string.common_cancel),
    /** A tap beside the dialog or the back key. */
    onOutside: () -> Unit = onDismiss,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassAlertDialog(
        onDismissRequest = onOutside,
        title = { Text(title) },
        text = {
            FocusRingHost {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        },
        confirmButton = {
            FocusRingHost {
                Button(onClick = onConfirm, enabled = canConfirm, shapes = ButtonDefaults.shapes()) {
                    Text(confirmLabel)
                }
            }
        },
        dismissButton = dismissLabel?.let { label ->
            {
                FocusRingHost {
                    OutlinedButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(label) }
                }
            }
        }
    )
}

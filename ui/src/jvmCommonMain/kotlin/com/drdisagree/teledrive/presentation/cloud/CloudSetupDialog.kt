package com.drdisagree.teledrive.presentation.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.glass.GlassAlertDialog
import com.drdisagree.teledrive.presentation.components.label
import com.drdisagree.teledrive.presentation.platform.LocalUrlOpener
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cloud_client_id
import com.drdisagree.teledrive.resources.cloud_client_secret
import com.drdisagree.teledrive.resources.cloud_setup_google
import com.drdisagree.teledrive.resources.cloud_setup_guide
import com.drdisagree.teledrive.resources.cloud_setup_onedrive
import com.drdisagree.teledrive.resources.cloud_setup_title
import com.drdisagree.teledrive.resources.cloud_sign_in
import com.drdisagree.teledrive.resources.common_cancel
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CloudSetupDialog(
    provider: CloudProvider,
    initialClientId: String,
    onConnect: (clientId: String, clientSecret: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val urlOpener = LocalUrlOpener.current
    var clientId by rememberSaveable(initialClientId) { mutableStateOf(initialClientId) }
    var clientSecret by remember { mutableStateOf("") }
    val complete = clientId.isNotBlank() && (!provider.needsClientSecret || clientSecret.isNotBlank())

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.cloud_setup_title, stringResource(provider.titleRes))) },
        text = {
            FocusRingHost {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        stringResource(
                            when (provider) {
                                CloudProvider.GOOGLE_DRIVE -> Res.string.cloud_setup_google
                                CloudProvider.ONEDRIVE -> Res.string.cloud_setup_onedrive
                            }
                        )
                    )
                    TextButton(onClick = { urlOpener.open(SETUP_GUIDE) }) {
                        Text(stringResource(Res.string.cloud_setup_guide))
                    }
                    OutlinedTextField(
                        value = clientId,
                        onValueChange = { clientId = it },
                        singleLine = true,
                        label = { Text(stringResource(Res.string.cloud_client_id)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (provider.needsClientSecret) {
                        OutlinedTextField(
                            value = clientSecret,
                            onValueChange = { clientSecret = it },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            label = { Text(stringResource(Res.string.cloud_client_secret)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            FocusRingHost {
                Button(
                    onClick = {
                        onConnect(clientId, clientSecret.takeIf { provider.needsClientSecret })
                    },
                    enabled = complete,
                    shapes = ButtonDefaults.shapes()
                ) { Text(stringResource(Res.string.cloud_sign_in)) }
            }
        },
        dismissButton = {
            FocusRingHost {
                OutlinedButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        }
    )
}

private const val SETUP_GUIDE = "https://github.com/Raybadi/RayDrive/blob/master/docs/CLOUD_SETUP.md"

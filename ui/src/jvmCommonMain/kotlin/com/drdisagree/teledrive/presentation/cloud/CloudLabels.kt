package com.drdisagree.teledrive.presentation.cloud

import androidx.compose.runtime.Composable
import com.drdisagree.teledrive.core.cloud.CloudException
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.presentation.components.label
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cloud_error_api_disabled
import com.drdisagree.teledrive.resources.cloud_error_expired
import com.drdisagree.teledrive.resources.cloud_error_network
import com.drdisagree.teledrive.resources.cloud_error_not_found
import com.drdisagree.teledrive.resources.cloud_error_other
import com.drdisagree.teledrive.resources.cloud_error_rate
import com.drdisagree.teledrive.resources.cloud_error_storage_full
import com.drdisagree.teledrive.resources.cloud_google
import com.drdisagree.teledrive.resources.cloud_onedrive
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

val CloudProvider.titleRes: StringResource
    get() = when (this) {
        CloudProvider.GOOGLE_DRIVE -> Res.string.cloud_google
        CloudProvider.ONEDRIVE -> Res.string.cloud_onedrive
    }

@Composable
internal fun CloudException.Reason.label(provider: CloudProvider): String {
    val name = stringResource(provider.titleRes)
    return when (this) {
        CloudException.Reason.SIGN_IN -> stringResource(Res.string.cloud_error_expired)
        CloudException.Reason.STORAGE_FULL -> stringResource(Res.string.cloud_error_storage_full, name)
        CloudException.Reason.RATE_LIMITED -> stringResource(Res.string.cloud_error_rate, name)
        CloudException.Reason.NOT_FOUND -> stringResource(Res.string.cloud_error_not_found)
        CloudException.Reason.NETWORK -> stringResource(Res.string.cloud_error_network)
        CloudException.Reason.API_DISABLED -> stringResource(Res.string.cloud_error_api_disabled)
        CloudException.Reason.OTHER -> stringResource(Res.string.cloud_error_other, name)
    }
}

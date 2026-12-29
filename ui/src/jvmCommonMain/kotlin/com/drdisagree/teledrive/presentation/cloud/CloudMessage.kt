package com.drdisagree.teledrive.presentation.cloud

import com.drdisagree.teledrive.core.cloud.CloudException
import com.drdisagree.teledrive.domain.model.CloudProvider

sealed interface CloudMessage {

    data class Connected(val provider: CloudProvider) : CloudMessage

    data object SignInFailed : CloudMessage

    data class Problem(val provider: CloudProvider, val reason: CloudException.Reason) : CloudMessage
}

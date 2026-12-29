package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.domain.model.CloudProvider

fun interface CloudEndpointSource {

    fun of(provider: CloudProvider): CloudEndpoints
}

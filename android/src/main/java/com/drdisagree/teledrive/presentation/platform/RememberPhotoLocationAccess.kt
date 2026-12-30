package com.drdisagree.teledrive.presentation.platform

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

@Composable
internal fun rememberPhotoLocationAccess(): PhotoLocationAccess? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val context = LocalContext.current
    val callback = remember { CallbackHolder<Boolean>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), callback::fire)
    return remember(context) {
        object : PhotoLocationAccess {
            override val granted: Boolean
                get() = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_MEDIA_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

            override fun request(onDone: (Boolean) -> Unit) {
                callback.arm(onDone)
                launcher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
            }
        }
    }
}

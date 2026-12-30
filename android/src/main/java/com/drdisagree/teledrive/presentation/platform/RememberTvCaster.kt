package com.drdisagree.teledrive.presentation.platform

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.drdisagree.teledrive.core.cast.GoogleTvCaster
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** From Android 17 on an app needs leave to be reached by a TV; the user is asked when it matters. */
@Composable
internal fun rememberTvCaster(): TvCaster {
    val context = LocalContext.current
    val caster = koinInject<GoogleTvCaster>()
    val callback = remember { CallbackHolder<Boolean>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), callback::fire)
    return remember(caster) {
        object : TvCaster by caster {
            override fun prepare(onReady: () -> Unit) {
                val allowed = Build.VERSION.SDK_INT < LOCAL_NETWORK_SDK ||
                        ContextCompat.checkSelfPermission(context, LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
                if (allowed) return onReady()
                callback.arm { granted -> if (granted) onReady() else caster.refused() }
                launcher.launch(LOCAL_NETWORK)
            }
        }
    }
}

internal const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
internal const val LOCAL_NETWORK_SDK = 37

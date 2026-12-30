package com.drdisagree.teledrive.presentation.platform

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Map
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.drdisagree.teledrive.core.media.AndroidSoundRecorder
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun rememberSoundRecorder(): SoundRecorder {
    val context = LocalContext.current
    val recorder = koinInject<AndroidSoundRecorder>()
    val callback = remember { CallbackHolder<Boolean>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), callback::fire)
    return remember(recorder) {
        object : SoundRecorder by recorder {
            override fun start() {
                val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (allowed) return recorder.start()
                callback.arm { granted -> if (granted) recorder.start() else recorder.refused() }
                launcher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
}

@Composable
internal fun rememberLanAccess(): LanAccess {
    val context = LocalContext.current
    val callback = remember { CallbackHolder<Boolean>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), callback::fire)
    return remember {
        LanAccess { onRefused, onReady ->
            val allowed = Build.VERSION.SDK_INT < LOCAL_NETWORK_SDK ||
                    ContextCompat.checkSelfPermission(context, LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
            if (allowed) return@LanAccess onReady()
            callback.arm { granted -> if (granted) onReady() else onRefused() }
            launcher.launch(LOCAL_NETWORK)
        }
    }
}

@Composable
internal fun rememberPhoneDataAccess(): PhoneDataAccess {
    val callback = remember { CallbackHolder<Map<String, Boolean>>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions(), callback::fire)
    return remember {
        PhoneDataAccess { contacts, calendar, onDone ->
            callback.arm { onDone() }
            launcher.launch(
                buildList {
                    if (contacts) add(Manifest.permission.READ_CONTACTS)
                    if (calendar) addAll(listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                }.toTypedArray()
            )
        }
    }
}

package com.drdisagree.teledrive.presentation.platform

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.drdisagree.teledrive.R
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The system's own speech screen listens, so this app never needs the microphone itself. */
@Composable
internal fun rememberVoiceInput(): VoiceInput? {
    val context = LocalContext.current
    val callback = remember { CallbackHolder<String>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(callback::fire)
    }
    val prompt = stringResource(R.string.voice_prompt)
    return remember(prompt) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        if (intent.resolveActivity(context.packageManager) == null) return@remember null
        VoiceInput { onHeard ->
            callback.arm(onHeard)
            runCatching { launcher.launch(intent) }
        }
    }
}

package com.drdisagree.teledrive.presentation.platform

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.scan_unavailable
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Google's scanner screen; the camera is used by Play services, so this app needs no camera access. */
@Composable
internal fun rememberDocumentScanner(): DocumentScanner? {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val notices = koinInject<UserNotices>()
    val callback = remember { CallbackHolder<List<String>>() }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pdf = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pdf?.uri
        if (result.resultCode != Activity.RESULT_OK || pdf == null) return@rememberLauncherForActivityResult
        thread {
            val name = SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date())
            val copy = File(File(context.filesDir, IMPORTS).apply { mkdirs() }, "Scan $name.pdf")
            val saved = runCatching {
                context.contentResolver.openInputStream(pdf)?.use { input ->
                    copy.outputStream().use { output -> input.copyTo(output) }
                } != null
            }.getOrDefault(false)
            if (saved) callback.fire(listOf(copy.absolutePath)) else copy.delete()
        }
    }
    if (activity == null) return null
    return remember(activity) {
        DocumentScanner { onScanned ->
            callback.arm(onScanned)
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                .addOnSuccessListener { launcher.launch(IntentSenderRequest.Builder(it).build()) }
                .addOnFailureListener { notices.post(UiText.Resource(Res.string.scan_unavailable)) }
        }
    }
}

/** The folder the importer treats as its own, so the copy goes away once it is uploaded. */
private const val IMPORTS = "imports"

package com.drdisagree.teledrive.presentation.platform

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.drdisagree.teledrive.core.search.ScanTextReader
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/** Google's scanner screen; the camera is used by Play services, so this app needs no camera access. */
@Composable
internal fun rememberDocumentScanner(): DocumentScanner? {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val notices = koinInject<UserNotices>()
    val scope = rememberCoroutineScope()
    val callback = remember { CallbackHolder<ScannedDocument>() }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val scan = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
        val pdf = scan?.pdf?.uri
        if (result.resultCode != Activity.RESULT_OK || pdf == null) return@rememberLauncherForActivityResult
        val pages = scan.pages.orEmpty().map { it.imageUri }
        scope.launch {
            val copy = withContext(Dispatchers.IO) { keep(context, pdf) }
            if (copy == null) {
                notices.post(UiText.Resource(Res.string.scan_unavailable))
            } else {
                callback.fire(ScannedDocument(copy.absolutePath, ScanTextReader.read(context, pages)))
            }
        }
    }
    if (activity == null) return null
    return remember(activity) {
        DocumentScanner { onScanned ->
            callback.arm(onScanned)
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                // The PDF is what is kept; the pictures are only read for their words.
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF, GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                .addOnSuccessListener { launcher.launch(IntentSenderRequest.Builder(it).build()) }
                .addOnFailureListener { notices.post(UiText.Resource(Res.string.scan_unavailable)) }
        }
    }
}

private fun keep(context: Context, pdf: Uri): File? {
    val name = SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date())
    val copy = File(File(context.filesDir, IMPORTS).apply { mkdirs() }, "Scan $name.pdf")
    val saved = runCatching {
        context.contentResolver.openInputStream(pdf)?.use { input ->
            copy.outputStream().use { output -> input.copyTo(output) }
        } != null
    }.getOrDefault(false)
    if (!saved) copy.delete()
    return copy.takeIf { saved }
}

/** The folder the importer treats as its own, so the copy goes away once it is uploaded. */
private const val IMPORTS = "imports"

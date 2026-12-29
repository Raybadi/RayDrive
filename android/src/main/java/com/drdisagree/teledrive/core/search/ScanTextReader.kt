package com.drdisagree.teledrive.core.search

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import com.drdisagree.teledrive.core.common.SafeLog
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Reads the words on scanned pages with the model inside the app. */
object ScanTextReader {

    /** Empty when nothing could be read; a scan is worth keeping either way. */
    suspend fun read(context: Context, pages: List<Uri>): String = withContext(Dispatchers.Default) {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { recognizer ->
            pages.take(MAX_PAGES).mapNotNull<Uri, String> { page ->
                try {
                    val image = InputImage.fromFilePath(context, page)
                    suspendCancellableCoroutine<String> { waiting ->
                        recognizer.process(image)
                            .addOnSuccessListener { waiting.resume(inReadingOrder(it)) }
                            .addOnFailureListener { waiting.resumeWithException(it) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SafeLog.w(TAG, "A scanned page could not be read", e)
                    null
                }
            }.filter { it.isNotBlank() }.joinToString("\n\n")
        }
    }

    /**
     * A receipt is recognized as two columns, names and prices. Lines at the same height belong
     * together, so a total ends up next to its amount.
     */
    private fun inReadingOrder(text: Text): String {
        val lines = text.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
            .sortedBy { it.boundingBox!!.centerY() }
        val rows = mutableListOf<MutableList<Text.Line>>()
        lines.forEach { line ->
            val box = line.boundingBox!!
            val row = rows.lastOrNull()?.takeIf { abs(it.first().boundingBox!!.centerY() - box.centerY()) < box.height() / 2 }
            if (row != null) row += line else rows += mutableListOf(line)
        }
        return rows.joinToString("\n") { row -> row.sortedBy { it.boundingBox!!.left }.joinToString("  ") { it.text } }
    }

    private const val TAG = "ScanText"
    private const val MAX_PAGES = 20
}

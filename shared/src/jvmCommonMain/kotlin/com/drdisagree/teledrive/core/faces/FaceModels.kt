package com.drdisagree.teledrive.core.faces

import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.Hashing
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The two networks of the OpenCV Zoo: YuNet by Shiqi Yu (MIT) and SFace by Zhong Yaoyao (Apache 2.0).
 * They are fetched once, when the user turns the grouping on, and must be exactly the known files.
 */
class FaceModels(private val paths: AppStoragePaths) {

    class Model(val name: String, val path: String, val bytes: Long, val sha256: String)

    private val folder get() = File(paths.filesDir, "models")

    fun isReady(): Boolean = ALL.all { File(folder, it.name).length() == it.bytes }

    /** [onProgress] gets the part that is done. */
    suspend fun fetch(onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val total = ALL.sumOf { it.bytes }
        var before = 0L
        ALL.forEach { model ->
            val target = File(folder, model.name)
            if (target.length() != model.bytes) {
                val part = File(folder, "${model.name}.part")
                try {
                    download(model, part) { onProgress((before + it) / total.toFloat()) }
                    if (Hashing.sha256(part) != model.sha256) throw IOException("The file is not the expected one")
                    target.delete()
                    if (!part.renameTo(target)) throw IOException("The file could not be kept")
                } finally {
                    part.delete()
                }
            }
            before += model.bytes
        }
    }

    private suspend fun download(model: Model, target: File, onBytes: (Long) -> Unit) {
        val connection = URI(BASE + model.path).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Answer ${connection.responseCode}")
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        done += read
                        if (done > model.bytes) throw IOException("The file is too long")
                        output.write(buffer, 0, read)
                        onBytes(done)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    fun open(): FaceFinder = FaceFinder(
        OnnxFile.read(File(folder, DETECTOR.name).readBytes()), OnnxFile.read(File(folder, RECOGNIZER.name).readBytes())
    )

    fun remove() {
        folder.deleteRecursively()
    }

    companion object {
        private const val BASE = "https://media.githubusercontent.com/media/opencv/opencv_zoo/48b10fa505aeb51fbd127fc60a5c660040e823b7/models/"
        private const val TIMEOUT_MS = 30_000
        val DETECTOR = Model(
            "face_detection_yunet_2023mar.onnx", "face_detection_yunet/face_detection_yunet_2023mar.onnx", 232_589,
            "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4"
        )
        val RECOGNIZER = Model(
            "face_recognition_sface_2021dec_int8.onnx", "face_recognition_sface/face_recognition_sface_2021dec_int8.onnx", 9_896_933,
            "2b0e941e6f16cc048c20aee0c8e31f569118f65d702914540f7bfdc14048d78a"
        )
        val ALL = listOf(DETECTOR, RECOGNIZER)
        val TOTAL_BYTES = ALL.sumOf { it.bytes }
    }
}

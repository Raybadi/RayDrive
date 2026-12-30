package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.ui.graphics.Color
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.media.CollageMaker
import com.drdisagree.teledrive.domain.model.DriveFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/** Lets the assistant make the same collages as the collage dialog. */
class DrawnCollage(private val fetcher: FileFetcher, private val codec: PhotoCodec, private val generated: GeneratedFiles) : CollageMaker {

    override suspend fun make(photos: List<DriveFile>, lead: Boolean, name: String): AppResult<DriveFile> {
        val images = photos.take(CollageMaker.MOST).mapNotNull { file ->
            fetcher.withFile(file) { copy -> withContext(Dispatchers.Default) { codec.jpeg(copy, SIDE)?.bytes?.decodeToImageBitmap() } }
        }
        if (images.size < 2) return AppResult.Failure(AppError.NotFound)
        val bytes = withContext(Dispatchers.Default) {
            collage(images, if (lead) CollageStyle.LEAD else CollageStyle.GRID, CollageShape.SQUARE, gap = 0.012f, corner = 0.02f, paper = Color.White)
                .encoded(png = false)
        }
        return generated.save("$name.jpg", photos.first().folderId) { it.writeBytes(bytes) }
    }

    private companion object {
        const val SIDE = 1_800
    }
}

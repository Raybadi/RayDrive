package com.drdisagree.teledrive.core.documents

import java.io.File

/** Reads any photo the platform can and turns it upright. */
fun interface PhotoCodec {

    /** Null when this is no picture; the longest side is at most [maxSide]. */
    fun jpeg(file: File, maxSide: Int): JpegPhoto?
}

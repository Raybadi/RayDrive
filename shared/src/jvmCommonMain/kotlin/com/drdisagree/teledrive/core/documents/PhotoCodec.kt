package com.drdisagree.teledrive.core.documents

import java.io.File

/** Reads any photo the platform can and turns it upright. */
interface PhotoCodec {

    /** Null when this is no picture; the longest side is at most [maxSide]. */
    fun jpeg(file: File, maxSide: Int): JpegPhoto?

    /** The brightness of every pixel, for looking at a photo rather than showing it. */
    fun gray(file: File, maxSide: Int): GrayPhoto?
}

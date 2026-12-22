package com.opendoc.scanner.core.cv

import android.graphics.Bitmap

object NativeCvEngine {
    init {
        System.loadLibrary("opendoc_cv")
    }

    external fun nativeEngineVersion(): Int
    external fun nativeDetectQuad(bitmap: Bitmap): FloatArray
    external fun nativePerspectiveWarp(
        src: Bitmap,
        dst: Bitmap,
        quad8: FloatArray,
        fineAngleDeg: Float
    ): Boolean

    external fun nativeApplyFilter(
        src: Bitmap,
        dst: Bitmap,
        filterId: Int,
        brightness: Float,
        contrast: Float,
        sharpness: Float
    ): Boolean

    external fun nativeExtractSignature(
        src: Bitmap,
        dst: Bitmap,
        inkColorRgb: Int
    ): Boolean

    external fun nativeSmartErase(
        src: Bitmap,
        mask: Bitmap,
        dst: Bitmap
    ): Boolean

    external fun nativeSegmentPortrait(
        src: Bitmap,
        dst: Bitmap,
        bgColorArgb: Int
    ): Boolean

    external fun nativeDetectObjects(src: Bitmap): FloatArray
    external fun nativeDetectTableGrid(src: Bitmap): FloatArray
    external fun nativeRestorePhoto(src: Bitmap, dst: Bitmap): Boolean
}

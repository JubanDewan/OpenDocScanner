#include <jni.h>
#include <android/bitmap.h>
#include "opendoc_cv.h"

namespace {

bool lockBitmapRGBA(JNIEnv* env, jobject bitmap, AndroidBitmapInfo* info, uint32_t** pixels) {
    if (!bitmap) return false;
    if (AndroidBitmap_getInfo(env, bitmap, info) != ANDROID_BITMAP_RESULT_SUCCESS) return false;
    if (info->format != ANDROID_BITMAP_FORMAT_RGBA_8888) return false;
    void* addr = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &addr) != ANDROID_BITMAP_RESULT_SUCCESS) return false;
    *pixels = static_cast<uint32_t*>(addr);
    return true;
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativeEngineVersion(JNIEnv*, jobject) {
    return 200;
}

JNIEXPORT jfloatArray JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativeDetectQuad(
    JNIEnv* env,
    jobject,
    jobject bitmap
) {
    AndroidBitmapInfo info;
    uint32_t* pixels = nullptr;
    float result[9] = {0.06f, 0.06f, 0.94f, 0.06f, 0.94f, 0.94f, 0.06f, 0.94f, 0.0f};
    if (lockBitmapRGBA(env, bitmap, &info, &pixels)) {
        opendoc::detectDocumentQuadRGBA(pixels, static_cast<int>(info.width), static_cast<int>(info.height), result);
        AndroidBitmap_unlockPixels(env, bitmap);
    }
    jfloatArray out = env->NewFloatArray(9);
    if (out) env->SetFloatArrayRegion(out, 0, 9, result);
    return out;
}

JNIEXPORT jboolean JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativePerspectiveWarp(
    JNIEnv* env,
    jobject,
    jobject srcBitmap,
    jobject dstBitmap,
    jfloatArray quadArray,
    jfloat fineAngleDeg
) {
    if (!quadArray || env->GetArrayLength(quadArray) < 8) return JNI_FALSE;
    float quad[8];
    env->GetFloatArrayRegion(quadArray, 0, 8, quad);

    AndroidBitmapInfo srcInfo, dstInfo;
    uint32_t* srcPx = nullptr;
    uint32_t* dstPx = nullptr;
    if (!lockBitmapRGBA(env, srcBitmap, &srcInfo, &srcPx)) return JNI_FALSE;
    if (!lockBitmapRGBA(env, dstBitmap, &dstInfo, &dstPx)) {
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return JNI_FALSE;
    }

    bool ok = opendoc::perspectiveWarpRGBA(
        srcPx, static_cast<int>(srcInfo.width), static_cast<int>(srcInfo.height),
        dstPx, static_cast<int>(dstInfo.width), static_cast<int>(dstInfo.height),
        quad, fineAngleDeg
    );

    AndroidBitmap_unlockPixels(env, dstBitmap);
    AndroidBitmap_unlockPixels(env, srcBitmap);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativeApplyFilter(
    JNIEnv* env,
    jobject,
    jobject srcBitmap,
    jobject dstBitmap,
    jint filterId,
    jfloat brightness,
    jfloat contrast,
    jfloat sharpness
) {
    AndroidBitmapInfo srcInfo, dstInfo;
    uint32_t* srcPx = nullptr;
    uint32_t* dstPx = nullptr;
    if (!lockBitmapRGBA(env, srcBitmap, &srcInfo, &srcPx)) return JNI_FALSE;
    if (!lockBitmapRGBA(env, dstBitmap, &dstInfo, &dstPx)) {
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return JNI_FALSE;
    }
    if (srcInfo.width != dstInfo.width || srcInfo.height != dstInfo.height) {
        AndroidBitmap_unlockPixels(env, dstBitmap);
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return JNI_FALSE;
    }

    opendoc::applyFilterRGBA(
        srcPx, dstPx,
        static_cast<int>(srcInfo.width), static_cast<int>(srcInfo.height),
        filterId, brightness, contrast, sharpness
    );

    AndroidBitmap_unlockPixels(env, dstBitmap);
    AndroidBitmap_unlockPixels(env, srcBitmap);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativeExtractSignature(
    JNIEnv* env,
    jobject,
    jobject srcBitmap,
    jobject dstBitmap,
    jint inkColorRgb
) {
    AndroidBitmapInfo srcInfo, dstInfo;
    uint32_t* srcPx = nullptr;
    uint32_t* dstPx = nullptr;
    if (!lockBitmapRGBA(env, srcBitmap, &srcInfo, &srcPx)) return JNI_FALSE;
    if (!lockBitmapRGBA(env, dstBitmap, &dstInfo, &dstPx)) {
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return JNI_FALSE;
    }
    opendoc::extractTransparentSignatureRGBA(
        srcPx, dstPx, static_cast<int>(srcInfo.width), static_cast<int>(srcInfo.height), inkColorRgb
    );
    AndroidBitmap_unlockPixels(env, dstBitmap);
    AndroidBitmap_unlockPixels(env, srcBitmap);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativeSmartErase(
    JNIEnv* env,
    jobject,
    jobject srcBitmap,
    jobject maskBitmap,
    jobject dstBitmap
) {
    AndroidBitmapInfo srcInfo, maskInfo, dstInfo;
    uint32_t* srcPx = nullptr;
    uint32_t* maskPx = nullptr;
    uint32_t* dstPx = nullptr;
    if (!lockBitmapRGBA(env, srcBitmap, &srcInfo, &srcPx)) return JNI_FALSE;
    if (!lockBitmapRGBA(env, maskBitmap, &maskInfo, &maskPx)) {
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return JNI_FALSE;
    }
    if (!lockBitmapRGBA(env, dstBitmap, &dstInfo, &dstPx)) {
        AndroidBitmap_unlockPixels(env, maskBitmap);
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return JNI_FALSE;
    }
    if (srcInfo.width == maskInfo.width && srcInfo.height == maskInfo.height
        && srcInfo.width == dstInfo.width && srcInfo.height == dstInfo.height) {
        opendoc::smartEraseInpaintRGBA(
            srcPx, maskPx, dstPx, static_cast<int>(srcInfo.width), static_cast<int>(srcInfo.height)
        );
    }
    AndroidBitmap_unlockPixels(env, dstBitmap);
    AndroidBitmap_unlockPixels(env, maskBitmap);
    AndroidBitmap_unlockPixels(env, srcBitmap);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativeSegmentPortrait(
    JNIEnv* env,
    jobject,
    jobject srcBitmap,
    jobject dstBitmap,
    jint bgColorArgb
) {
    AndroidBitmapInfo srcInfo, dstInfo;
    uint32_t* srcPx = nullptr;
    uint32_t* dstPx = nullptr;
    if (!lockBitmapRGBA(env, srcBitmap, &srcInfo, &srcPx)) return JNI_FALSE;
    if (!lockBitmapRGBA(env, dstBitmap, &dstInfo, &dstPx)) {
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return JNI_FALSE;
    }
    uint8_t r = static_cast<uint8_t>((bgColorArgb >> 16) & 0xFF);
    uint8_t g = static_cast<uint8_t>((bgColorArgb >> 8) & 0xFF);
    uint8_t b = static_cast<uint8_t>(bgColorArgb & 0xFF);
    opendoc::segmentPortraitBackgroundRGBA(
        srcPx, dstPx,
        static_cast<int>(srcInfo.width), static_cast<int>(srcInfo.height),
        opendoc::packRGBA(r, g, b, 255u)
    );
    AndroidBitmap_unlockPixels(env, dstBitmap);
    AndroidBitmap_unlockPixels(env, srcBitmap);
    return JNI_TRUE;
}

JNIEXPORT jfloatArray JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativeDetectObjects(
    JNIEnv* env,
    jobject,
    jobject srcBitmap
) {
    AndroidBitmapInfo srcInfo;
    uint32_t* srcPx = nullptr;
    std::vector<float> pts;
    if (lockBitmapRGBA(env, srcBitmap, &srcInfo, &srcPx)) {
        pts = opendoc::detectObjectsCountRGBA(srcPx, static_cast<int>(srcInfo.width), static_cast<int>(srcInfo.height));
        AndroidBitmap_unlockPixels(env, srcBitmap);
    }
    jfloatArray out = env->NewFloatArray(static_cast<jsize>(pts.size()));
    if (out && !pts.empty()) env->SetFloatArrayRegion(out, 0, static_cast<jsize>(pts.size()), pts.data());
    return out;
}

JNIEXPORT jfloatArray JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativeDetectTableGrid(
    JNIEnv* env,
    jobject,
    jobject srcBitmap
) {
    AndroidBitmapInfo srcInfo;
    uint32_t* srcPx = nullptr;
    std::vector<float> grid;
    if (lockBitmapRGBA(env, srcBitmap, &srcInfo, &srcPx)) {
        grid = opendoc::detectTableGridRGBA(srcPx, static_cast<int>(srcInfo.width), static_cast<int>(srcInfo.height));
        AndroidBitmap_unlockPixels(env, srcBitmap);
    }
    jfloatArray out = env->NewFloatArray(static_cast<jsize>(grid.size()));
    if (out && !grid.empty()) env->SetFloatArrayRegion(out, 0, static_cast<jsize>(grid.size()), grid.data());
    return out;
}

JNIEXPORT jboolean JNICALL
Java_com_opendoc_scanner_core_cv_NativeCvEngine_nativeRestorePhoto(
    JNIEnv* env,
    jobject,
    jobject srcBitmap,
    jobject dstBitmap
) {
    AndroidBitmapInfo srcInfo, dstInfo;
    uint32_t* srcPx = nullptr;
    uint32_t* dstPx = nullptr;
    if (!lockBitmapRGBA(env, srcBitmap, &srcInfo, &srcPx)) return JNI_FALSE;
    if (!lockBitmapRGBA(env, dstBitmap, &dstInfo, &dstPx)) {
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return JNI_FALSE;
    }
    opendoc::restoreOldPhotoRGBA(
        srcPx, dstPx, static_cast<int>(srcInfo.width), static_cast<int>(srcInfo.height)
    );
    AndroidBitmap_unlockPixels(env, dstBitmap);
    AndroidBitmap_unlockPixels(env, srcBitmap);
    return JNI_TRUE;
}

} // extern "C"

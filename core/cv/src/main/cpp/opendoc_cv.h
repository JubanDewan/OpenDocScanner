#ifndef OPENDOC_CV_H
#define OPENDOC_CV_H

#include <cstdint>
#include <vector>
#include <algorithm>
#include <cmath>

namespace opendoc {

inline uint8_t clampByte(int v) {
    return static_cast<uint8_t>(v < 0 ? 0 : (v > 255 ? 255 : v));
}

inline uint8_t clampByteF(float v) {
    int iv = static_cast<int>(v + 0.5f);
    return clampByte(iv);
}

// Android Bitmap ARGB_8888 is stored in memory as R, G, B, A bytes (little-endian RGBA).
inline uint8_t getR(uint32_t px) { return static_cast<uint8_t>(px & 0xFFu); }
inline uint8_t getG(uint32_t px) { return static_cast<uint8_t>((px >> 8) & 0xFFu); }
inline uint8_t getB(uint32_t px) { return static_cast<uint8_t>((px >> 16) & 0xFFu); }
inline uint8_t getA(uint32_t px) { return static_cast<uint8_t>((px >> 24) & 0xFFu); }

inline uint32_t packRGBA(uint8_t r, uint8_t g, uint8_t b, uint8_t a = 255u) {
    return static_cast<uint32_t>(r)
        | (static_cast<uint32_t>(g) << 8)
        | (static_cast<uint32_t>(b) << 16)
        | (static_cast<uint32_t>(a) << 24);
}

inline uint8_t lumaBT709(uint8_t r, uint8_t g, uint8_t b) {
    return static_cast<uint8_t>((54 * r + 183 * g + 19 * b) >> 8);
}

// Filter indices matching Kotlin FilterType enum ordinals.
enum FilterId : int {
    FILTER_ORIGINAL = 0,
    FILTER_LIGHTEN = 1,
    FILTER_ENHANCE = 2,
    FILTER_UHD_PRO = 3,
    FILTER_NO_SHADOW = 4,
    FILTER_BW = 5,
    FILTER_ECO = 6,
    FILTER_GRAYSCALE = 7,
    FILTER_INVERT = 8,
    FILTER_NO_HANDWRITING = 9,
    FILTER_ERASE_MARKS = 10
};

// edge_quad.cpp
void detectDocumentQuadRGBA(const uint32_t* pixels, int w, int h, float outQuad9[9]);
bool perspectiveWarpRGBA(
    const uint32_t* src, int srcW, int srcH,
    uint32_t* dst, int dstW, int dstH,
    const float quad8[8],
    float fineAngleDeg
);

// filters.cpp
void applyFilterRGBA(
    const uint32_t* src,
    uint32_t* dst,
    int w,
    int h,
    int filterId,
    float brightness,
    float contrast,
    float sharpness
);
void extractTransparentSignatureRGBA(const uint32_t* src, uint32_t* dst, int w, int h, int inkColorRgb);

// inpaint.cpp
void smartEraseInpaintRGBA(
    const uint32_t* src,
    const uint32_t* mask,
    uint32_t* dst,
    int w,
    int h
);

// segmentation.cpp
void segmentPortraitBackgroundRGBA(
    const uint32_t* src,
    uint32_t* dst,
    int w,
    int h,
    uint32_t bgColorRGBA
);
std::vector<float> detectObjectsCountRGBA(const uint32_t* src, int w, int h);
std::vector<float> detectTableGridRGBA(const uint32_t* src, int w, int h);

// photo_restore.cpp
void restoreOldPhotoRGBA(const uint32_t* src, uint32_t* dst, int w, int h);

} // namespace opendoc

#endif

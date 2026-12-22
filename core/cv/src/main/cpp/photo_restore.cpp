#include "opendoc_cv.h"
#include <array>

namespace opendoc {

// Local old-photo restoration: 3x3 impulse speckle removal + edge-preserving smoothing
// + gray-world color cast correction + gentle tonal stretch + unsharp detail recovery.
void restoreOldPhotoRGBA(const uint32_t* src, uint32_t* dst, int w, int h) {
    if (!src || !dst || w < 3 || h < 3) return;
    const int n = w * h;
    std::vector<uint32_t> clean(src, src + n);

    // Impulse noise / dust scratch suppression (only replaces strong local outliers).
    for (int y = 1; y < h - 1; ++y) {
        for (int x = 1; x < w - 1; ++x) {
            std::array<uint8_t, 9> rs, gs, bs;
            int k = 0;
            for (int dy = -1; dy <= 1; ++dy) {
                for (int dx = -1; dx <= 1; ++dx) {
                    uint32_t p = src[(y + dy) * w + (x + dx)];
                    rs[k] = getR(p); gs[k] = getG(p); bs[k] = getB(p);
                    ++k;
                }
            }
            std::nth_element(rs.begin(), rs.begin() + 4, rs.end());
            std::nth_element(gs.begin(), gs.begin() + 4, gs.end());
            std::nth_element(bs.begin(), bs.begin() + 4, bs.end());
            uint32_t c = src[y * w + x];
            int diff = std::abs(getR(c) - rs[4]) + std::abs(getG(c) - gs[4]) + std::abs(getB(c) - bs[4]);
            if (diff > 54) {
                clean[y * w + x] = packRGBA(rs[4], gs[4], bs[4], 255u);
            }
        }
    }

    // Edge-preserving bilateral pass (radius 2).
    std::vector<uint32_t> smooth(n);
    double sumR = 0.0, sumG = 0.0, sumB = 0.0;
    for (int y = 0; y < h; ++y) {
        for (int x = 0; x < w; ++x) {
            uint32_t c = clean[y * w + x];
            int cr = getR(c), cg = getG(c), cb = getB(c);
            float accR = 0, accG = 0, accB = 0, wSum = 0;
            for (int dy = -2; dy <= 2; ++dy) {
                int ny = std::max(0, std::min(h - 1, y + dy));
                for (int dx = -2; dx <= 2; ++dx) {
                    int nx = std::max(0, std::min(w - 1, x + dx));
                    uint32_t p = clean[ny * w + nx];
                    int dr = getR(p) - cr, dg = getG(p) - cg, db = getB(p) - cb;
                    float rangeDist = static_cast<float>(dr * dr + dg * dg + db * db);
                    float spatialDist = static_cast<float>(dx * dx + dy * dy);
                    float weight = std::exp(-spatialDist * 0.18f - rangeDist / 1600.0f);
                    accR += getR(p) * weight;
                    accG += getG(p) * weight;
                    accB += getB(p) * weight;
                    wSum += weight;
                }
            }
            uint8_t r = clampByteF(accR / wSum);
            uint8_t g = clampByteF(accG / wSum);
            uint8_t b = clampByteF(accB / wSum);
            smooth[y * w + x] = packRGBA(r, g, b, 255u);
            sumR += r; sumG += g; sumB += b;
        }
    }

    // Gentle gray-world white balance + contrast boost + unsharp detail recovery.
    double avgR = sumR / n, avgG = sumG / n, avgB = sumB / n;
    double grayAvg = (avgR + avgG + avgB) / 3.0;
    float gainR = std::max(0.85f, std::min(1.18f, static_cast<float>(grayAvg / std::max(1.0, avgR))));
    float gainG = std::max(0.85f, std::min(1.18f, static_cast<float>(grayAvg / std::max(1.0, avgG))));
    float gainB = std::max(0.85f, std::min(1.18f, static_cast<float>(grayAvg / std::max(1.0, avgB))));

    for (int i = 0; i < n; ++i) {
        uint32_t p = smooth[i];
        uint32_t orig = clean[i];
        float r = (getR(p) * gainR - 128.0f) * 1.08f + 128.0f + 0.32f * (getR(orig) - getR(p));
        float g = (getG(p) * gainG - 128.0f) * 1.08f + 128.0f + 0.32f * (getG(orig) - getG(p));
        float b = (getB(p) * gainB - 128.0f) * 1.08f + 128.0f + 0.32f * (getB(orig) - getB(p));
        dst[i] = packRGBA(clampByteF(r), clampByteF(g), clampByteF(b), 255u);
    }
}

} // namespace opendoc

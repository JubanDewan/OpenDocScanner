#include "opendoc_cv.h"
#include <deque>

namespace opendoc {

namespace {

// Separable sliding-window max filter (O(W*H)) to estimate uneven paper illumination.
void maxFilterChannel(const std::vector<uint8_t>& in, std::vector<uint8_t>& out, int w, int h, int radius) {
    std::vector<uint8_t> tmp(w * h);
    std::deque<int> dq;

    for (int y = 0; y < h; ++y) {
        dq.clear();
        const int row = y * w;
        for (int x = 0; x < w + radius; ++x) {
            if (x < w) {
                uint8_t v = in[row + x];
                while (!dq.empty() && in[row + dq.back()] <= v) dq.pop_back();
                dq.push_back(x);
            }
            int outX = x - radius;
            if (outX >= 0) {
                if (!dq.empty() && dq.front() < outX - radius) dq.pop_front();
                tmp[row + outX] = in[row + dq.front()];
            }
        }
    }

    for (int x = 0; x < w; ++x) {
        dq.clear();
        for (int y = 0; y < h + radius; ++y) {
            if (y < h) {
                uint8_t v = tmp[y * w + x];
                while (!dq.empty() && tmp[dq.back() * w + x] <= v) dq.pop_back();
                dq.push_back(y);
            }
            int outY = y - radius;
            if (outY >= 0) {
                if (!dq.empty() && dq.front() < outY - radius) dq.pop_front();
                out[outY * w + x] = tmp[dq.front() * w + x];
            }
        }
    }
}

void boxBlurChannel(const std::vector<uint8_t>& in, std::vector<uint8_t>& out, int w, int h, int radius) {
    std::vector<uint8_t> tmp(w * h);
    int win = 2 * radius + 1;

    for (int y = 0; y < h; ++y) {
        int sum = 0;
        const int row = y * w;
        for (int i = -radius; i <= radius; ++i) {
            sum += in[row + std::max(0, std::min(w - 1, i))];
        }
        for (int x = 0; x < w; ++x) {
            tmp[row + x] = static_cast<uint8_t>(sum / win);
            int addX = std::min(w - 1, x + radius + 1);
            int subX = std::max(0, x - radius);
            sum += in[row + addX] - in[row + subX];
        }
    }

    for (int x = 0; x < w; ++x) {
        int sum = 0;
        for (int i = -radius; i <= radius; ++i) {
            sum += tmp[std::max(0, std::min(h - 1, i)) * w + x];
        }
        for (int y = 0; y < h; ++y) {
            out[y * w + x] = static_cast<uint8_t>(sum / win);
            int addY = std::min(h - 1, y + radius + 1);
            int subY = std::max(0, y - radius);
            sum += tmp[addY * w + x] - tmp[subY * w + x];
        }
    }
}

void applyUnsharp(uint32_t* buf, int w, int h, float amount) {
    if (amount <= 0.02f || w < 3 || h < 3) return;
    std::vector<uint32_t> copy(buf, buf + w * h);
    for (int y = 1; y < h - 1; ++y) {
        for (int x = 1; x < w - 1; ++x) {
            int rSum = 0, gSum = 0, bSum = 0;
            for (int dy = -1; dy <= 1; ++dy) {
                for (int dx = -1; dx <= 1; ++dx) {
                    uint32_t p = copy[(y + dy) * w + (x + dx)];
                    rSum += getR(p); gSum += getG(p); bSum += getB(p);
                }
            }
            uint32_t c = copy[y * w + x];
            int cr = getR(c), cg = getG(c), cb = getB(c);
            int nr = static_cast<int>(cr + amount * (cr - rSum / 9.0f));
            int ng = static_cast<int>(cg + amount * (cg - gSum / 9.0f));
            int nb = static_cast<int>(cb + amount * (cb - bSum / 9.0f));
            buf[y * w + x] = packRGBA(clampByte(nr), clampByte(ng), clampByte(nb), getA(c));
        }
    }
}

void applySauvola(const uint32_t* src, uint32_t* dst, int w, int h, int radius, float k, uint8_t inkFloor) {
    const int stride = w + 1;
    std::vector<int64_t> sat(static_cast<size_t>(stride) * (h + 1), 0);
    std::vector<int64_t> satSq(static_cast<size_t>(stride) * (h + 1), 0);
    std::vector<uint8_t> gray(w * h);

    for (int y = 0; y < h; ++y) {
        int64_t rowSum = 0;
        int64_t rowSq = 0;
        for (int x = 0; x < w; ++x) {
            uint32_t p = src[y * w + x];
            uint8_t l = lumaBT709(getR(p), getG(p), getB(p));
            gray[y * w + x] = l;
            rowSum += l;
            rowSq += static_cast<int64_t>(l) * l;
            int idx = (y + 1) * stride + (x + 1);
            sat[idx] = sat[y * stride + (x + 1)] + rowSum;
            satSq[idx] = satSq[y * stride + (x + 1)] + rowSq;
        }
    }

    for (int y = 0; y < h; ++y) {
        int y0 = std::max(0, y - radius);
        int y1 = std::min(h - 1, y + radius);
        for (int x = 0; x < w; ++x) {
            int x0 = std::max(0, x - radius);
            int x1 = std::min(w - 1, x + radius);
            int area = (x1 - x0 + 1) * (y1 - y0 + 1);

            int64_t s = sat[(y1 + 1) * stride + (x1 + 1)]
                      - sat[y0 * stride + (x1 + 1)]
                      - sat[(y1 + 1) * stride + x0]
                      + sat[y0 * stride + x0];
            int64_t sq = satSq[(y1 + 1) * stride + (x1 + 1)]
                       - satSq[y0 * stride + (x1 + 1)]
                       - satSq[(y1 + 1) * stride + x0]
                       + satSq[y0 * stride + x0];

            double mean = static_cast<double>(s) / area;
            double var = std::max(0.0, static_cast<double>(sq) / area - mean * mean);
            double stdDev = std::sqrt(var);
            double threshold = mean * (1.0 + k * (stdDev / 128.0 - 1.0));
            uint8_t val = (gray[y * w + x] < threshold) ? inkFloor : 255u;
            dst[y * w + x] = packRGBA(val, val, val, 255u);
        }
    }
}

void removeShadowNormalization(const uint32_t* src, uint32_t* dst, int w, int h, bool boostColor) {
    const int n = w * h;
    std::vector<uint8_t> rIn(n), gIn(n), bIn(n);
    std::vector<uint8_t> rBg(n), gBg(n), bBg(n);
    std::vector<uint8_t> rSmooth(n), gSmooth(n), bSmooth(n);

    for (int i = 0; i < n; ++i) {
        rIn[i] = getR(src[i]);
        gIn[i] = getG(src[i]);
        bIn[i] = getB(src[i]);
    }

    int rad = std::max(9, std::min(31, std::min(w, h) / 36));
    maxFilterChannel(rIn, rBg, w, h, rad);
    maxFilterChannel(gIn, gBg, w, h, rad);
    maxFilterChannel(bIn, bBg, w, h, rad);

    int smoothRad = std::max(5, rad / 2);
    boxBlurChannel(rBg, rSmooth, w, h, smoothRad);
    boxBlurChannel(gBg, gSmooth, w, h, smoothRad);
    boxBlurChannel(bBg, bSmooth, w, h, smoothRad);

    for (int i = 0; i < n; ++i) {
        float nr = (rIn[i] * 255.0f) / std::max(28.0f, static_cast<float>(rSmooth[i]));
        float ng = (gIn[i] * 255.0f) / std::max(28.0f, static_cast<float>(gSmooth[i]));
        float nb = (bIn[i] * 255.0f) / std::max(28.0f, static_cast<float>(bSmooth[i]));

        if (boostColor) {
            // Pull near-white paper cleanly to pure white while deepening ink strokes.
            nr = (nr - 24.0f) * 1.18f;
            ng = (ng - 24.0f) * 1.18f;
            nb = (nb - 24.0f) * 1.18f;
            float avg = (nr + ng + nb) / 3.0f;
            if (avg > 218.0f) {
                float t = std::min(1.0f, (avg - 218.0f) / 30.0f);
                nr = nr * (1.0f - t) + 255.0f * t;
                ng = ng * (1.0f - t) + 255.0f * t;
                nb = nb * (1.0f - t) + 255.0f * t;
            }
        }
        dst[i] = packRGBA(clampByteF(nr), clampByteF(ng), clampByteF(nb), 255u);
    }
}

} // namespace

void applyFilterRGBA(
    const uint32_t* src,
    uint32_t* dst,
    int w,
    int h,
    int filterId,
    float brightness,
    float contrast,
    float sharpness
) {
    if (!src || !dst || w <= 0 || h <= 0) return;
    const int n = w * h;

    switch (filterId) {
        case FILTER_ORIGINAL:
            std::copy(src, src + n, dst);
            break;

        case FILTER_LIGHTEN: {
            uint8_t lut[256];
            for (int i = 0; i < 256; ++i) {
                float norm = i / 255.0f;
                float lifted = std::pow(norm, 0.72f) * 1.04f;
                lut[i] = clampByteF(lifted * 255.0f);
            }
            for (int i = 0; i < n; ++i) {
                uint32_t p = src[i];
                dst[i] = packRGBA(lut[getR(p)], lut[getG(p)], lut[getB(p)], 255u);
            }
            break;
        }

        case FILTER_ENHANCE:
            removeShadowNormalization(src, dst, w, h, true);
            applyUnsharp(dst, w, h, 0.35f);
            break;

        case FILTER_UHD_PRO: {
            removeShadowNormalization(src, dst, w, h, true);
            // Mild moire/noise damping followed by crisp typography sharpening.
            std::vector<uint32_t> tmp(dst, dst + n);
            for (int y = 1; y < h - 1; ++y) {
                for (int x = 1; x < w - 1; ++x) {
                    uint32_t c = tmp[y * w + x];
                    uint32_t l = tmp[y * w + x - 1];
                    uint32_t r = tmp[y * w + x + 1];
                    uint32_t u = tmp[(y - 1) * w + x];
                    uint32_t d = tmp[(y + 1) * w + x];
                    int avgR = (4 * getR(c) + getR(l) + getR(r) + getR(u) + getR(d)) >> 3;
                    int avgG = (4 * getG(c) + getG(l) + getG(r) + getG(u) + getG(d)) >> 3;
                    int avgB = (4 * getB(c) + getB(l) + getB(r) + getB(u) + getB(d)) >> 3;
                    // Preserve high-contrast text edges while smoothing mid-frequency moire.
                    int diff = std::abs(getR(c) - avgR) + std::abs(getG(c) - avgG) + std::abs(getB(c) - avgB);
                    if (diff < 42) {
                        dst[y * w + x] = packRGBA(clampByte(avgR), clampByte(avgG), clampByte(avgB), 255u);
                    }
                }
            }
            applyUnsharp(dst, w, h, 0.72f);
            break;
        }

        case FILTER_NO_SHADOW:
            removeShadowNormalization(src, dst, w, h, false);
            break;

        case FILTER_BW: {
            int rad = std::max(8, std::min(22, std::min(w, h) / 48));
            applySauvola(src, dst, w, h, rad, 0.22f, 12u);
            break;
        }

        case FILTER_ECO: {
            int rad = std::max(8, std::min(20, std::min(w, h) / 52));
            applySauvola(src, dst, w, h, rad, 0.26f, 68u);
            break;
        }

        case FILTER_GRAYSCALE: {
            int hist[256] = {};
            std::vector<uint8_t> luma(n);
            for (int i = 0; i < n; ++i) {
                uint8_t y = lumaBT709(getR(src[i]), getG(src[i]), getB(src[i]));
                luma[i] = y;
                hist[y]++;
            }
            int lo = 0, hi = 255, acc = 0;
            const int loCut = n / 100;
            const int hiCut = n - n / 100;
            for (int i = 0; i < 256; ++i) {
                acc += hist[i];
                if (acc <= loCut) lo = i;
                if (acc < hiCut) hi = i;
            }
            float span = std::max(1.0f, static_cast<float>(hi - lo));
            for (int i = 0; i < n; ++i) {
                uint8_t g = clampByteF((luma[i] - lo) * 255.0f / span);
                dst[i] = packRGBA(g, g, g, 255u);
            }
            break;
        }

        case FILTER_INVERT:
            for (int i = 0; i < n; ++i) {
                uint32_t p = src[i];
                uint8_t g = lumaBT709(getR(p), getG(p), getB(p));
                uint8_t inv = static_cast<uint8_t>(255 - g);
                dst[i] = packRGBA(inv, inv, inv, 255u);
            }
            break;

        case FILTER_NO_HANDWRITING: {
            // Normalize lighting first, then erase chromatic ink (blue/red/green pen) and light pencil.
            removeShadowNormalization(src, dst, w, h, true);
            for (int i = 0; i < n; ++i) {
                uint32_t p = dst[i];
                int r = getR(p), g = getG(p), b = getB(p);
                int maxC = std::max(r, std::max(g, b));
                int minC = std::min(r, std::min(g, b));
                int chroma = maxC - minC;
                int luma = lumaBT709(static_cast<uint8_t>(r), static_cast<uint8_t>(g), static_cast<uint8_t>(b));

                // Colored ink has high chroma; faint pencil has high luma. Keep dark neutral printed text.
                if (chroma > 26 || luma > 168) {
                    dst[i] = packRGBA(255, 255, 255, 255);
                } else {
                    uint8_t dark = clampByte(static_cast<int>(luma * 0.85f));
                    dst[i] = packRGBA(dark, dark, dark, 255);
                }
            }
            break;
        }

        case FILTER_ERASE_MARKS: {
            removeShadowNormalization(src, dst, w, h, true);
            for (int i = 0; i < n; ++i) {
                uint32_t p = dst[i];
                int r = getR(p), g = getG(p), b = getB(p);
                int maxC = std::max(r, std::max(g, b));
                int minC = std::min(r, std::min(g, b));
                int chroma = maxC - minC;
                int luma = lumaBT709(static_cast<uint8_t>(r), static_cast<uint8_t>(g), static_cast<uint8_t>(b));

                // Translucent watermarks and light colored stamps have elevated luma or strong single-channel bias.
                bool isLightWatermark = luma > 180;
                bool isColoredStamp = (chroma > 38 && luma > 105);
                if (isLightWatermark || isColoredStamp) {
                    dst[i] = packRGBA(255, 255, 255, 255);
                }
            }
            break;
        }

        default:
            std::copy(src, src + n, dst);
            break;
    }

    // Manual non-destructive Brightness (-1..1), Contrast (0.3..2.2), Sharpness (0..2).
    const bool hasToneAdj = std::fabs(brightness) > 0.005f || std::fabs(contrast - 1.0f) > 0.005f;
    if (hasToneAdj) {
        const float bShift = brightness * 96.0f;
        for (int i = 0; i < n; ++i) {
            uint32_t p = dst[i];
            float r = (getR(p) - 128.0f) * contrast + 128.0f + bShift;
            float g = (getG(p) - 128.0f) * contrast + 128.0f + bShift;
            float b = (getB(p) - 128.0f) * contrast + 128.0f + bShift;
            dst[i] = packRGBA(clampByteF(r), clampByteF(g), clampByteF(b), getA(p));
        }
    }

    if (sharpness > 0.02f) {
        applyUnsharp(dst, w, h, sharpness);
    }
}

void extractTransparentSignatureRGBA(const uint32_t* src, uint32_t* dst, int w, int h, int inkColorRgb) {
    if (!src || !dst || w <= 0 || h <= 0) return;
    const int n = w * h;
    int hist[256] = {};
    std::vector<uint8_t> gray(n);
    for (int i = 0; i < n; ++i) {
        uint8_t g = lumaBT709(getR(src[i]), getG(src[i]), getB(src[i]));
        gray[i] = g;
        hist[g]++;
    }

    // Otsu threshold to cleanly isolate dark pen/stamp strokes from paper background.
    double total = static_cast<double>(n);
    double sumAll = 0.0;
    for (int i = 0; i < 256; ++i) sumAll += i * hist[i];
    double sumB = 0.0, wB = 0.0, maxVar = -1.0;
    int threshold = 160;
    for (int t = 0; t < 256; ++t) {
        wB += hist[t];
        if (wB <= 0.0) continue;
        double wF = total - wB;
        if (wF <= 0.0) break;
        sumB += t * hist[t];
        double mB = sumB / wB;
        double mF = (sumAll - sumB) / wF;
        double between = wB * wF * (mB - mF) * (mB - mF);
        if (between > maxVar) {
            maxVar = between;
            threshold = t;
        }
    }
    threshold = std::max(70, std::min(210, threshold));

    const bool overrideColor = (inkColorRgb >= 0);
    const uint8_t targetR = static_cast<uint8_t>((inkColorRgb >> 16) & 0xFF);
    const uint8_t targetG = static_cast<uint8_t>((inkColorRgb >> 8) & 0xFF);
    const uint8_t targetB = static_cast<uint8_t>(inkColorRgb & 0xFF);

    for (int i = 0; i < n; ++i) {
        int g = gray[i];
        if (g >= threshold + 16) {
            dst[i] = packRGBA(0, 0, 0, 0);
        } else {
            float opacity = (threshold + 16 - g) / 36.0f;
            uint8_t alpha = clampByteF(std::min(1.0f, opacity) * 255.0f);
            if (overrideColor) {
                dst[i] = packRGBA(targetR, targetG, targetB, alpha);
            } else {
                uint32_t p = src[i];
                dst[i] = packRGBA(getR(p), getG(p), getB(p), alpha);
            }
        }
    }
}

} // namespace opendoc

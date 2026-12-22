#include "opendoc_cv.h"
#include <array>
#include <cmath>

namespace opendoc {

namespace {

struct Pt {
    float x;
    float y;
};

float cross2(const Pt& o, const Pt& a, const Pt& b) {
    return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x);
}

float quadArea(const std::array<Pt, 4>& q) {
    float a = 0.0f;
    for (int i = 0; i < 4; ++i) {
        int j = (i + 1) & 3;
        a += q[i].x * q[j].y - q[j].x * q[i].y;
    }
    return std::fabs(a) * 0.5f;
}

bool solveLinear8(double A[8][9], double x[8]) {
    for (int col = 0; col < 8; ++col) {
        int pivot = col;
        double maxVal = std::fabs(A[col][col]);
        for (int row = col + 1; row < 8; ++row) {
            double v = std::fabs(A[row][col]);
            if (v > maxVal) {
                maxVal = v;
                pivot = row;
            }
        }
        if (maxVal < 1e-10) return false;
        if (pivot != col) {
            for (int k = col; k < 9; ++k) std::swap(A[col][k], A[pivot][k]);
        }
        double invDiag = 1.0 / A[col][col];
        for (int k = col; k < 9; ++k) A[col][k] *= invDiag;
        for (int row = 0; row < 8; ++row) {
            if (row == col) continue;
            double factor = A[row][col];
            if (std::fabs(factor) < 1e-12) continue;
            for (int k = col; k < 9; ++k) {
                A[row][k] -= factor * A[col][k];
            }
        }
    }
    for (int i = 0; i < 8; ++i) x[i] = A[i][8];
    return true;
}

} // namespace

void detectDocumentQuadRGBA(const uint32_t* pixels, int w, int h, float outQuad9[9]) {
    // Fallback default: slight inset framing so user gets immediately editable corners.
    auto setDefault = [&]() {
        outQuad9[0] = 0.06f; outQuad9[1] = 0.06f;
        outQuad9[2] = 0.94f; outQuad9[3] = 0.06f;
        outQuad9[4] = 0.94f; outQuad9[5] = 0.94f;
        outQuad9[6] = 0.06f; outQuad9[7] = 0.94f;
        outQuad9[8] = 0.0f;
    };

    if (!pixels || w < 16 || h < 16) {
        setDefault();
        return;
    }

    const int maxSide = 256;
    const float scale = std::min(1.0f, static_cast<float>(maxSide) / static_cast<float>(std::max(w, h)));
    const int sw = std::max(16, static_cast<int>(w * scale));
    const int sh = std::max(16, static_cast<int>(h * scale));

    std::vector<uint8_t> gray(sw * sh);
    for (int y = 0; y < sh; ++y) {
        int sy = std::min(h - 1, static_cast<int>(y / scale));
        for (int x = 0; x < sw; ++x) {
            int sx = std::min(w - 1, static_cast<int>(x / scale));
            uint32_t px = pixels[sy * w + sx];
            gray[y * sw + x] = lumaBT709(getR(px), getG(px), getB(px));
        }
    }

    // 3x3 Gaussian smoothing to suppress sensor noise.
    std::vector<uint8_t> blur(sw * sh, 0);
    for (int y = 1; y < sh - 1; ++y) {
        for (int x = 1; x < sw - 1; ++x) {
            int s = gray[(y - 1) * sw + (x - 1)] + 2 * gray[(y - 1) * sw + x] + gray[(y - 1) * sw + (x + 1)]
                  + 2 * gray[y * sw + (x - 1)] + 4 * gray[y * sw + x] + 2 * gray[y * sw + (x + 1)]
                  + gray[(y + 1) * sw + (x - 1)] + 2 * gray[(y + 1) * sw + x] + gray[(y + 1) * sw + (x + 1)];
            blur[y * sw + x] = static_cast<uint8_t>(s >> 4);
        }
    }

    // Sobel gradient magnitude + adaptive threshold based on mean+sigma.
    std::vector<int> mag(sw * sh, 0);
    double sumMag = 0.0;
    double sumSq = 0.0;
    int count = 0;
    for (int y = 2; y < sh - 2; ++y) {
        for (int x = 2; x < sw - 2; ++x) {
            int gx = -blur[(y - 1) * sw + (x - 1)] + blur[(y - 1) * sw + (x + 1)]
                     - 2 * blur[y * sw + (x - 1)] + 2 * blur[y * sw + (x + 1)]
                     - blur[(y + 1) * sw + (x - 1)] + blur[(y + 1) * sw + (x + 1)];
            int gy = -blur[(y - 1) * sw + (x - 1)] - 2 * blur[(y - 1) * sw + x] - blur[(y - 1) * sw + (x + 1)]
                     + blur[(y + 1) * sw + (x - 1)] + 2 * blur[(y + 1) * sw + x] + blur[(y + 1) * sw + (x + 1)];
            int m = std::abs(gx) + std::abs(gy);
            mag[y * sw + x] = m;
            sumMag += m;
            sumSq += static_cast<double>(m) * m;
            ++count;
        }
    }

    if (count == 0) {
        setDefault();
        return;
    }

    double mean = sumMag / count;
    double var = std::max(0.0, sumSq / count - mean * mean);
    int thresh = std::max(45, static_cast<int>(mean + 1.35 * std::sqrt(var)));

    // Find extremal high-edge points near the four corners using diagonal projections.
    Pt tl{static_cast<float>(sw), static_cast<float>(sh)};
    Pt tr{0.0f, static_cast<float>(sh)};
    Pt br{0.0f, 0.0f};
    Pt bl{static_cast<float>(sw), 0.0f};

    float minSum = 1e9f, maxSum = -1e9f;
    float minDiff = 1e9f, maxDiff = -1e9f;
    int edgeHits = 0;

    for (int y = 3; y < sh - 3; ++y) {
        for (int x = 3; x < sw - 3; ++x) {
            if (mag[y * sw + x] >= thresh) {
                ++edgeHits;
                float fx = static_cast<float>(x);
                float fy = static_cast<float>(y);
                float s = fx + fy;
                float d = fx - fy;
                if (s < minSum) { minSum = s; tl = {fx, fy}; }
                if (s > maxSum) { maxSum = s; br = {fx, fy}; }
                if (d > maxDiff) { maxDiff = d; tr = {fx, fy}; }
                if (d < minDiff) { minDiff = d; bl = {fx, fy}; }
            }
        }
    }

    std::array<Pt, 4> q = {tl, tr, br, bl};
    float area = quadArea(q);
    float totalArea = static_cast<float>(sw * sh);
    float areaRatio = area / std::max(1.0f, totalArea);

    bool convex = true;
    for (int i = 0; i < 4; ++i) {
        float c = cross2(q[i], q[(i + 1) & 3], q[(i + 2) & 3]);
        if (c <= 0.0f) convex = false;
    }

    if (edgeHits < 40 || !convex || areaRatio < 0.12f || areaRatio > 0.97f) {
        setDefault();
        return;
    }

    auto clamp01 = [](float v) { return std::max(0.0f, std::min(1.0f, v)); };
    outQuad9[0] = clamp01(tl.x / static_cast<float>(sw - 1));
    outQuad9[1] = clamp01(tl.y / static_cast<float>(sh - 1));
    outQuad9[2] = clamp01(tr.x / static_cast<float>(sw - 1));
    outQuad9[3] = clamp01(tr.y / static_cast<float>(sh - 1));
    outQuad9[4] = clamp01(br.x / static_cast<float>(sw - 1));
    outQuad9[5] = clamp01(br.y / static_cast<float>(sh - 1));
    outQuad9[6] = clamp01(bl.x / static_cast<float>(sw - 1));
    outQuad9[7] = clamp01(bl.y / static_cast<float>(sh - 1));
    outQuad9[8] = std::min(1.0f, areaRatio * 1.15f);
}

bool perspectiveWarpRGBA(
    const uint32_t* src, int srcW, int srcH,
    uint32_t* dst, int dstW, int dstH,
    const float quad8[8],
    float fineAngleDeg
) {
    if (!src || !dst || srcW < 2 || srcH < 2 || dstW < 2 || dstH < 2) return false;

    const double sx[4] = {
        quad8[0] * (srcW - 1),
        quad8[2] * (srcW - 1),
        quad8[4] * (srcW - 1),
        quad8[6] * (srcW - 1)
    };
    const double sy[4] = {
        quad8[1] * (srcH - 1),
        quad8[3] * (srcH - 1),
        quad8[5] * (srcH - 1),
        quad8[7] * (srcH - 1)
    };
    const double dx[4] = {0.0, static_cast<double>(dstW - 1), static_cast<double>(dstW - 1), 0.0};
    const double dy[4] = {0.0, 0.0, static_cast<double>(dstH - 1), static_cast<double>(dstH - 1)};

    // Solve homography mapping destination (dx, dy) -> source (sx, sy).
    double M[8][9] = {};
    for (int i = 0; i < 4; ++i) {
        int r1 = i * 2;
        int r2 = i * 2 + 1;
        M[r1][0] = dx[i]; M[r1][1] = dy[i]; M[r1][2] = 1.0;
        M[r1][6] = -dx[i] * sx[i]; M[r1][7] = -dy[i] * sx[i]; M[r1][8] = sx[i];

        M[r2][3] = dx[i]; M[r2][4] = dy[i]; M[r2][5] = 1.0;
        M[r2][6] = -dx[i] * sy[i]; M[r2][7] = -dy[i] * sy[i]; M[r2][8] = sy[i];
    }

    double h[8];
    if (!solveLinear8(M, h)) return false;

    const double rad = -static_cast<double>(fineAngleDeg) * 3.141592653589793 / 180.0;
    const double cosA = std::cos(rad);
    const double sinA = std::sin(rad);
    const double cx = (dstW - 1) * 0.5;
    const double cy = (dstH - 1) * 0.5;
    const bool applyFine = std::fabs(fineAngleDeg) > 0.05f;

    for (int y = 0; y < dstH; ++y) {
        uint32_t* outRow = dst + y * dstW;
        for (int x = 0; x < dstW; ++x) {
            double ux = static_cast<double>(x);
            double uy = static_cast<double>(y);
            if (applyFine) {
                double rx = ux - cx;
                double ry = uy - cy;
                ux = rx * cosA - ry * sinA + cx;
                uy = rx * sinA + ry * cosA + cy;
            }

            double denom = h[6] * ux + h[7] * uy + 1.0;
            if (std::fabs(denom) < 1e-8) {
                outRow[x] = packRGBA(255, 255, 255, 255);
                continue;
            }
            double fx = (h[0] * ux + h[1] * uy + h[2]) / denom;
            double fy = (h[3] * ux + h[4] * uy + h[5]) / denom;

            if (fx < 0.0 || fy < 0.0 || fx >= srcW - 1 || fy >= srcH - 1) {
                int clX = std::max(0, std::min(srcW - 1, static_cast<int>(fx + 0.5)));
                int clY = std::max(0, std::min(srcH - 1, static_cast<int>(fy + 0.5)));
                outRow[x] = src[clY * srcW + clX];
                continue;
            }

            int x0 = static_cast<int>(fx);
            int y0 = static_cast<int>(fy);
            float tx = static_cast<float>(fx - x0);
            float ty = static_cast<float>(fy - y0);
            float itx = 1.0f - tx;
            float ity = 1.0f - ty;

            uint32_t p00 = src[y0 * srcW + x0];
            uint32_t p10 = src[y0 * srcW + x0 + 1];
            uint32_t p01 = src[(y0 + 1) * srcW + x0];
            uint32_t p11 = src[(y0 + 1) * srcW + x0 + 1];

            float w00 = itx * ity;
            float w10 = tx * ity;
            float w01 = itx * ty;
            float w11 = tx * ty;

            uint8_t r = clampByteF(getR(p00) * w00 + getR(p10) * w10 + getR(p01) * w01 + getR(p11) * w11);
            uint8_t g = clampByteF(getG(p00) * w00 + getG(p10) * w10 + getG(p01) * w01 + getG(p11) * w11);
            uint8_t b = clampByteF(getB(p00) * w00 + getB(p10) * w10 + getB(p01) * w01 + getB(p11) * w11);
            outRow[x] = packRGBA(r, g, b, 255);
        }
    }
    return true;
}

} // namespace opendoc

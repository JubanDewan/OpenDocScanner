#include "opendoc_cv.h"
#include <queue>

namespace opendoc {

// Fast inward boundary-marching inpainting (Telea-style distance propagation + smoothing)
// for Smart Erase of fingers, staples, and blemishes on scanned pages.
void smartEraseInpaintRGBA(
    const uint32_t* src,
    const uint32_t* mask,
    uint32_t* dst,
    int w,
    int h
) {
    if (!src || !mask || !dst || w < 3 || h < 3) return;
    const int n = w * h;
    std::vector<float> r(n), g(n), b(n);
    std::vector<uint8_t> state(n, 0); // 0 = known, 1 = band, 2 = unknown

    std::queue<int> frontier;
    for (int i = 0; i < n; ++i) {
        uint32_t p = src[i];
        r[i] = static_cast<float>(getR(p));
        g[i] = static_cast<float>(getG(p));
        b[i] = static_cast<float>(getB(p));
        if (getA(mask[i]) > 32 || getR(mask[i]) > 128) {
            state[i] = 2;
        }
    }

    const int dx4[4] = {-1, 1, 0, 0};
    const int dy4[4] = {0, 0, -1, 1};

    for (int y = 0; y < h; ++y) {
        for (int x = 0; x < w; ++x) {
            int idx = y * w + x;
            if (state[idx] != 2) continue;
            for (int k = 0; k < 4; ++k) {
                int nx = x + dx4[k], ny = y + dy4[k];
                if (nx >= 0 && nx < w && ny >= 0 && ny < h && state[ny * w + nx] == 0) {
                    state[idx] = 1;
                    frontier.push(idx);
                    break;
                }
            }
        }
    }

    std::vector<int> filledOrder;
    filledOrder.reserve(n / 8);

    while (!frontier.empty()) {
        int idx = frontier.front();
        frontier.pop();
        int x = idx % w;
        int y = idx / w;

        float sumR = 0.0f, sumG = 0.0f, sumB = 0.0f, wSum = 0.0f;
        for (int dy = -2; dy <= 2; ++dy) {
            int ny = y + dy;
            if (ny < 0 || ny >= h) continue;
            for (int dx = -2; dx <= 2; ++dx) {
                int nx = x + dx;
                if (nx < 0 || nx >= w) continue;
                int nIdx = ny * w + nx;
                if (state[nIdx] == 0) {
                    float dist2 = static_cast<float>(dx * dx + dy * dy);
                    float weight = 1.0f / std::max(1.0f, dist2);
                    sumR += r[nIdx] * weight;
                    sumG += g[nIdx] * weight;
                    sumB += b[nIdx] * weight;
                    wSum += weight;
                }
            }
        }
        if (wSum > 0.0f) {
            r[idx] = sumR / wSum;
            g[idx] = sumG / wSum;
            b[idx] = sumB / wSum;
        }
        state[idx] = 0;
        filledOrder.push_back(idx);

        for (int k = 0; k < 4; ++k) {
            int nx = x + dx4[k], ny = y + dy4[k];
            if (nx >= 0 && nx < w && ny >= 0 && ny < h) {
                int nIdx = ny * w + nx;
                if (state[nIdx] == 2) {
                    state[nIdx] = 1;
                    frontier.push(nIdx);
                }
            }
        }
    }

    // 4 relaxation diffusion iterations strictly inside erased pixels to eliminate seam ridges.
    for (int iter = 0; iter < 4; ++iter) {
        for (int idx : filledOrder) {
            int x = idx % w;
            int y = idx / w;
            if (x <= 0 || x >= w - 1 || y <= 0 || y >= h - 1) continue;
            r[idx] = 0.25f * (r[idx - 1] + r[idx + 1] + r[idx - w] + r[idx + w]);
            g[idx] = 0.25f * (g[idx - 1] + g[idx + 1] + g[idx - w] + g[idx + w]);
            b[idx] = 0.25f * (b[idx - 1] + b[idx + 1] + b[idx - w] + b[idx + w]);
        }
    }

    for (int i = 0; i < n; ++i) {
        dst[i] = packRGBA(clampByteF(r[i]), clampByteF(g[i]), clampByteF(b[i]), getA(src[i]));
    }
}

} // namespace opendoc

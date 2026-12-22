#include "opendoc_cv.h"
#include <queue>

namespace opendoc {

void segmentPortraitBackgroundRGBA(
    const uint32_t* src,
    uint32_t* dst,
    int w,
    int h,
    uint32_t bgColorRGBA
) {
    if (!src || !dst || w < 16 || h < 16) return;
    const int n = w * h;

    // Sample top & side border pixels to model the backdrop color mean and variance.
    double sumR = 0, sumG = 0, sumB = 0;
    double sqR = 0, sqG = 0, sqB = 0;
    int samples = 0;
    const int strip = std::max(4, std::min(w, h) / 24);

    auto addSample = [&](int x, int y) {
        uint32_t p = src[y * w + x];
        double r = getR(p), g = getG(p), b = getB(p);
        sumR += r; sumG += g; sumB += b;
        sqR += r * r; sqG += g * g; sqB += b * b;
        ++samples;
    };

    for (int y = 0; y < strip; ++y) {
        for (int x = 0; x < w; x += 2) addSample(x, y);
    }
    for (int y = strip; y < static_cast<int>(h * 0.72f); y += 2) {
        for (int x = 0; x < strip; ++x) addSample(x, y);
        for (int x = w - strip; x < w; ++x) addSample(x, y);
    }

    const double meanR = sumR / std::max(1, samples);
    const double meanG = sumG / std::max(1, samples);
    const double meanB = sumB / std::max(1, samples);
    const double stdDev = std::sqrt(
        std::max(16.0, (sqR + sqG + sqB) / std::max(1, samples) - (meanR * meanR + meanG * meanG + meanB * meanB))
    );
    const double bgThresh = std::max(34.0, std::min(78.0, stdDev * 2.1 + 18.0));

    // Seed flood-fill from top & upper side borders so enclosed clothes/eyes stay foreground.
    std::vector<uint8_t> isBg(n, 0);
    std::queue<int> q;

    auto colorDist = [&](uint32_t p) {
        double dr = getR(p) - meanR;
        double dg = getG(p) - meanG;
        double db = getB(p) - meanB;
        return std::sqrt(dr * dr + dg * dg + db * db);
    };

    auto trySeed = [&](int x, int y) {
        int idx = y * w + x;
        if (!isBg[idx] && colorDist(src[idx]) <= bgThresh * 1.15) {
            isBg[idx] = 1;
            q.push(idx);
        }
    };

    for (int x = 0; x < w; ++x) trySeed(x, 0);
    for (int y = 0; y < static_cast<int>(h * 0.85f); ++y) {
        trySeed(0, y);
        trySeed(w - 1, y);
    }

    const int dx4[4] = {-1, 1, 0, 0};
    const int dy4[4] = {0, 0, -1, 1};

    while (!q.empty()) {
        int idx = q.front();
        q.pop();
        int x = idx % w;
        int y = idx / w;
        uint32_t curPx = src[idx];

        // Spatial prior: keep central face/torso region stricter against accidental bleed.
        float nx = (x - w * 0.5f) / (w * 0.24f);
        float ny = (y - h * 0.48f) / (h * 0.30f);
        bool inCoreForeground = (nx * nx + ny * ny) < 1.0f;
        double localThresh = inCoreForeground ? bgThresh * 0.62 : bgThresh;

        for (int k = 0; k < 4; ++k) {
            int nx2 = x + dx4[k], ny2 = y + dy4[k];
            if (nx2 < 0 || nx2 >= w || ny2 < 0 || ny2 >= h) continue;
            int nIdx = ny2 * w + nx2;
            if (isBg[nIdx]) continue;
            uint32_t np = src[nIdx];
            double dModel = colorDist(np);
            double dStep = std::abs(static_cast<int>(getR(np)) - static_cast<int>(getR(curPx)))
                         + std::abs(static_cast<int>(getG(np)) - static_cast<int>(getG(curPx)))
                         + std::abs(static_cast<int>(getB(np)) - static_cast<int>(getB(curPx)));
            if (dModel <= localThresh && dStep <= 68.0) {
                isBg[nIdx] = 1;
                q.push(nIdx);
            }
        }
    }

    // 3x3 alpha feathering for smooth hairline and shoulder edges.
    const uint8_t bgR = getR(bgColorRGBA);
    const uint8_t bgG = getG(bgColorRGBA);
    const uint8_t bgB = getB(bgColorRGBA);

    for (int y = 0; y < h; ++y) {
        for (int x = 0; x < w; ++x) {
            int bgVotes = 0, totalVotes = 0;
            for (int dy = -1; dy <= 1; ++dy) {
                int ny = y + dy;
                if (ny < 0 || ny >= h) continue;
                for (int dx = -1; dx <= 1; ++dx) {
                    int nx = x + dx;
                    if (nx < 0 || nx >= w) continue;
                    bgVotes += isBg[ny * w + nx];
                    ++totalVotes;
                }
            }
            float bgAlpha = static_cast<float>(bgVotes) / static_cast<float>(totalVotes);
            uint32_t fg = src[y * w + x];
            uint8_t r = clampByteF(getR(fg) * (1.0f - bgAlpha) + bgR * bgAlpha);
            uint8_t g = clampByteF(getG(fg) * (1.0f - bgAlpha) + bgG * bgAlpha);
            uint8_t b = clampByteF(getB(fg) * (1.0f - bgAlpha) + bgB * bgAlpha);
            dst[y * w + x] = packRGBA(r, g, b, 255u);
        }
    }
}

std::vector<float> detectObjectsCountRGBA(const uint32_t* src, int w, int h) {
    std::vector<float> centroids;
    if (!src || w < 16 || h < 16) return centroids;

    const int maxDim = 320;
    const float scale = std::min(1.0f, static_cast<float>(maxDim) / static_cast<float>(std::max(w, h)));
    const int sw = std::max(16, static_cast<int>(w * scale));
    const int sh = std::max(16, static_cast<int>(h * scale));

    std::vector<uint8_t> gray(sw * sh);
    double sum = 0.0;
    for (int y = 0; y < sh; ++y) {
        int sy = std::min(h - 1, static_cast<int>(y / scale));
        for (int x = 0; x < sw; ++x) {
            int sx = std::min(w - 1, static_cast<int>(x / scale));
            uint32_t p = src[sy * w + sx];
            uint8_t g = lumaBT709(getR(p), getG(p), getB(p));
            gray[y * sw + x] = g;
            sum += g;
        }
    }

    // Compare against border average so both dark-on-light and light-on-dark items are counted.
    double borderSum = 0.0;
    int borderN = 0;
    for (int x = 0; x < sw; ++x) {
        borderSum += gray[x] + gray[(sh - 1) * sw + x];
        borderN += 2;
    }
    const double bgMean = borderSum / std::max(1, borderN);
    const bool brightObjects = (sum / (sw * sh)) > bgMean;

    std::vector<uint8_t> bin(sw * sh, 0);
    for (int i = 0; i < sw * sh; ++i) {
        double diff = brightObjects ? (gray[i] - bgMean) : (bgMean - gray[i]);
        if (diff > 28.0) bin[i] = 1;
    }

    // 3x3 erosion to separate lightly touching items.
    std::vector<uint8_t> eroded(sw * sh, 0);
    for (int y = 1; y < sh - 1; ++y) {
        for (int x = 1; x < sw - 1; ++x) {
            if (bin[y * sw + x] && bin[(y - 1) * sw + x] && bin[(y + 1) * sw + x]
                && bin[y * sw + x - 1] && bin[y * sw + x + 1]) {
                eroded[y * sw + x] = 1;
            }
        }
    }

    std::vector<uint8_t> visited(sw * sh, 0);
    std::queue<int> bfs;
    const int minBlobArea = std::max(10, (sw * sh) / 2400);
    const int maxBlobArea = (sw * sh) / 5;
    const int dx4[4] = {-1, 1, 0, 0};
    const int dy4[4] = {0, 0, -1, 1};

    for (int y = 1; y < sh - 1; ++y) {
        for (int x = 1; x < sw - 1; ++x) {
            int start = y * sw + x;
            if (!eroded[start] || visited[start]) continue;
            visited[start] = 1;
            bfs.push(start);
            int area = 0;
            double sxSum = 0.0, sySum = 0.0;
            while (!bfs.empty()) {
                int cur = bfs.front();
                bfs.pop();
                int cx = cur % sw, cy = cur / sw;
                ++area;
                sxSum += cx;
                sySum += cy;
                for (int k = 0; k < 4; ++k) {
                    int nx = cx + dx4[k], ny = cy + dy4[k];
                    if (nx >= 0 && nx < sw && ny >= 0 && ny < sh) {
                        int nIdx = ny * sw + nx;
                        if (eroded[nIdx] && !visited[nIdx]) {
                            visited[nIdx] = 1;
                            bfs.push(nIdx);
                        }
                    }
                }
            }
            if (area >= minBlobArea && area <= maxBlobArea) {
                centroids.push_back(static_cast<float>((sxSum / area) / sw));
                centroids.push_back(static_cast<float>((sySum / area) / sh));
            }
        }
    }
    return centroids;
}

std::vector<float> detectTableGridRGBA(const uint32_t* src, int w, int h) {
    // Returns [rowCount, y0, y1, ..., colCount, x0, x1, ...] normalized to [0..1].
    std::vector<float> rows;
    std::vector<float> cols;
    if (!src || w < 32 || h < 32) return {0.0f, 0.0f};

    std::vector<int> rowDark(h, 0);
    std::vector<int> colDark(w, 0);

    for (int y = 0; y < h; ++y) {
        for (int x = 0; x < w; ++x) {
            uint32_t p = src[y * w + x];
            if (lumaBT709(getR(p), getG(p), getB(p)) < 165) {
                rowDark[y]++;
                colDark[x]++;
            }
        }
    }

    auto collectPeaks = [](const std::vector<int>& proj, int length, float ratioThreshold) {
        std::vector<float> lines;
        int minGap = std::max(8, length / 35);
        int lastIdx = -minGap;
        int cut = static_cast<int>(length * ratioThreshold);
        for (int i = 2; i < length - 2; ++i) {
            if (proj[i] >= cut && i - lastIdx >= minGap) {
                lines.push_back(static_cast<float>(i) / static_cast<float>(length - 1));
                lastIdx = i;
            }
        }
        return lines;
    };

    rows = collectPeaks(rowDark, h, 0.38f);
    cols = collectPeaks(colDark, w, 0.35f);

    if (rows.size() < 2) rows = {0.0f, 0.25f, 0.5f, 0.75f, 1.0f};
    if (cols.size() < 2) cols = {0.0f, 0.33f, 0.66f, 1.0f};

    std::vector<float> packed;
    packed.push_back(static_cast<float>(rows.size()));
    for (float y : rows) packed.push_back(y);
    packed.push_back(static_cast<float>(cols.size()));
    for (float x : cols) packed.push_back(x);
    return packed;
}

} // namespace opendoc

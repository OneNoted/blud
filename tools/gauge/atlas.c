#include "text_atlas_android.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

enum { SCALE = 3, TALL = 55 };

static unsigned drawn;

static uint8_t ink_of(const uint8_t *text, uint64_t len) {
    uint32_t h = 7;
    for (uint64_t i = 0; i < len; i++) h = h * 31 + text[i];
    return (uint8_t)(h % 255 + 1);
}

static bool rasterize(void *ctx, const uint8_t *text, uint64_t len, float size, uint32_t face, float scale, uint32_t ink, BloodAndroidTextBitmap *out) {
    (void)ctx, (void)face, (void)ink;
    drawn++;
    out->width = (uint32_t)(len * size * 0.6f * scale);
    out->height = TALL;
    out->baseline_y = 40;
    out->advance_dp = (float)len * size * 0.6f;
    out->alpha = malloc((size_t)out->width * out->height);
    memset(out->alpha, ink_of(text, len), (size_t)out->width * out->height);
    return true;
}

static void release(BloodAndroidTextBitmap *b) { free(b->alpha); }

static int cmp(const void *a, const void *b) { return *(const unsigned *)a < *(const unsigned *)b ? -1 : *(const unsigned *)a > *(const unsigned *)b; }

static int scroll(const char *name, unsigned cells, unsigned shown, unsigned beside, unsigned still) {
    BloodAndroidTextSource src = { .rasterize = rasterize, .free_bitmap = release, .encoded = true };
    BloodAndroidTextAtlas *a = blood_android_text_atlas_create(0, SCALE, &src);
    static uint8_t bytes[1 << 20];
    static TextRun runs[512];
    static BloodAndroidTextQuad quads[512];
    unsigned frames = 1200, wrong = 0, missing = 0, wipes = 0;
    unsigned *redrawn = calloc(frames, sizeof(*redrawn)), *rows = calloc(frames, sizeof(*rows));
    for (unsigned f = 0; f < frames; f++) {
        unsigned n = 0, at = 0;
        unsigned top = f * 26 / 22;
        for (unsigned i = 0; i < still + beside + shown; i++) {
            bool rolls = i >= still + beside;
            unsigned id = rolls ? top + i : 100000 + i;
            unsigned len = rolls ? cells - id * 7 % 9 : 8 + id * 5 % 22;
            char line[256];
            memset(line, 'a' + id % 26, sizeof(line));
            snprintf(line, sizeof(line), "%u", id);
            line[strlen(line)] = ' ';
            memcpy(bytes + at, line, len);
            TextRun r = { .size_milli = 14 * 16, .byte_off = at, .byte_len = len, .rgba = { 220, 217, 211, 255 } };
            float rect[4] = { 20, (float)(i * 22), 1000, 22 };
            memcpy(&r.rect, rect, sizeof(rect));
            runs[n++] = r;
            at += len;
        }
        drawn = 0;
        uint32_t base = 0, over = 0, y0 = 0, y1 = 0, wide = 0;
        blood_android_text_atlas_shape(a, runs, n, bytes, at, NULL, 0, quads, 512, &base, &over);
        const uint8_t *px = blood_android_text_atlas_pixels(a, &wide);
        if (base != n) missing += n - base;
        for (unsigned i = 0; i < base; i++) {
            uint32_t x = (uint32_t)(quads[i].uv[0] * wide + 0.5f), y = (uint32_t)(quads[i].uv[1] * blood_android_text_atlas_height(wide) + 0.5f);
            unsigned row = (unsigned)(quads[i].rect[1] / 22 + 0.5f);
            const TextRun *r = &runs[row < n ? row : n - 1];
            uint8_t ink = ink_of(bytes + r->byte_off, r->byte_len);
            uint32_t end = (uint32_t)(quads[i].uv[2] * wide + 0.5f);
            for (uint32_t k = 0; k < TALL; k += 6) if (px[(size_t)(y + k) * wide + x] != ink || px[(size_t)(y + k) * wide + end - 1] != ink) { wrong++; break; }
        }
        blood_android_text_atlas_take_dirty(a, &y0, &y1);
        redrawn[f] = drawn;
        rows[f] = y1 - y0;
        if (f > 0 && drawn > n / 2) wipes++;
    }
    qsort(redrawn + 1, frames - 1, sizeof(*redrawn), cmp);
    qsort(rows + 1, frames - 1, sizeof(*rows), cmp);
    printf("%-22s lines redrawn in a frame: usual %u, 99th of 100 %u, worst %u | rows sent: 99th %u, worst %u | whole screens redrawn %u | wrong %u, missing %u\n", name, redrawn[frames / 2], redrawn[frames * 99 / 100], redrawn[frames - 1], rows[frames * 99 / 100], rows[frames - 1], wipes, wrong, missing);
    free(redrawn), free(rows);
    blood_android_text_atlas_destroy(a);
    return wrong || missing;
}

int main(void) {
    int failed = scroll("closed, 39 cells", 39, 32, 0, 14);
    failed |= scroll("open, 50 cells", 50, 33, 30, 14);
    failed |= scroll("open, large text", 74, 40, 30, 14);
    return failed;
}

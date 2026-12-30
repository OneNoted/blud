#pragma once

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#include "text_android.h"
#include "../../ui_host_abi.h"

#ifdef __cplusplus
extern "C" {
#endif

#define BLOOD_ANDROID_ATLAS_DEFAULT_DIM 2048u
#define BLOOD_ANDROID_ATLAS_MIN_DIM     256u
#define BLOOD_ANDROID_ATLAS_MAX_DIM     4096u
#define BLOOD_ANDROID_ATLAS_MAX_RUNS    262144u
#define BLOOD_ANDROID_ATLAS_MAX_KEY_BYTES 65536u

typedef struct BloodAndroidTextAtlas BloodAndroidTextAtlas;

typedef struct BloodAndroidTextSource {
    void *ctx;
    bool (*rasterize)(
        void *ctx,
        const uint8_t *text,
        uint64_t text_len,
        float size_pt,
        uint32_t face,
        float scale,
        uint32_t ink,
        BloodAndroidTextBitmap *out);
    bool (*font_metrics)(void *ctx, float size_pt, uint32_t face, float out[4]);
    void (*free_bitmap)(BloodAndroidTextBitmap *bmp);
    bool encoded;
} BloodAndroidTextSource;

typedef struct BloodAndroidTextQuad {
    float rect[4];
    float uv[4];
    float color[4];
    float clip[4];
    float clip_radii[4];
    float fade_y;
    float fade_clip_y[2];
    uint8_t overlay;
    uint8_t band;
    bool colored;
} BloodAndroidTextQuad;

static inline uint32_t blood_android_text_atlas_height(uint32_t dim) {
    return dim <= BLOOD_ANDROID_ATLAS_MAX_DIM / 2u ? dim * 2u : dim;
}

BLOOD_ANDROID_EXPORT BloodAndroidTextAtlas *blood_android_text_atlas_create(
    uint32_t dim,
    float scale,
    const BloodAndroidTextSource *src);

BLOOD_ANDROID_EXPORT void blood_android_text_atlas_destroy(BloodAndroidTextAtlas *a);

BLOOD_ANDROID_EXPORT void blood_android_text_atlas_clear(BloodAndroidTextAtlas *a);
void blood_android_text_atlas_set_encoded(BloodAndroidTextAtlas *a, bool encoded);

BLOOD_ANDROID_EXPORT bool blood_android_text_atlas_set_scale(
    BloodAndroidTextAtlas *a,
    float scale);

BLOOD_ANDROID_EXPORT bool blood_android_text_atlas_shape(
    BloodAndroidTextAtlas *a,
    const TextRun *runs,
    uint32_t run_count,
    const uint8_t *text_bytes,
    uint64_t text_len,
    const ClipRect *clips,
    uint32_t clip_count,
    BloodAndroidTextQuad *out,
    uint32_t out_cap,
    uint32_t *out_base_count,
    uint32_t *out_overlay_count);

BLOOD_ANDROID_EXPORT BloodAndroidTextAtlas *blood_android_text_atlas_color(
    BloodAndroidTextAtlas *a, uint32_t *height);

typedef struct BloodAndroidTextSpan { uint16_t left, right; } BloodAndroidTextSpan;

const BloodAndroidTextSpan *blood_android_text_atlas_dirty(
    const BloodAndroidTextAtlas *a, uint32_t *out_y0, uint32_t *out_y1);

BLOOD_ANDROID_EXPORT bool blood_android_text_atlas_take_dirty(
    BloodAndroidTextAtlas *a,
    uint32_t *out_y0,
    uint32_t *out_y1);

BLOOD_ANDROID_EXPORT const uint8_t *blood_android_text_atlas_pixels(
    const BloodAndroidTextAtlas *a,
    uint32_t *out_dim);

BLOOD_ANDROID_EXPORT uint64_t blood_android_text_atlas_generation(
    const BloodAndroidTextAtlas *a);

#ifdef __cplusplus
}
#endif

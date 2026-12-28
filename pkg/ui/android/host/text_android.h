#pragma once

#include <jni.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#include "android_renderer.h"

#ifdef __cplusplus
extern "C" {
#endif

typedef struct BloodAndroidText BloodAndroidText;

typedef struct BloodAndroidTextBitmap {
    uint32_t width;
    uint32_t height;
    int32_t offset_x;
    int32_t baseline_y;
    float advance_dp;
    uint32_t *argb;
    uint8_t *alpha;
} BloodAndroidTextBitmap;

struct BloodAndroidFonts;
void blood_android_text_set_fonts(BloodAndroidText *t, struct BloodAndroidFonts *fonts);
uint64_t blood_android_text_fonts_version(const BloodAndroidText *t);
jobject blood_android_typeface(JNIEnv *env, struct BloodAndroidFonts *fonts, uint32_t face);

BLOOD_ANDROID_EXPORT BloodAndroidText *blood_android_text_create(JavaVM *vm);
BloodAndroidText *blood_android_text_create_for_target(JavaVM *vm, bool encoded);

BLOOD_ANDROID_EXPORT void blood_android_text_destroy(BloodAndroidText *t);

BLOOD_ANDROID_EXPORT float blood_android_text_measure(
    BloodAndroidText *t,
    const uint8_t *text,
    uint64_t text_len,
    float size_pt,
    uint32_t face,
    const uint8_t *family,
    uint64_t family_len);

BLOOD_ANDROID_EXPORT bool blood_android_text_font_metrics(
    BloodAndroidText *t,
    float size_pt,
    uint32_t face,
    float out[4]);

BLOOD_ANDROID_EXPORT bool blood_android_text_rasterize(
    BloodAndroidText *t,
    const uint8_t *text,
    uint64_t text_len,
    float size_pt,
    uint32_t face,
    const uint8_t *family,
    uint64_t family_len,
    float scale,
    uint32_t ink,
    BloodAndroidTextBitmap *out);

BLOOD_ANDROID_EXPORT void blood_android_text_free_bitmap(BloodAndroidTextBitmap *bmp);

#ifdef __cplusplus
}
#endif

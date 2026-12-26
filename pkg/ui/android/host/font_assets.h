// Owned by one Android host across window recreation. Register on the UI thread.
// The width and atlas caches key by slot, so `version` tells them when a slot
// changed its file. A path that starts with a slash is a file, others are assets.
#pragma once

#include <jni.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

typedef struct BloodFontAsset {
    jobject typeface;
    struct BloodFontAsset *old;
    uint16_t weight;
    bool italic, tried;
    size_t len;
    uint8_t path[];
} BloodFontAsset;

typedef struct BloodAndroidFonts {
    jobject context; // borrowed for the host lifetime
    BloodFontAsset *slots[256];
    uint64_t version;
} BloodAndroidFonts;

static inline bool blood_android_font_asset(BloodAndroidFonts *fonts, jobject context,
    uint64_t face, const uint8_t *path, uint64_t len, uint64_t style) {
    if (!context || face > 255 || !path || !len || len > 4096 ||
        memchr(path, 0, len) || style > 2047 || (style & 1023) > 1000) return false;
    BloodFontAsset *had = fonts->slots[face];
    if (had && had->len == len && !memcmp(had->path, path, len) && had->weight == (uint16_t)(style & 1023) &&
        had->italic == ((style & 1024) != 0)) return true;
    BloodFontAsset *asset = calloc(1, sizeof *asset + len);
    if (!asset) return false;
    asset->weight = (uint16_t)(style & 1023);
    asset->italic = (style & 1024) != 0;
    asset->len = len;
    memcpy(asset->path, path, len);
    fonts->context = context;
    asset->old = had;
    fonts->slots[face] = asset;
    if (had) fonts->version++;
    return true;
}

static inline void blood_android_font_forget(BloodFontAsset *asset, JNIEnv *env) {
    while (asset) {
        BloodFontAsset *next = asset->old;
        if (asset->typeface) (*env)->DeleteGlobalRef(env, asset->typeface);
        free(asset);
        asset = next;
    }
}

static inline void blood_android_fonts_close(BloodAndroidFonts *fonts, JNIEnv *env) {
    for (size_t i = 0; i < 256; ++i) {
        blood_android_font_forget(fonts->slots[i], env);
        fonts->slots[i] = NULL;
    }
}

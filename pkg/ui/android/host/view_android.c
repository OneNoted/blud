#ifdef __ANDROID__

#include <math.h>
#include <pthread.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include <android/log.h>
#include <android/native_window.h>

#include "../AndroidApp.h"
#include "android_renderer.h"
#include "image_store.h"
#include "font_assets.h"

#define BLOOD_ANDROID_LOG_TAG            "BloodAndroid"
#define BLOOD_ANDROID_MAX_SNAPSHOT_BYTES    (512u * 1024u)

_Static_assert(sizeof(uintptr_t) >= sizeof(uint64_t), "frame token requires 64-bit uintptr_t");
_Static_assert(UI_MAX_WINDOWS >= 1u, "UI_MAX_WINDOWS must be >= 1");
_Static_assert(UI_MAX_WINDOWS <= 0xFFFFu, "UI_MAX_WINDOWS must be <= 0xFFFF");
_Static_assert(BLOOD_ANDROID_REQ_DRAGGING == 16u, "BLOOD_ANDROID_REQ_DRAGGING must be bit 4 (16u)");
_Static_assert(
    (BLOOD_ANDROID_REQ_DRAGGING &
     (BLOOD_ANDROID_REQ_WANTS_FRAME | BLOOD_ANDROID_REQ_WANTS_KEYBOARD |
      BLOOD_ANDROID_REQ_SNAPSHOT | BLOOD_ANDROID_REQ_HANDLED)) == 0u,
    "BLOOD_ANDROID_REQ_DRAGGING must not overlap bits 0..3");
_Static_assert(
    BLOOD_ANDROID_REQ_DRAGGING < (1u << BLOOD_ANDROID_EDITOR_BYTES_SHIFT),
    "BLOOD_ANDROID_REQ_DRAGGING must fit below editor byte budget shift");

typedef struct BloodAndroidHost {
    ANativeWindow              *window;
    uint64_t                    handle;
    uint64_t                    frame_token, present_ns;
    uint32_t                    pin_depth;
    BloodAndroidRenderer       *renderer;
    BloodAndroidRendererOps     renderer_ops;
    uint32_t                    width_px;
    uint32_t                    height_px;
    float                       scale;
    AndroidImages               images;
    BloodAndroidFonts           fonts;
    bool                        has_renderer;
    bool                        configured;
    bool                        destroy_pending;
    bool                        event_in_flight;
    bool                        retry;
    bool                        encoded, translucent;
    JNIEnv                     *view_env;
    jbooleanArray               surface_live;
} BloodAndroidHost;

static void blood_android_pin(BloodAndroidHost *host);

typedef struct BloodAndroidBorrow {
    uint64_t          handle;
    BloodAndroidHost *host;
    pthread_t         thread;
} BloodAndroidBorrow;

typedef struct BloodAndroidHostSlot {
    BloodAndroidHost *host;
    uint32_t          gen;
    pthread_t         ui_thread;
} BloodAndroidHostSlot;

static pthread_mutex_t    g_borrow_mu = PTHREAD_MUTEX_INITIALIZER;
static BloodAndroidBorrow g_borrows[UI_MAX_WINDOWS];

static pthread_mutex_t      g_slot_mu = PTHREAD_MUTEX_INITIALIZER;
static BloodAndroidHostSlot g_host_slots[UI_MAX_WINDOWS];
static uint32_t             g_host_next_gen = 1u;

static uint64_t blood_android_slot_alloc(BloodAndroidHost *host) {
    uint64_t token = 0uLL;
    pthread_mutex_lock(&g_slot_mu);
    for (uint32_t i = 0u; i < UI_MAX_WINDOWS; i++) {
        if (g_host_slots[i].host == NULL) {
            uint32_t gen = g_host_next_gen++;
            if (gen == 0u) gen = g_host_next_gen++;
            g_host_slots[i].host = host;
            g_host_slots[i].gen = gen;
            g_host_slots[i].ui_thread = pthread_self();
            token = ((uint64_t)gen << 32) | (uint64_t)(i + 1u);
            break;
        }
    }
    pthread_mutex_unlock(&g_slot_mu);
    return token;
}

static void blood_android_slot_release(uint64_t token) {
    uint32_t gen = (uint32_t)(token >> 32);
    uint32_t low = (uint32_t)(token & 0xFFFFFFFFuLL);
    if (gen == 0u || low == 0u || low > UI_MAX_WINDOWS) return;
    pthread_mutex_lock(&g_slot_mu);
    BloodAndroidHostSlot *slot = &g_host_slots[low - 1u];
    if (slot->gen == gen) {
        slot->host = NULL;
        slot->gen = 0u;
    }
    pthread_mutex_unlock(&g_slot_mu);
}

static BloodAndroidHost *blood_android_host_from_token(uint64_t token) {
    uint32_t gen = (uint32_t)(token >> 32);
    uint32_t low = (uint32_t)(token & 0xFFFFFFFFuLL);
    if (gen == 0u || low == 0u || low > UI_MAX_WINDOWS) return NULL;
    BloodAndroidHost *host = NULL;
    pthread_mutex_lock(&g_slot_mu);
    BloodAndroidHostSlot *slot = &g_host_slots[low - 1u];
    if (slot->host != NULL && slot->gen == gen && pthread_equal(slot->ui_thread, pthread_self()) != 0) {
        host = slot->host;
    }
    pthread_mutex_unlock(&g_slot_mu);
    return host;
}

static BloodAndroidHost *blood_android_borrow_lookup_pinned(uint64_t h) {
    if (h == 0uLL) return NULL;
    pthread_t self = pthread_self();
    BloodAndroidHost *found = NULL;
    pthread_mutex_lock(&g_borrow_mu);
    for (uint32_t i = 0u; i < UI_MAX_WINDOWS; i++) {
        if (g_borrows[i].handle == h &&
            g_borrows[i].host != NULL &&
            pthread_equal(g_borrows[i].thread, self) != 0) {
            BloodAndroidHost *cand = g_borrows[i].host;
            if (cand->event_in_flight && cand->handle == h) {
                blood_android_pin(cand);
                found = cand;
            }
            break;
        }
    }
    pthread_mutex_unlock(&g_borrow_mu);
    return found;
}

static bool blood_android_borrow_insert(uint64_t h, BloodAndroidHost *host, pthread_t self, uint32_t *slot_out) {
    uint32_t free_idx = UI_MAX_WINDOWS;
    pthread_mutex_lock(&g_borrow_mu);
    for (uint32_t i = 0u; i < UI_MAX_WINDOWS; i++) {
        if (g_borrows[i].host == NULL) {
            if (free_idx == UI_MAX_WINDOWS) free_idx = i;
        } else if (g_borrows[i].handle == h || g_borrows[i].host == host) {
            pthread_mutex_unlock(&g_borrow_mu);
            return false;
        }
    }
    if (free_idx == UI_MAX_WINDOWS) {
        pthread_mutex_unlock(&g_borrow_mu);
        return false;
    }
    g_borrows[free_idx].handle = h;
    g_borrows[free_idx].host = host;
    g_borrows[free_idx].thread = self;
    pthread_mutex_unlock(&g_borrow_mu);
    *slot_out = free_idx;
    return true;
}

static void blood_android_borrow_remove(uint32_t slot, uint64_t h, BloodAndroidHost *host) {
    if (slot >= UI_MAX_WINDOWS) return;
    pthread_mutex_lock(&g_borrow_mu);
    if (g_borrows[slot].host == host && g_borrows[slot].handle == h) {
        g_borrows[slot].handle = 0uLL;
        g_borrows[slot].host = NULL;
    }
    pthread_mutex_unlock(&g_borrow_mu);
}

static void blood_android_borrow_purge_host(BloodAndroidHost *host) {
    pthread_mutex_lock(&g_borrow_mu);
    for (uint32_t i = 0u; i < UI_MAX_WINDOWS; i++) {
        if (g_borrows[i].host == host) {
            g_borrows[i].handle = 0uLL;
            g_borrows[i].host = NULL;
        }
    }
    pthread_mutex_unlock(&g_borrow_mu);
}

static int32_t blood_android_fixed16_dp(float dp) {
    if (!isfinite(dp)) return 0;
    double scaled = (double)dp * 16.0;
    if (scaled >= (double)INT32_MAX) return INT32_MAX;
    if (scaled <= (double)INT32_MIN) return INT32_MIN;
    return (int32_t)llround(scaled);
}

static int32_t blood_android_fixed16_px(float px, float scale) {
    if (!isfinite(px) || !isfinite(scale) || scale <= 0.0f) return 0;
    return blood_android_fixed16_dp(px / scale);
}

static void blood_android_pin(BloodAndroidHost *host) {
    host->pin_depth++;
}

static void blood_android_unpin(BloodAndroidHost *host) {
    if (--host->pin_depth || !host->destroy_pending) return;
    blood_android_borrow_purge_host(host);
    uint64_t handle = host->handle;
    host->handle = 0;
    (void)blood_android_close(handle);
    for (uint32_t id = 1; id <= ANDROID_IMAGE_SLOTS; id++) android_image_release(&host->images, id);
    free(host);
}

BLOOD_ANDROID_EXPORT uint64_t blood_ui_font(
    uint64_t host, uint64_t face, const uint8_t *path, uint64_t len, uint64_t style) {
    BloodAndroidHost *s = blood_android_borrow_lookup_pinned(host);
    if (!s) return 0;
    bool ok = blood_android_font_asset(&s->fonts, s->fonts.context, face, path, len, style);
    blood_android_unpin(s);
    return ok;
}

BLOOD_ANDROID_EXPORT float blood_ui_measure_text(
    uint64_t host,
    const uint8_t *text_ptr,
    uint64_t text_len,
    float size_pt,
    uint64_t weight,
    const uint8_t *family_ptr,
    uint64_t family_len) {
    BloodAndroidHost *s = blood_android_borrow_lookup_pinned(host);
    if (s == NULL) return 0.0f;
    float width = 0.0f;
    if (s->has_renderer && s->renderer != NULL && s->renderer_ops.measure_text != NULL &&
        weight <= UINT32_MAX &&
        (text_len == 0uLL || text_ptr != NULL) &&
        (family_len == 0uLL || family_ptr != NULL)) {
        BloodAndroidRenderer *r = s->renderer;
        BloodAndroidRendererOps r_ops = s->renderer_ops;
        width = r_ops.measure_text(
            r, text_ptr, text_len, size_pt, (uint32_t)weight, family_ptr, family_len);
    }
    blood_android_unpin(s);
    return width;
}

BLOOD_ANDROID_EXPORT uint64_t blood_ui_image(uint64_t host, uint64_t id,
    const uint8_t *rgba, uint64_t len, uint64_t w, uint64_t h) {
    BloodAndroidHost *s = blood_android_borrow_lookup_pinned(host);
    if (!s) return 0;
    uint32_t result = android_image_put(&s->images, id, rgba, len, w, h);
    blood_android_unpin(s);
    return result;
}

BLOOD_ANDROID_EXPORT uint64_t blood_ui_image_release(uint64_t host, uint64_t id) {
    BloodAndroidHost *s = blood_android_borrow_lookup_pinned(host);
    if (!s) return 0;
    uint64_t result = android_image_release(&s->images, id);
    blood_android_unpin(s);
    return result;
}

BLOOD_ANDROID_EXPORT uint64_t blood_ui_font_metrics(
    uint64_t host,
    float size_pt,
    uint64_t face,
    float *out_ptr,
    uint64_t out_len) {
    BloodAndroidHost *s = blood_android_borrow_lookup_pinned(host);
    if (s == NULL) return 0uLL;
    uint64_t written = 0uLL;
    if (s->has_renderer && s->renderer != NULL && s->renderer_ops.font_metrics != NULL &&
        out_ptr != NULL && out_len >= 4uLL && face <= UINT32_MAX) {
        BloodAndroidRenderer *r = s->renderer;
        BloodAndroidRendererOps r_ops = s->renderer_ops;
        float m[4] = { 0.0f, 0.0f, 0.0f, 0.0f };
        if (r_ops.font_metrics(r, size_pt, (uint32_t)face, m)) {
            memcpy(out_ptr, m, sizeof(m));
            written = 4uLL;
        }
    }
    blood_android_unpin(s);
    return written;
}

BLOOD_ANDROID_EXPORT float blood_ui_scale(uint64_t host) {
    BloodAndroidHost *s = blood_android_borrow_lookup_pinned(host);
    if (s == NULL) return 0.0f;
    float scale = s->configured && isfinite(s->scale) && s->scale > 0.0f ? s->scale : 0.0f;
    blood_android_unpin(s);
    return scale;
}

#define UI_ANDROID_REPEAT 0x40u

BLOOD_ANDROID_EXPORT uint64_t blood_ui_present_frame(
    uint64_t host,
    const QuadInst *quads_ptr,
    uint64_t quads_len,
    const TextRun *runs_ptr,
    uint64_t runs_len,
    const uint8_t *text_bytes_ptr,
    uint64_t text_bytes_len,
    const ImageInst *images_ptr,
    uint64_t images_len,
    const ClipRect *clips_ptr,
    uint64_t clips_len,
    uint64_t flags) {
    BloodAndroidHost *s = blood_android_borrow_lookup_pinned(host);
    if (s == NULL) return 0uLL;
    uint64_t us = 0uLL;
    const uint64_t known_flags =
        1uLL | 6uLL | UI_ANDROID_REPEAT | (uint64_t)UI_PRESENT_SYNC_TX;
    if ((flags & ~known_flags) != 0uLL) goto done;
    if ((quads_len | runs_len | images_len | clips_len) >
        UINT32_MAX) {
        goto done;
    }
    if ((quads_len > 0uLL && quads_ptr == NULL) ||
        (runs_len > 0uLL && runs_ptr == NULL) ||
        (text_bytes_len > 0uLL && text_bytes_ptr == NULL) ||
        (images_len > 0uLL && images_ptr == NULL) ||
        (clips_len > 0uLL && clips_ptr == NULL)) {
        goto done;
    }
    if (!s->has_renderer || s->renderer == NULL || s->renderer_ops.present == NULL ||
        !s->configured) {
        goto done;
    }

    BloodAndroidRenderer *r = s->renderer;
    BloodAndroidRendererOps r_ops = s->renderer_ops;
    bool repeat = (flags & UI_ANDROID_REPEAT) != 0;
    if (repeat && (quads_len || runs_len || text_bytes_len || images_len || clips_len)) goto done;
    uint64_t dropped_before = 0uLL;
    if (r_ops.dropped_frames != NULL) {
        dropped_before = r_ops.dropped_frames(r);
        if (!s->configured || s->renderer != r) {
            goto done;
        }
    }
    if (s->view_env && !s->surface_live) goto done;
    JNIEnv *env = s->view_env;
    if (s->surface_live) {
        if ((*env)->MonitorEnter(env, s->surface_live) != JNI_OK) goto done;
        jboolean live = JNI_FALSE;
        (*env)->GetBooleanArrayRegion(env, s->surface_live, 0, 1, &live);
        if (live) (*env)->SetBooleanArrayRegion(env, s->surface_live, 1, 1, &live);
        (*env)->MonitorExit(env, s->surface_live);
        if (!live) goto done;
    }
    us = r_ops.present(
        r,
        quads_ptr,
        (uint32_t)quads_len,
        runs_ptr,
        (uint32_t)runs_len,
        text_bytes_ptr,
        text_bytes_len,
        images_ptr,
        (uint32_t)images_len,
        clips_ptr,
        (uint32_t)clips_len,
        repeat, s->present_ns);
    if (s->configured && s->renderer == r &&
        r_ops.dropped_frames != NULL) {
        uint64_t dropped_after = r_ops.dropped_frames(r);
        if (s->configured && s->renderer == r) {
            s->retry = dropped_after != dropped_before;
        }
    }

done:
    blood_android_unpin(s);
    return us;
}

#include "view_jni.inc"
#endif

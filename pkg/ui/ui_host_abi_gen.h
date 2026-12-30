#ifndef UI_HOST_ABI_GEN_H
#define UI_HOST_ABI_GEN_H
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#include "ui_types.h"
#ifdef __cplusplus
extern "C" {
#endif

#ifndef blood_f32x4_defined
#define blood_f32x4_defined
#if defined(__clang__)
typedef float blood_f32x4 __attribute__((ext_vector_type(4)));
#elif defined(__GNUC__)
typedef float blood_f32x4 __attribute__((vector_size(16)));
#elif defined(_MSC_VER) && defined(_M_ARM64)
#include <arm_neon.h>
typedef __n128 blood_f32x4;
#else
#error "blood_f32x4 requires Clang, GCC, or MSVC ARM64 vector ABI support"
#endif
#endif
_Static_assert(sizeof(size_t) == sizeof(uint64_t), "WindowHost slice lengths require 64-bit size_t");

extern uint64_t blood_ui_now_ns(void);
extern float blood_ui_scale(uint64_t host);
extern uint64_t blood_ui_frame_busy(uint64_t host);
extern uint64_t blood_ui_open(uint64_t w, uint64_t h, const uint8_t *title_ptr, uint64_t title_len, uint64_t kind);
extern uint64_t blood_ui_close(uint64_t host);
extern uint64_t blood_ui_set_title(uint64_t host, const uint8_t *title_ptr, uint64_t title_len);
extern uint64_t blood_ui_set_cursor(uint64_t host, uint32_t kind);
extern uint64_t blood_ui_post_event(uint64_t host, uint64_t kind, uint64_t mods, int64_t a, int64_t b);
extern uint64_t blood_ui_poll(uint64_t host, uint64_t wait_ms, HostEvent *ev_ptr, uint64_t ev_len);
extern uint64_t blood_ui_present_frame(uint64_t host, const QuadInst *quads_ptr, uint64_t quads_len, const TextRun *runs_ptr, uint64_t runs_len, const uint8_t *text_bytes_ptr, uint64_t text_bytes_len, const ImageInst *images_ptr, uint64_t images_len, const ClipRect *clips_ptr, uint64_t clips_len, uint64_t flags);
extern uint64_t blood_ui_font(uint64_t host, uint64_t face, const uint8_t *spec_ptr, uint64_t spec_len, uint64_t weight);
extern uint64_t blood_ui_clipboard_read(uint64_t host, uint8_t *out_ptr, uint64_t out_len);
extern uint64_t blood_ui_clipboard_write(uint64_t host, const uint8_t *text_ptr, uint64_t text_len);
extern uint64_t blood_ui_drag(uint64_t host, float *at_ptr, uint64_t at_len);
extern uint64_t blood_ui_dropped(uint64_t host, uint8_t *out_ptr, uint64_t out_len);
extern float blood_ui_measure_text(uint64_t host, const uint8_t *text_ptr, uint64_t text_len, float size_pt, uint64_t weight, const uint8_t *family_ptr, uint64_t family_len);
extern uint64_t blood_ui_font_metrics(uint64_t host, float size_pt, uint64_t face, float *out_ptr, uint64_t out_len);
extern uint64_t blood_ui_image(uint64_t host, uint64_t id, const uint8_t *rgba_ptr, uint64_t rgba_len, uint64_t w, uint64_t h);
extern uint64_t blood_ui_picture(uint64_t host, uint64_t id, const QuadInst *quads_ptr, uint64_t quads_len, const TextRun *runs_ptr, uint64_t runs_len, const uint8_t *text_bytes_ptr, uint64_t text_bytes_len);
extern uint64_t blood_ui_layer(uint64_t host, uint64_t id, const QuadInst *quads_ptr, uint64_t quads_len, const TextRun *runs_ptr, uint64_t runs_len, const uint8_t *text_bytes_ptr, uint64_t text_bytes_len, const ImageInst *images_ptr, uint64_t images_len, const ClipRect *clips_ptr, uint64_t clips_len);
extern uint64_t blood_ui_image_release(uint64_t host, uint64_t id);
extern uint64_t blood_ui_screenshot(uint64_t host, const uint8_t *path_ptr, uint64_t path_len);
extern uint64_t blood_ui_set_ui_scale(uint64_t host, uint64_t scale_milli);
extern uint64_t blood_ui_ime_preedit(uint64_t host, uint8_t *out_ptr, uint64_t out_len);
extern uint64_t blood_ui_ime_commit(uint64_t host, uint8_t *out_ptr, uint64_t out_len);

#ifdef __cplusplus
}
#endif

#endif

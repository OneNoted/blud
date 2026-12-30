#pragma once
#if !defined(__clang__) && defined(__GNUC__)
#include <stdint.h>
#define blood_f32x4_defined
typedef float blood_f32x4 __attribute__((vector_size(16)));
#define blood_f32x2_defined
typedef float blood_f32x2 __attribute__((vector_size(8)));
#define blood_u32x4_defined
typedef uint32_t blood_u32x4 __attribute__((vector_size(16)));
#ifdef __FLT16_MANT_DIG__
#define blood_f16x4_defined
typedef _Float16 blood_f16x4 __attribute__((vector_size(8)));
#define blood_f16x2_defined
typedef _Float16 blood_f16x2 __attribute__((vector_size(4)));
#else
#define blood_f16x4_defined
typedef uint16_t blood_f16x4 __attribute__((vector_size(8)));
#define blood_f16x2_defined
typedef uint16_t blood_f16x2 __attribute__((vector_size(4)));
#endif
#endif
#include "../ui_host_abi.h"

#if defined(__ELF__) && (defined(__clang__) || defined(__GNUC__))
#  define UI_LINUX_DEP_LIB(lib) \
     __asm__(".section .deplibs,\"MS\",%0x6fff4c04,1\n.asciz \"" lib "\"\n.previous")
#else
#  define UI_LINUX_DEP_LIB(lib) extern int ui_linux_deplib_unused(void)
#endif

#ifdef __cplusplus
extern "C" {
#endif

#define UI_FACE_MONO         4u
#define UI_FACE_LIGHT        5u
#define UI_FACE_TABULAR_MONO 6u
#define UI_FACE_USER         16u
#define UI_FACE_SLOTS   256u
#ifndef UI_RUN_ON_LIGHT
#define UI_RUN_ON_LIGHT 0x10u
#endif
#ifndef UI_RUN_ON_DARK
#define UI_RUN_ON_DARK  0x20u
#endif
#define UI_RUN_OVERLAY  0x80u
#define UI_FLAG_OVERLAY 4u
#define UI_ATLAS_DIM    2048u
#define UI_MAX_IMAGE_DIM 16384u
#define UI_NO_CLIP      0xFFFFFFFFu

typedef struct UiText UiText;
UiText        *ui_text_create(float scale);
void           ui_text_destroy(UiText *t);
void           ui_text_set_scale(UiText *t, float scale);
bool           ui_text_begin_frame(UiText *t);
bool           ui_text_register_face(UiText *t, uint32_t face, const uint8_t *spec, uint64_t spec_len, uint32_t weight);
uint32_t       ui_text_shape(
    UiText *t,
    const TextRun *runs, uint32_t run_count,
    const uint8_t *text_bytes, uint64_t text_len,
    bool overlay,
    GlyphInst *out, uint32_t start, uint32_t cap,
    ClipRect *clips, uint32_t *clip_count, uint32_t clip_cap, uint32_t frame_clips
);
uint32_t       ui_text_shape_band(
    UiText *t,
    const TextRun *runs, uint32_t run_count,
    const uint8_t *text_bytes, uint64_t text_len,
    bool overlay,
    GlyphInst *out, uint32_t start, uint32_t cap,
    ClipRect *clips, uint32_t *clip_count, uint32_t clip_cap, uint32_t frame_clips,
    int32_t want_band
);
bool           ui_text_take_dirty(UiText *t, uint32_t *y0, uint32_t *y1);
const uint8_t *ui_text_atlas(const UiText *t);

typedef struct {
    float       x, base, dy;
    uint32_t    gid, font, clip_ix;
    blood_f16x4 color;
} UiLaidGlyph;

UiLaidGlyph   *ui_text_lay(UiText *t, const TextRun *runs, uint32_t run_count, const uint8_t *bytes, uint64_t byte_len, uint32_t *count);
uint32_t       ui_text_place(UiText *t, const UiLaidGlyph *laid, uint32_t count, float scale, bool loose, GlyphInst *out);
uint32_t       ui_text_epoch(const UiText *t);
uint32_t       ui_text_fonts(const UiText *t);
float          ui_text_measure(UiText *t, float scale, const uint8_t *text, uint64_t text_len, float size_pt, uint32_t weight, const uint8_t *family, uint64_t family_len);
bool           ui_text_font_metrics(UiText *t, float size_pt, uint32_t face, float out[4]);

typedef enum { UI_SURFACE_HEADLESS = 0, UI_SURFACE_WAYLAND = 1, UI_SURFACE_XCB = 2 } UiSurfaceKind;
typedef struct {
    UiSurfaceKind kind;
    void         *display;
    void         *wl_surface;
    uint32_t      xcb_window;
} UiSurface;

typedef struct UiGpu UiGpu;

UiGpu   *ui_gpu_create(const UiSurface *surf, uint32_t width_pt, uint32_t height_pt, float scale);
uint32_t ui_gpu_max_dim(const UiGpu *g);
void     ui_gpu_resize(UiGpu *g, uint32_t width_pt, uint32_t height_pt, float scale);
bool     ui_gpu_moves(const UiGpu *g);
bool     ui_gpu_repeat(UiGpu *g, uint64_t frame_ns);
uint64_t ui_gpu_render_scene(
    UiGpu *g, uint64_t frame_ns,
    const QuadInst *quads, uint32_t quad_count,
    const TextRun *runs, uint32_t run_count,
    const uint8_t *text_bytes, uint64_t text_len,
    const ImageInst *images, uint32_t image_count,
    const ClipRect *clips, uint32_t clip_count
);
bool     ui_gpu_register_face(UiGpu *g, uint32_t face, const uint8_t *spec, uint64_t spec_len, uint32_t weight);
uint32_t ui_gpu_upload_image(UiGpu *g, uint32_t image, const uint8_t *rgba, uint64_t len, uint32_t w, uint32_t h);
void     ui_gpu_release_image(UiGpu *g, uint32_t image);
uint32_t ui_gpu_picture(UiGpu *g, uint32_t id, const QuadInst *quads, uint32_t quad_count, const TextRun *runs, uint32_t run_count, const uint8_t *bytes, uint64_t byte_len);
uint32_t ui_gpu_layer(UiGpu *g, uint32_t id, const QuadInst *quads, uint32_t quad_count, const TextRun *runs, uint32_t run_count, const uint8_t *bytes, uint64_t byte_len, const ImageInst *images, uint32_t image_count, const ClipRect *clips, uint32_t clip_count);
UiText  *ui_gpu_text(UiGpu *g);
bool     ui_gpu_save_png(UiGpu *g, const char *path, const uint32_t cut[4]);
bool     ui_gpu_aside(UiGpu *g, bool on);
bool     ui_gpu_lost(const UiGpu *g);
uint64_t ui_gpu_read_pixels(UiGpu *g, uint8_t *dst, uint64_t dst_cap);
void     ui_gpu_destroy(UiGpu *g);

#ifdef __cplusplus
}
#endif

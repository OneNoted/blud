#ifndef UI_TYPES_H
#define UI_TYPES_H
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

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
#ifndef blood_f16x4_defined
#define blood_f16x4_defined
#if defined(__clang__)
typedef _Float16 blood_f16x4 __attribute__((ext_vector_type(4)));
#elif defined(__GNUC__) && defined(__FLT16_MANT_DIG__)
typedef _Float16 blood_f16x4 __attribute__((vector_size(8)));
#elif defined(__GNUC__)
typedef uint16_t blood_f16x4 __attribute__((vector_size(8)));
#elif defined(_MSC_VER) && defined(_M_ARM64)
#include <arm_neon.h>
typedef __n64 blood_f16x4;
#else
#error "blood_f16x4 requires Clang, GCC, or MSVC ARM64 vector ABI support"
#endif
#endif
typedef struct QuadInst {
    blood_f32x4 rect;
    blood_f32x4 clip;
    uint32_t kind;
    uint32_t flags;
    blood_f16x4 radii;
    blood_f16x4 border;
    blood_f16x4 fill;
    blood_f16x4 second_ink;
    blood_f16x4 shadow;
} QuadInst;
_Static_assert(sizeof(QuadInst) == 80, "QuadInst: size");
_Static_assert(_Alignof(QuadInst) == 16, "QuadInst: align");
_Static_assert(offsetof(QuadInst, rect) == 0, "QuadInst.rect: offset");
_Static_assert(offsetof(QuadInst, clip) == 16, "QuadInst.clip: offset");
_Static_assert(offsetof(QuadInst, kind) == 32, "QuadInst.kind: offset");
_Static_assert(offsetof(QuadInst, flags) == 36, "QuadInst.flags: offset");
_Static_assert(offsetof(QuadInst, radii) == 40, "QuadInst.radii: offset");
_Static_assert(offsetof(QuadInst, border) == 48, "QuadInst.border: offset");
_Static_assert(offsetof(QuadInst, fill) == 56, "QuadInst.fill: offset");
_Static_assert(offsetof(QuadInst, second_ink) == 64, "QuadInst.second_ink: offset");
_Static_assert(offsetof(QuadInst, shadow) == 72, "QuadInst.shadow: offset");

#ifndef blood_f32x2_defined
#define blood_f32x2_defined
#if defined(__clang__)
typedef float blood_f32x2 __attribute__((ext_vector_type(2)));
#elif defined(__GNUC__)
typedef float blood_f32x2 __attribute__((vector_size(8)));
#elif defined(_MSC_VER) && defined(_M_ARM64)
#include <arm_neon.h>
typedef __n64 blood_f32x2;
#else
#error "blood_f32x2 requires Clang, GCC, or MSVC ARM64 vector ABI support"
#endif
#endif
#ifndef blood_f16x2_defined
#define blood_f16x2_defined
#if defined(__clang__)
typedef _Float16 blood_f16x2 __attribute__((ext_vector_type(2)));
#elif defined(__GNUC__) && defined(__FLT16_MANT_DIG__)
typedef _Float16 blood_f16x2 __attribute__((vector_size(4)));
#elif defined(__GNUC__)
typedef uint16_t blood_f16x2 __attribute__((vector_size(4)));
#else
#error "blood_f16x2 requires Clang or GCC vector ABI support"
#endif
#endif
typedef struct GlyphInst {
    blood_f32x2 pos;
    blood_f16x4 color;
    blood_f16x2 size;
    blood_f16x2 uv_pos;
    blood_f16x2 uv_size;
    uint32_t clip_ix;
} GlyphInst;
_Static_assert(sizeof(GlyphInst) == 32, "GlyphInst: size");
_Static_assert(_Alignof(GlyphInst) == 8, "GlyphInst: align");
_Static_assert(offsetof(GlyphInst, pos) == 0, "GlyphInst.pos: offset");
_Static_assert(offsetof(GlyphInst, color) == 8, "GlyphInst.color: offset");
_Static_assert(offsetof(GlyphInst, size) == 16, "GlyphInst.size: offset");
_Static_assert(offsetof(GlyphInst, uv_pos) == 20, "GlyphInst.uv_pos: offset");
_Static_assert(offsetof(GlyphInst, uv_size) == 24, "GlyphInst.uv_size: offset");
_Static_assert(offsetof(GlyphInst, clip_ix) == 28, "GlyphInst.clip_ix: offset");

#ifndef blood_u32x4_defined
#define blood_u32x4_defined
#if defined(__clang__)
typedef uint32_t blood_u32x4 __attribute__((ext_vector_type(4)));
#elif defined(__GNUC__)
typedef uint32_t blood_u32x4 __attribute__((vector_size(16)));
#elif defined(_MSC_VER) && defined(_M_ARM64)
#include <arm_neon.h>
typedef __n128 blood_u32x4;
#else
#error "blood_u32x4 requires Clang, GCC, or MSVC ARM64 vector ABI support"
#endif
#endif

enum { IMAGE_STILL = 16u, IMAGE_GRAINS = 64u, IMAGE_PULSE = 128u };

typedef struct ImageInst {
    blood_f32x4 rect;
    blood_f32x4 clip;
    blood_f32x4 uv;
    blood_f16x4 tint;
    uint32_t image;
    uint32_t flags;
} ImageInst;
_Static_assert(sizeof(ImageInst) == 64, "ImageInst: size");
_Static_assert(_Alignof(ImageInst) == 16, "ImageInst: align");
_Static_assert(offsetof(ImageInst, rect) == 0, "ImageInst.rect: offset");
_Static_assert(offsetof(ImageInst, clip) == 16, "ImageInst.clip: offset");
_Static_assert(offsetof(ImageInst, uv) == 32, "ImageInst.uv: offset");
_Static_assert(offsetof(ImageInst, tint) == 48, "ImageInst.tint: offset");
_Static_assert(offsetof(ImageInst, image) == 56, "ImageInst.image: offset");
_Static_assert(offsetof(ImageInst, flags) == 60, "ImageInst.flags: offset");

typedef struct TextRun {
    blood_f32x4 rect;
    blood_f32x4 clip;
    uint32_t byte_off;
    uint32_t byte_len;
    uint16_t size_milli;
    uint8_t face;
    uint8_t align;
    uint8_t rgba[4];
    blood_f32x2 shift;
    float loose;
    float fade_y;
} TextRun;
_Static_assert(sizeof(TextRun) == 64, "TextRun: size");
_Static_assert(_Alignof(TextRun) == 16, "TextRun: align");
_Static_assert(offsetof(TextRun, rect) == 0, "TextRun.rect: offset");
_Static_assert(offsetof(TextRun, clip) == 16, "TextRun.clip: offset");
_Static_assert(offsetof(TextRun, byte_off) == 32, "TextRun.byte_off: offset");
_Static_assert(offsetof(TextRun, byte_len) == 36, "TextRun.byte_len: offset");
_Static_assert(offsetof(TextRun, size_milli) == 40, "TextRun.size_milli: offset");
_Static_assert(offsetof(TextRun, face) == 42, "TextRun.face: offset");
_Static_assert(offsetof(TextRun, align) == 43, "TextRun.align: offset");
_Static_assert(offsetof(TextRun, rgba) == 44, "TextRun.rgba: offset");
_Static_assert(offsetof(TextRun, shift) == 48, "TextRun.shift: offset");
_Static_assert(offsetof(TextRun, loose) == 56, "TextRun.loose: offset");
_Static_assert(offsetof(TextRun, fade_y) == 60, "TextRun.fade_y: offset");

typedef struct HostEvent {
    uint32_t kind;
    uint32_t mods;
    int32_t a;
    int32_t b;
    uint64_t t_ns;
} HostEvent;
_Static_assert(sizeof(HostEvent) == 24, "HostEvent: size");
_Static_assert(_Alignof(HostEvent) == 8, "HostEvent: align");
_Static_assert(offsetof(HostEvent, kind) == 0, "HostEvent.kind: offset");
_Static_assert(offsetof(HostEvent, mods) == 4, "HostEvent.mods: offset");
_Static_assert(offsetof(HostEvent, a) == 8, "HostEvent.a: offset");
_Static_assert(offsetof(HostEvent, b) == 12, "HostEvent.b: offset");
_Static_assert(offsetof(HostEvent, t_ns) == 16, "HostEvent.t_ns: offset");

typedef struct FrameUniforms {
    blood_f32x2 viewport_pt;
    float scale;
    float clock;
} FrameUniforms;
_Static_assert(sizeof(FrameUniforms) == 16, "FrameUniforms: size");
_Static_assert(_Alignof(FrameUniforms) == 8, "FrameUniforms: align");
_Static_assert(offsetof(FrameUniforms, viewport_pt) == 0, "FrameUniforms.viewport_pt: offset");
_Static_assert(offsetof(FrameUniforms, scale) == 8, "FrameUniforms.scale: offset");
_Static_assert(offsetof(FrameUniforms, clock) == 12, "FrameUniforms.clock: offset");

typedef struct ClipRect {
    blood_f32x4 rect;
    blood_f32x4 radii;
} ClipRect;
_Static_assert(sizeof(ClipRect) == 32, "ClipRect: size");
_Static_assert(_Alignof(ClipRect) == 16, "ClipRect: align");
_Static_assert(offsetof(ClipRect, rect) == 0, "ClipRect.rect: offset");
_Static_assert(offsetof(ClipRect, radii) == 16, "ClipRect.radii: offset");

typedef uint32_t GlassStyle;
enum { GlassStyle_Regular = 0, GlassStyle_Clear = 1 };
_Static_assert(sizeof(GlassStyle) == 4, "GlassStyle: size");
_Static_assert(_Alignof(GlassStyle) == 4, "GlassStyle: align");

typedef uint32_t GlassAppearance;
enum { GlassAppearance_Dark = 0, GlassAppearance_Light = 1 };
_Static_assert(sizeof(GlassAppearance) == 4, "GlassAppearance: size");
_Static_assert(_Alignof(GlassAppearance) == 4, "GlassAppearance: align");

typedef uint32_t ExternalSource;
enum { ExternalSource_MetalTexture = 0, ExternalSource_PixelBuffer = 1, ExternalSource_Surface = 2 };
_Static_assert(sizeof(ExternalSource) == 4, "ExternalSource: size");
_Static_assert(_Alignof(ExternalSource) == 4, "ExternalSource: align");

typedef uint32_t PixelOrder;
enum { PixelOrder_Rgba8 = 0, PixelOrder_Bgra8 = 1 };
_Static_assert(sizeof(PixelOrder) == 4, "PixelOrder: size");
_Static_assert(_Alignof(PixelOrder) == 4, "PixelOrder: align");

#endif

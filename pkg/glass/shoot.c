#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <webgpu/webgpu.h>
#include <webgpu/wgpu.h>

void blud_back_modes(const WGPUSurfaceCapabilities *caps);

static WGPUSurface surface;
static WGPUSurfaceConfiguration last;
static WGPUTextureFormat views[4];
static WGPUTexture now;
static bool able, wants, mapped, failed;
static uint8_t *pixels;
static uint32_t wide, high;

static void configure(WGPUTextureUsage extra) {
    static void (*real)(WGPUSurface, const WGPUSurfaceConfiguration *);
    if (!real) *(void **)&real = dlsym(RTLD_NEXT, "wgpuSurfaceConfigure");
    WGPUSurfaceConfiguration own = last;
    own.usage |= extra;
    real(surface, &own);
}

void blud_shoot_configured(WGPUSurface s, const WGPUSurfaceConfiguration *config) {
    surface = s;
    last = *config;
    last.nextInChain = NULL;
    if (last.viewFormatCount > 4) last.viewFormatCount = 4;
    for (size_t i = 0; i < last.viewFormatCount; i++) views[i] = config->viewFormats[i];
    last.viewFormats = last.viewFormatCount ? views : NULL;
    if (wants && able) configure(WGPUTextureUsage_CopySrc);
}

WGPUStatus wgpuSurfaceGetCapabilities(WGPUSurface s, WGPUAdapter adapter, WGPUSurfaceCapabilities *caps) {
    static WGPUStatus (*real)(WGPUSurface, WGPUAdapter, WGPUSurfaceCapabilities *);
    if (!real) *(void **)&real = dlsym(RTLD_NEXT, "wgpuSurfaceGetCapabilities");
    WGPUStatus said = real(s, adapter, caps);
    if (said == WGPUStatus_Success) blud_back_modes(caps);
    if (said == WGPUStatus_Success) able = (caps->usages & WGPUTextureUsage_CopySrc) != 0;
    return said;
}

void wgpuSurfaceGetCurrentTexture(WGPUSurface s, WGPUSurfaceTexture *out) {
    static void (*real)(WGPUSurface, WGPUSurfaceTexture *);
    if (!real) *(void **)&real = dlsym(RTLD_NEXT, "wgpuSurfaceGetCurrentTexture");
    real(s, out);
    now = out->texture;
}

static void on_map(WGPUMapAsyncStatus status, WGPUStringView words, void *one, void *two) {
    (void)words; (void)one; (void)two;
    mapped = true;
    failed = status != WGPUMapAsyncStatus_Success;
}

static void keep(WGPUTexture texture) {
    uint32_t w = wgpuTextureGetWidth(texture), h = wgpuTextureGetHeight(texture);
    uint32_t row = (w * 4u + 255u) & ~255u;
    uint64_t whole = (uint64_t)row * h;
    WGPUBufferDescriptor bd = WGPU_BUFFER_DESCRIPTOR_INIT;
    bd.usage = WGPUBufferUsage_CopyDst | WGPUBufferUsage_MapRead;
    bd.size = whole;
    WGPUBuffer buffer = wgpuDeviceCreateBuffer(last.device, &bd);
    WGPUCommandEncoder encoder = wgpuDeviceCreateCommandEncoder(last.device, NULL);
    if (!buffer || !encoder) return;
    WGPUTexelCopyTextureInfo from = WGPU_TEXEL_COPY_TEXTURE_INFO_INIT;
    from.texture = texture;
    WGPUTexelCopyBufferInfo to = WGPU_TEXEL_COPY_BUFFER_INFO_INIT;
    to.buffer = buffer;
    to.layout.bytesPerRow = row;
    to.layout.rowsPerImage = h;
    WGPUExtent3D size = { w, h, 1 };
    wgpuCommandEncoderCopyTextureToBuffer(encoder, &from, &to, &size);
    WGPUCommandBuffer commands = wgpuCommandEncoderFinish(encoder, NULL);
    wgpuCommandEncoderRelease(encoder);
    WGPUQueue queue = wgpuDeviceGetQueue(last.device);
    if (commands) wgpuQueueSubmit(queue, 1, &commands);
    if (commands) wgpuCommandBufferRelease(commands);
    wgpuQueueRelease(queue);
    mapped = failed = false;
    WGPUBufferMapCallbackInfo call = WGPU_BUFFER_MAP_CALLBACK_INFO_INIT;
    call.mode = WGPUCallbackMode_AllowSpontaneous;
    call.callback = on_map;
    wgpuBufferMapAsync(buffer, WGPUMapMode_Read, 0, whole, call);
    for (int i = 0; i < 64 && !mapped; i++) wgpuDevicePoll(last.device, true, NULL);
    const uint8_t *raw = mapped && !failed ? wgpuBufferGetConstMappedRange(buffer, 0, whole) : NULL;
    free(pixels);
    pixels = raw ? malloc((size_t)w * h * 4u) : NULL;
    if (pixels) {
        bool swaps = last.format == WGPUTextureFormat_BGRA8Unorm || last.format == WGPUTextureFormat_BGRA8UnormSrgb;
        for (uint32_t y = 0; y < h; y++) for (uint32_t x = 0; x < w; x++) {
            const uint8_t *in = raw + (size_t)y * row + x * 4u;
            uint8_t *out = pixels + ((size_t)y * w + x) * 4u;
            uint32_t under = 26u * (255u - in[3]) / 255u;
            for (int c = 0; c < 3; c++) {
                uint32_t v = in[swaps ? 2 - c : c] + under;
                out[c] = v > 255u ? 255u : (uint8_t)v;
            }
            out[3] = 255u;
        }
        wide = w;
        high = h;
    }
    if (raw) wgpuBufferUnmap(buffer);
    wgpuBufferRelease(buffer);
}

WGPUStatus wgpuSurfacePresent(WGPUSurface s) {
    static WGPUStatus (*real)(WGPUSurface);
    if (!real) *(void **)&real = dlsym(RTLD_NEXT, "wgpuSurfacePresent");
    bool takes = wants && now && (wgpuTextureGetUsage(now) & WGPUTextureUsage_CopySrc);
    if (takes) keep(now);
    now = NULL;
    if (takes) wants = false;
    return real(s);
}

uint64_t blud_shoot_ask(uint64_t on) {
    if (!surface || !able) return 0;
    bool was = wants;
    wants = on != 0;
    if (was != wants) configure(wants ? WGPUTextureUsage_CopySrc : WGPUTextureUsage_None);
    return 1;
}

uint64_t blud_shoot_size(void) { return pixels ? (uint64_t)wide << 32 | high : 0; }

uint64_t blud_shoot_take(uint8_t *to, uint64_t len) {
    uint64_t whole = (uint64_t)wide * high * 4u;
    if (!pixels || len != whole) return 0;
    memcpy(to, pixels, whole);
    free(pixels);
    pixels = NULL;
    configure(WGPUTextureUsage_None);
    return whole;
}

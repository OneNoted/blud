#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <webgpu/webgpu.h>
#include <webgpu/wgpu.h>

void blud_back_modes(const WGPUSurfaceCapabilities *caps);

static WGPUDevice device;
static bool swaps, premultiplied;
static WGPUTexture now;
static WGPUTextureView view;
static bool able, wants, mapped, failed;
static uint8_t *pixels;
static uint32_t wide, high;

void blud_shoot_configure(WGPUSurfaceConfiguration *config) {
    if (able) config->usage |= WGPUTextureUsage_CopySrc;
    device = config->device;
    swaps = config->format == WGPUTextureFormat_BGRA8Unorm || config->format == WGPUTextureFormat_BGRA8UnormSrgb;
    premultiplied = config->alphaMode == WGPUCompositeAlphaMode_Premultiplied;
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
    view = NULL;
}

WGPUTextureView wgpuTextureCreateView(WGPUTexture texture, const WGPUTextureViewDescriptor *desc) {
    static WGPUTextureView (*real)(WGPUTexture, const WGPUTextureViewDescriptor *);
    if (!real) *(void **)&real = dlsym(RTLD_NEXT, "wgpuTextureCreateView");
    WGPUTextureView made = real(texture, desc);
    if (texture == now) view = made;
    return made;
}

bool blud_surface_view(WGPUTextureView target) {
    return view && view == target;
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
    WGPUBuffer buffer = wgpuDeviceCreateBuffer(device, &bd);
    WGPUCommandEncoder encoder = wgpuDeviceCreateCommandEncoder(device, NULL);
    if (!buffer || !encoder) {
        if (buffer) wgpuBufferRelease(buffer);
        if (encoder) wgpuCommandEncoderRelease(encoder);
        return;
    }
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
    WGPUQueue queue = wgpuDeviceGetQueue(device);
    if (!commands || !queue) {
        if (commands) wgpuCommandBufferRelease(commands);
        if (queue) wgpuQueueRelease(queue);
        wgpuBufferRelease(buffer);
        return;
    }
    wgpuQueueSubmit(queue, 1, &commands);
    wgpuCommandBufferRelease(commands);
    wgpuQueueRelease(queue);
    mapped = failed = false;
    WGPUBufferMapCallbackInfo call = WGPU_BUFFER_MAP_CALLBACK_INFO_INIT;
    call.mode = WGPUCallbackMode_AllowSpontaneous;
    call.callback = on_map;
    wgpuBufferMapAsync(buffer, WGPUMapMode_Read, 0, whole, call);
    wgpuDevicePoll(device, true, NULL);
    const uint8_t *raw = mapped && !failed ? wgpuBufferGetConstMappedRange(buffer, 0, whole) : NULL;
    free(pixels);
    pixels = raw ? malloc((size_t)w * h * 4u) : NULL;
    if (pixels) {
        for (uint32_t y = 0; y < h; y++) for (uint32_t x = 0; x < w; x++) {
            const uint8_t *in = raw + (size_t)y * row + x * 4u;
            uint8_t *out = pixels + ((size_t)y * w + x) * 4u;
            uint32_t alpha = premultiplied ? in[3] : 255u;
            for (int c = 0; c < 3; c++) {
                uint32_t v = alpha ? (in[swaps ? 2 - c : c] * 255u + alpha / 2) / alpha : 0;
                out[c] = v > 255u ? 255u : (uint8_t)v;
            }
            out[3] = (uint8_t)alpha;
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
    if (wants && now && (wgpuTextureGetUsage(now) & WGPUTextureUsage_CopySrc)) keep(now);
    now = NULL;
    view = NULL;
    WGPUStatus status = real(s);
    if (wants) {
        wants = false;
        if (status != WGPUStatus_Success) {
            free(pixels);
            pixels = NULL;
        }
    }
    return status;
}

uint64_t blud_shoot_ask(uint64_t on) {
    free(pixels);
    pixels = NULL;
    if (!device || !able) return 0;
    wants = on != 0;
    return 1;
}

uint64_t blud_shoot_size(void) {
    if (wants) return 0;
    return pixels ? (uint64_t)wide << 32 | high : UINT64_MAX;
}

uint64_t blud_shoot_take(uint8_t *to, uint64_t len) {
    uint64_t whole = (uint64_t)wide * high * 4u;
    if (!pixels || len != whole) return 0;
    memcpy(to, pixels, whole);
    free(pixels);
    pixels = NULL;
    return whole;
}
